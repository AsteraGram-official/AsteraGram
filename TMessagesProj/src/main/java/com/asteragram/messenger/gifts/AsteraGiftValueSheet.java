/*

 AsteraGram: the window with the price of all the gifts of a profile, in stars and in a currency of choice.

*/

package com.asteragram.messenger.gifts;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.asteragram.messenger.utils.ui.AsteraGlassShell;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LineProgressView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Stars.StarsIntroActivity;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.util.ArrayList;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

public class AsteraGiftValueSheet extends BottomSheet implements NotificationCenter.NotificationCenterDelegate {

    private final int account;
    /** The gifts are of the own profile or channel: the hidden ones come too. */
    private final boolean seesHidden;
    private final AsteraGiftCounter counter;
    private final AsteraCurrencyRates rates = AsteraCurrencyRates.getInstance();
    private final Runnable onRates = this::update;

    private final AnimatedTextView starsView;
    private final AnimatedTextView moneyView;
    private final TextView statusView;
    private final LineProgressView progressView;
    private final Row regularRow;
    private final Row uniqueRow;
    private final Row withoutPriceRow;
    private final Row currencyRow;
    private final TextView infoView;
    private final ButtonWithCounterView button;

    private boolean closed;

    public AsteraGiftValueSheet(Context context, int currentAccount, long dialogId, boolean seesHidden, Theme.ResourcesProvider resourcesProvider) {
        super(context, false, resourcesProvider);
        this.account = currentAccount;
        this.seesHidden = seesHidden;
        fixNavigationBar();

        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), dp(20), dp(16), dp(8));

        final TextView titleView = createText(context, 20, Theme.key_dialogTextBlack, true);
        titleView.setText(getString(R.string.AsteraGiftValueTitle));
        layout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final String name = dialogId == 0 ? null : DialogObject.getName(currentAccount, dialogId);
        if (!TextUtils.isEmpty(name)) {
            final TextView nameView = createText(context, 14, Theme.key_dialogTextGray3, false);
            nameView.setSingleLine(true);
            nameView.setEllipsize(TextUtils.TruncateAt.END);
            nameView.setText(name);
            layout.addView(nameView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        }

        starsView = createNumber(context, 34, Theme.key_dialogTextBlack);
        layout.addView(starsView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44, 0, 14, 0, 0));
        moneyView = createNumber(context, 20, Theme.key_dialogTextBlack);
        layout.addView(moneyView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 28));

        statusView = createText(context, 14, Theme.key_dialogTextGray3, false);
        layout.addView(statusView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));

        progressView = new LineProgressView(context);
        progressView.setProgressColor(getThemedColor(Theme.key_dialogTextBlack));
        progressView.setBackColor(Theme.multAlpha(getThemedColor(Theme.key_dialogTextBlack), .12f));
        layout.addView(progressView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 4, 24, 10, 24, 4));

        regularRow = new Row(context, getString(R.string.AsteraGiftValueRegular));
        layout.addView(regularRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));
        uniqueRow = new Row(context, getString(R.string.AsteraGiftValueUnique));
        layout.addView(uniqueRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
        withoutPriceRow = new Row(context, getString(R.string.AsteraGiftValueNoPrice));
        withoutPriceRow.subtitle.setText(getString(R.string.AsteraGiftValueNoPriceInfo));
        layout.addView(withoutPriceRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
        currencyRow = new Row(context, getString(R.string.AsteraGiftValueCurrency));
        currencyRow.setOnClickListener(v -> chooseCurrency());
        ScaleStateListAnimator.apply(currencyRow, .02f, 1.2f);
        layout.addView(currencyRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));

        infoView = createText(context, 13, Theme.key_dialogTextGray3, false);
        infoView.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        infoView.setLineSpacing(dp(2), 1f);
        layout.addView(infoView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 6, 14, 6, 0));

        counter = new AsteraGiftCounter(currentAccount, dialogId, this::update);

        button = new ButtonWithCounterView(context, true, resourcesProvider);
        button.setRound();
        button.setText(getString(R.string.Close), false);
        button.setOnClickListener(v -> {
            if (counter.failed) {
                counter.start();
                update();
            } else {
                dismiss();
            }
        });
        layout.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 16, 0, 0));

        final ScrollView scrollView = new ScrollView(context);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.addView(layout);
        setCustomView(scrollView);

        update();
    }

    @Override
    public void show() {
        super.show();
        NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.didUpdateConnectionState);
        rates.load(account, onRates);
        counter.start();
        update();
    }

    @Override
    public void dismiss() {
        stop();
        super.dismiss();
    }

    @Override
    public void dismissInternal() {
        stop();
        super.dismissInternal();
    }

    private void stop() {
        if (closed) {
            return;
        }
        closed = true;
        counter.cancel();
        rates.removeCallback(onRates);
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.didUpdateConnectionState);
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.didUpdateConnectionState) {
            update();
        }
    }

    private void update() {
        if (closed) {
            return;
        }
        final TL_wallet.currencyRate rate = rates.getSelected(account);
        final long uniqueStars = counter.getUniqueStars();
        starsView.setText(stars(counter.regularStars + uniqueStars, .9f));
        moneyView.setText("≈ " + AsteraCurrencyRates.format(counter.getRegularUsd() + counter.uniqueUsd, rate));

        statusView.setText(getStatus());
        final boolean running = !counter.finished;
        progressView.setVisibility(running ? View.VISIBLE : View.INVISIBLE);
        if (counter.floorsTotal > 0) {
            progressView.setProgress(counter.floorsDone / (float) counter.floorsTotal, true);
        } else {
            progressView.setProgress(counter.total == 0 ? 0 : counter.counted / (float) counter.total, true);
        }

        regularRow.subtitle.setText(getCount(counter.regularCount));
        regularRow.setValue(counter.regularStars, counter.getRegularUsd(), rate);
        String unique = getCount(counter.uniqueCount);
        if (counter.uniqueByFloor > 0) {
            unique += "\n" + formatString(R.string.AsteraGiftValueByFloor, number(counter.uniqueByFloor));
        }
        uniqueRow.subtitle.setText(unique);
        uniqueRow.setValue(uniqueStars, counter.uniqueUsd, rate);
        withoutPriceRow.setVisibility(counter.withoutPrice > 0 ? View.VISIBLE : View.GONE);
        withoutPriceRow.value.setText(number(counter.withoutPrice));

        currencyRow.subtitle.setText(AsteraCurrencyRates.getTitle(rate));
        currencyRow.value.setText(rate.currency + "  ›");

        infoView.setText(getInfo());
        button.setText(getString(counter.failed ? R.string.Retry : R.string.Close), true);
    }

    private String getStatus() {
        if (counter.finished) {
            return counter.counted == 0
                ? getString(R.string.AsteraGiftValueEmpty)
                : formatString(R.string.AsteraGiftValueDone, number(counter.counted));
        }
        if (counter.failed) {
            return formatString(R.string.AsteraGiftValueFailed, number(counter.counted), number(counter.total));
        }
        if (ConnectionsManager.getInstance(account).getConnectionState() == ConnectionsManager.ConnectionStateWaitingForNetwork) {
            return getString(R.string.AsteraGiftValueNoNetwork);
        }
        if (counter.floorsTotal > 0) {
            return formatString(R.string.AsteraGiftValueFloors, number(counter.floorsDone), number(counter.floorsTotal));
        }
        if (counter.total == 0) {
            return getString(R.string.AsteraGiftValueStarting);
        }
        return formatString(R.string.AsteraGiftValueProgress, number(counter.counted), number(counter.total));
    }

    private String getInfo() {
        final StringBuilder text = new StringBuilder();
        text.append(getString(R.string.AsteraGiftValueInfoRegular));
        text.append("\n\n").append(getString(R.string.AsteraGiftValueInfoUnique));
        if (!seesHidden) {
            text.append("\n\n").append(getString(R.string.AsteraGiftValueInfoHiddenOther));
        } else if (counter.hidden > 0) {
            text.append("\n\n").append(formatString(R.string.AsteraGiftValueInfoHiddenOwn, number(counter.hidden)));
        }
        text.append("\n\n").append(formatString(R.string.AsteraGiftValueInfoStar, String.valueOf(Math.round(AsteraGiftCounter.getStarUsd(account) * 100000) / 100000.0)));
        if (rates.getSource() != null) {
            text.append(" ").append(formatString(R.string.AsteraGiftValueInfoRates, rates.getSource(), LocaleController.formatDateTime(rates.getTime() / 1000, true)));
        } else if (!rates.isLoading()) {
            text.append(" ").append(getString(R.string.AsteraGiftValueInfoNoRates));
        }
        return text.toString();
    }

    private void chooseCurrency() {
        final ArrayList<TL_wallet.currencyRate> list = rates.getList(account);
        final String selected = rates.getSelected(account).currency;
        final CharSequence[] items = new CharSequence[list.size()];
        for (int i = 0; i < items.length; ++i) {
            final TL_wallet.currencyRate rate = list.get(i);
            items[i] = rate.currency + "  " + AsteraCurrencyRates.getTitle(rate) + (TextUtils.equals(rate.currency, selected) ? "  ✓" : "");
        }
        new AlertDialog.Builder(getContext(), resourcesProvider)
            .setTitle(getString(R.string.AsteraGiftValueCurrency))
            .setItems(items, (dialog, which) -> {
                if (which >= 0 && which < list.size()) {
                    rates.select(list.get(which).currency);
                    update();
                }
            })
            .setNegativeButton(getString(R.string.Cancel), null)
            .show();
    }

    private static String number(long value) {
        return LocaleController.formatNumber(value, ' ');
    }

    private static String getCount(int count) {
        return formatString(R.string.AsteraGiftValueCount, number(count));
    }

    private static CharSequence stars(long value, float scale) {
        return StarsIntroActivity.replaceStarsWithPlain("⭐️" + number(value), scale);
    }

    private TextView createText(Context context, int size, int colorKey, boolean bold) {
        final TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setTextColor(getThemedColor(colorKey));
        view.setGravity(Gravity.CENTER);
        if (bold) {
            view.setTypeface(AndroidUtilities.bold());
        }
        return view;
    }

    private AnimatedTextView createNumber(Context context, int size, int colorKey) {
        final AnimatedTextView view = new AnimatedTextView(context, false, true, true);
        view.setTextSize(dp(size));
        view.setTextColor(getThemedColor(colorKey));
        view.setTypeface(AndroidUtilities.bold());
        view.setGravity(Gravity.CENTER);
        return view;
    }

    /** A row in a glass shell: its name with a line under it, and the value on the other side. */
    private class Row extends LinearLayout {

        private final RectF rect = new RectF();
        private final boolean dark = ColorUtils.calculateLuminance(AsteraGiftValueSheet.this.getThemedColor(Theme.key_dialogTextBlack) | 0xFF000000) > .5f;
        final TextView subtitle;
        final TextView value;
        private final TextView money;

        Row(Context context, String name) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(dp(58));
            setPadding(dp(16), dp(9), dp(16), dp(9));

            final LinearLayout left = new LinearLayout(context);
            left.setOrientation(VERTICAL);
            final TextView title = createText(context, 16, Theme.key_dialogTextBlack, true);
            title.setGravity(Gravity.START);
            title.setText(name);
            left.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            subtitle = createText(context, 13, Theme.key_dialogTextGray3, false);
            subtitle.setGravity(Gravity.START);
            left.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
            addView(left, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

            final LinearLayout right = new LinearLayout(context);
            right.setOrientation(VERTICAL);
            value = createText(context, 16, Theme.key_dialogTextBlack, true);
            value.setGravity(Gravity.END);
            right.addView(value, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.END));
            money = createText(context, 13, Theme.key_dialogTextGray3, false);
            money.setGravity(Gravity.END);
            money.setVisibility(GONE);
            right.addView(money, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.END, 0, 1, 0, 0));
            addView(right, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        }

        void setValue(long stars, double usd, TL_wallet.currencyRate rate) {
            value.setText(stars(stars, .8f));
            money.setText("≈ " + AsteraCurrencyRates.format(usd, rate));
            money.setVisibility(VISIBLE);
        }

        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            rect.set(0, 0, getWidth(), getHeight());
            AsteraGlassShell.draw(canvas, rect, dp(20), 1f, dark, true);
            super.dispatchDraw(canvas);
        }
    }
}
