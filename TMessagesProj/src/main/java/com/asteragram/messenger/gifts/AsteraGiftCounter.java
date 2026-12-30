/*

 AsteraGram: goes through all the gifts of a profile, page by page, and adds up their price.

 A regular gift counts at the price in stars at which Telegram sells it. A collectible counts at the value that Telegram
 estimates; without one, at the lowest price at which a gift of the same collection is resold now. A gift with neither
 stays without a price: it is counted apart, no price is made up for it.

*/

package com.asteragram.messenger.gifts;

import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.utils.tlutils.AmountUtils;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public final class AsteraGiftCounter {

    private static final int PAGE = 100;
    private static final long FLOOR_FRESH_FOR = 10 * 60 * 1000L;

    /** Collection to its lowest resale price in dollars, 0 when nothing of it is on sale, and when it was asked. */
    private static final HashMap<Long, double[]> floors = new HashMap<>();

    private final int currentAccount;
    private final long dialogId;
    private final Runnable onUpdate;

    public int total;
    public int counted;
    public int hidden;

    public int regularCount;
    public long regularStars;

    public int uniqueCount;
    /** Of the collectibles, those that have no estimate and count at the lowest resale price. */
    public int uniqueByFloor;
    public double uniqueUsd;

    public int withoutPrice;

    public int floorsTotal;
    public int floorsDone;

    public boolean finished;
    public boolean failed;

    private final LinkedHashMap<Long, Integer> waitingForFloor = new LinkedHashMap<>();
    private String offset = "";
    private boolean pagesFinished;
    private boolean cancelled;
    private int requestId = -1;

    public AsteraGiftCounter(int currentAccount, long dialogId, Runnable onUpdate) {
        this.currentAccount = currentAccount;
        this.dialogId = dialogId;
        this.onUpdate = onUpdate;
    }

    /** Begins, or goes on from where it failed. */
    public void start() {
        if (finished || requestId != -1) {
            return;
        }
        failed = false;
        cancelled = false;
        if (pagesFinished) {
            loadNextFloor();
        } else {
            loadPage();
        }
    }

    public void cancel() {
        cancelled = true;
        if (requestId != -1) {
            ConnectionsManager.getInstance(currentAccount).cancelRequest(requestId, true);
            requestId = -1;
        }
    }

    /** What one star costs in dollars when bought from Telegram. */
    public static double getStarUsd(int currentAccount) {
        final double rate = MessagesController.getInstance(currentAccount).config.starsUsdSellRate1000.get();
        return (rate > 0 ? rate : 2000) / 100000.0;
    }

    public double getRegularUsd() {
        return regularStars * getStarUsd(currentAccount);
    }

    public long getUniqueStars() {
        return Math.round(uniqueUsd / getStarUsd(currentAccount));
    }

    private void loadPage() {
        final TL_stars.getSavedStarGifts req = new TL_stars.getSavedStarGifts();
        req.peer = dialogId == 0 ? new TLRPC.TL_inputPeerSelf() : MessagesController.getInstance(currentAccount).getInputPeer(dialogId);
        req.offset = offset;
        req.limit = PAGE;
        requestId = ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (cancelled) {
                return;
            }
            requestId = -1;
            if (!(res instanceof TL_stars.TL_payments_savedStarGifts)) {
                failed = true;
                onUpdate.run();
                return;
            }
            final TL_stars.TL_payments_savedStarGifts page = (TL_stars.TL_payments_savedStarGifts) res;
            for (TL_stars.SavedStarGift gift : page.gifts) {
                add(gift);
            }
            total = Math.max(page.count, counted);
            if (TextUtils.isEmpty(page.next_offset) || page.gifts.isEmpty() || TextUtils.equals(page.next_offset, offset)) {
                pagesFinished = true;
                total = counted;
                takeKnownFloors();
                floorsTotal = waitingForFloor.size();
                loadNextFloor();
            } else {
                offset = page.next_offset;
                loadPage();
            }
            onUpdate.run();
        }));
    }

    private void add(TL_stars.SavedStarGift saved) {
        counted++;
        if (saved.unsaved) {
            hidden++;
        }
        final TL_stars.StarGift gift = saved.gift;
        if (gift instanceof TL_stars.TL_starGiftUnique) {
            uniqueCount++;
            if (gift.burned) {
                withoutPrice++;
            } else if (gift.value_usd_amount > 0) {
                uniqueUsd += gift.value_usd_amount / 100.0;
            } else {
                final Integer count = waitingForFloor.get(gift.gift_id);
                waitingForFloor.put(gift.gift_id, count == null ? 1 : count + 1);
            }
        } else {
            regularCount++;
            if (gift == null || gift.stars <= 0 || saved.refunded) {
                withoutPrice++;
            } else {
                regularStars += gift.stars;
            }
        }
    }

    private void takeKnownFloors() {
        final long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<Long, Integer>> it = waitingForFloor.entrySet().iterator(); it.hasNext(); ) {
            final Map.Entry<Long, Integer> entry = it.next();
            final double[] floor = floors.get(entry.getKey());
            if (floor != null && Math.abs(now - floor[1]) < FLOOR_FRESH_FOR) {
                addByFloor(entry.getValue(), floor[0]);
                it.remove();
            }
        }
    }

    private void addByFloor(int count, double usd) {
        if (usd > 0) {
            uniqueByFloor += count;
            uniqueUsd += usd * count;
        } else {
            withoutPrice += count;
        }
    }

    private void loadNextFloor() {
        if (waitingForFloor.isEmpty()) {
            finished = true;
            return;
        }
        final long giftId = waitingForFloor.keySet().iterator().next();
        final TL_stars.getResaleStarGifts req = new TL_stars.getResaleStarGifts();
        req.gift_id = giftId;
        req.sort_by_price = true;
        req.offset = "";
        req.limit = 1;
        requestId = ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (cancelled) {
                return;
            }
            requestId = -1;
            // an answer with an error is one that this collection has no market; no answer is worth another try
            if (res == null && (err == null || err.code != 400)) {
                failed = true;
                onUpdate.run();
                return;
            }
            final double usd = getLowestPrice(res);
            floors.put(giftId, new double[]{usd, System.currentTimeMillis()});
            final Integer count = waitingForFloor.remove(giftId);
            addByFloor(count == null ? 0 : count, usd);
            floorsDone++;
            loadNextFloor();
            onUpdate.run();
        }));
    }

    private double getLowestPrice(TLObject res) {
        double lowest = 0;
        if (res instanceof TL_stars.resaleStarGifts) {
            for (TL_stars.StarGift gift : ((TL_stars.resaleStarGifts) res).gifts) {
                double usd = gift.getResellAmount(AmountUtils.Currency.STARS).asDouble() * getStarUsd(currentAccount);
                if (usd <= 0) {
                    usd = gift.getResellAmount(AmountUtils.Currency.TON).asDouble()
                        * MessagesController.getInstance(currentAccount).config.tonUsdRate.get();
                }
                if (usd > 0 && (lowest == 0 || usd < lowest)) {
                    lowest = usd;
                }
            }
        }
        return lowest;
    }
}
