/*

 AsteraGram: the currencies in which the value of gifts is shown. The rates come from Telegram itself, the same as in
 its wallet; when it doesn't give them, from exchangerate-api.com. The last rates are kept for when there is no network.

*/

package com.asteragram.messenger.gifts;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.utils.BillingUtilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.tl.TL_wallet;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Currency;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AsteraCurrencyRates {

    public static final String SOURCE_TELEGRAM = "Telegram";
    private static final String SOURCE_WEB = "exchangerate-api.com";
    private static final String WEB_URL = "https://open.er-api.com/v6/latest/USD";

    private static final String USD = "USD";
    private static final long FRESH_FOR = 60 * 60 * 1000L;
    /** Shown first in the list, after the chosen one and the one of the phone number's country. */
    private static final String[] POPULAR = {USD, "EUR", "RUB", "UAH", "KZT", "BYN", "AMD", "GEL", "UZS", "TRY"};

    private static AsteraCurrencyRates instance;

    /** Main thread only. */
    public static AsteraCurrencyRates getInstance() {
        if (instance == null) {
            instance = new AsteraCurrencyRates();
        }
        return instance;
    }

    private final HashMap<String, TL_wallet.currencyRate> rates = new HashMap<>();
    private String source;
    private long time;
    private String chosen;
    private boolean loading;
    private final ArrayList<Runnable> callbacks = new ArrayList<>();

    private AsteraCurrencyRates() {
        final SharedPreferences prefs = prefs();
        chosen = prefs.getString("currency", null);
        source = prefs.getString("source", null);
        time = prefs.getLong("time", 0);
        final HashMap<String, Double> saved = new HashMap<>();
        try {
            final String json = prefs.getString("rates", null);
            if (json != null) {
                readRates(new JSONObject(json), saved);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        for (TL_wallet.currencyRate rate : build(saved)) {
            rates.put(rate.currency, rate);
        }
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("astera_gift_value", Context.MODE_PRIVATE);
    }

    /** The chosen currency, or dollars while there is no rate of it. */
    public TL_wallet.currencyRate getSelected(int currentAccount) {
        TL_wallet.currencyRate rate = chosen == null ? null : rates.get(chosen);
        if (rate == null && chosen == null) {
            rate = rates.get(getCountryCurrency(currentAccount));
        }
        return rate == null ? rates.get(USD) : rate;
    }

    public void select(String currency) {
        chosen = currency;
        prefs().edit().putString("currency", currency).apply();
    }

    /** Null when there are no rates: only dollars, the currency in which Telegram sells stars. */
    public String getSource() {
        return source;
    }

    public long getTime() {
        return time;
    }

    public boolean isLoading() {
        return loading;
    }

    public ArrayList<TL_wallet.currencyRate> getList(int currentAccount) {
        final LinkedHashSet<String> first = new LinkedHashSet<>();
        first.add(getSelected(currentAccount).currency);
        final String country = getCountryCurrency(currentAccount);
        if (country != null) {
            first.add(country);
        }
        Collections.addAll(first, POPULAR);

        final ArrayList<TL_wallet.currencyRate> result = new ArrayList<>();
        for (String currency : first) {
            final TL_wallet.currencyRate rate = rates.get(currency);
            if (rate != null) {
                result.add(rate);
            }
        }
        final ArrayList<TL_wallet.currencyRate> other = new ArrayList<>();
        for (TL_wallet.currencyRate rate : rates.values()) {
            if (!first.contains(rate.currency)) {
                other.add(rate);
            }
        }
        Collections.sort(other, (a, b) -> getTitle(a).compareToIgnoreCase(getTitle(b)));
        result.addAll(other);
        return result;
    }

    public static String getTitle(TL_wallet.currencyRate rate) {
        try {
            final Locale locale = LocaleController.getInstance().getCurrentLocale();
            final String title = Currency.getInstance(rate.currency).getDisplayName(locale);
            if (!TextUtils.isEmpty(title) && !TextUtils.equals(title, rate.currency)) {
                return title.substring(0, 1).toUpperCase(locale) + title.substring(1);
            }
        } catch (Exception ignore) {
        }
        return TextUtils.isEmpty(rate.title) ? rate.currency : rate.title;
    }

    private static String getCountryCurrency(int currentAccount) {
        try {
            final String country = MessagesController.getInstance(currentAccount).config.phoneCountryIso2.get();
            return Currency.getInstance(new Locale("", country.toUpperCase(Locale.US))).getCurrencyCode();
        } catch (Exception ignore) {
            return null;
        }
    }

    public static String format(double usd, TL_wallet.currencyRate rate) {
        double value = usd * rate.rate;
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            value = 0;
        }
        // kopecks say nothing in a sum of thousands
        final int digits = Math.abs(value) >= 1000 ? 0 : Math.max(0, Math.min(rate.exp, 3));
        final DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        final boolean grouping = !TextUtils.isEmpty(rate.thousandsSeparator);
        if (grouping) {
            final char separator = rate.thousandsSeparator.charAt(0);
            symbols.setGroupingSeparator(separator == ' ' ? '\u00A0' : separator);
        }
        symbols.setDecimalSeparator(TextUtils.isEmpty(rate.decimalSeparator) ? '.' : rate.decimalSeparator.charAt(0));
        final DecimalFormat formatter = new DecimalFormat("#,##0", symbols);
        formatter.setGroupingUsed(grouping);
        formatter.setMinimumFractionDigits(digits);
        formatter.setMaximumFractionDigits(digits);
        final String number = formatter.format(BigDecimal.valueOf(value).setScale(digits, RoundingMode.HALF_UP));
        final String symbol = TextUtils.isEmpty(rate.symbol) ? rate.currency : rate.symbol;
        final String space = rate.spaceBetween ? "\u00A0" : "";
        return rate.symbolLeft ? symbol + space + number : number + space + symbol;
    }

    /** Loads the rates when the kept ones are older than an hour; the callback comes on the main thread. */
    public void load(int currentAccount, Runnable callback) {
        if (source != null && Math.abs(System.currentTimeMillis() - time) < FRESH_FOR) {
            return;
        }
        callbacks.add(callback);
        if (loading) {
            return;
        }
        loading = true;
        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(new TL_wallet.getCurrencyRates(), (res, err) -> Utilities.globalQueue.postRunnable(() -> {
            final HashMap<String, Double> loaded = new HashMap<>();
            if (res != null && res.rates != null) {
                for (TL_wallet.currencyRate rate : res.rates) {
                    if (rate != null) {
                        putRate(loaded, rate.currency, rate.rate);
                    }
                }
            }
            String from = SOURCE_TELEGRAM;
            // dollars alone are no choice
            if (loaded.size() < 2) {
                loaded.clear();
                loadFromWeb(loaded);
                from = SOURCE_WEB;
            }
            apply(loaded, from);
        }));
    }

    public void removeCallback(Runnable callback) {
        callbacks.remove(callback);
    }

    private void apply(HashMap<String, Double> loaded, String from) {
        final List<TL_wallet.currencyRate> built = loaded.size() < 2 ? null : build(loaded);
        final String json = built == null ? null : new JSONObject(loaded).toString();
        AndroidUtilities.runOnUIThread(() -> {
            loading = false;
            if (built != null) {
                rates.clear();
                for (TL_wallet.currencyRate rate : built) {
                    rates.put(rate.currency, rate);
                }
                source = from;
                time = System.currentTimeMillis();
                prefs().edit().putString("rates", json).putString("source", source).putLong("time", time).apply();
            }
            final ArrayList<Runnable> run = new ArrayList<>(callbacks);
            callbacks.clear();
            for (Runnable callback : run) {
                callback.run();
            }
        });
    }

    private static void loadFromWeb(HashMap<String, Double> out) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(WEB_URL).openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            if (connection.getResponseCode() != 200) {
                return;
            }
            final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream in = connection.getInputStream()) {
                final byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    bytes.write(buffer, 0, read);
                }
            }
            final JSONObject json = new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
            if ("success".equals(json.optString("result")) && USD.equals(json.optString("base_code"))) {
                readRates(json.getJSONObject("rates"), out);
            }
        } catch (Exception e) {
            FileLog.e(e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static void readRates(JSONObject json, HashMap<String, Double> out) {
        for (Iterator<String> it = json.keys(); it.hasNext(); ) {
            final String currency = it.next();
            putRate(out, currency, json.optDouble(currency, 0));
        }
    }

    private static void putRate(HashMap<String, Double> out, String currency, double rate) {
        if (TextUtils.isEmpty(currency) || !(rate > 0) || Double.isInfinite(rate) || "XDR".equals(currency) || "CLF".equals(currency)) {
            return;
        }
        try {
            // a list from the web has codes of its own too
            Currency.getInstance(currency);
            out.put(currency, rate);
        } catch (IllegalArgumentException ignore) {
        }
    }

    private static List<TL_wallet.currencyRate> build(HashMap<String, Double> values) {
        final TL_wallet.currencyRates result = new TL_wallet.currencyRates();
        for (Map.Entry<String, Double> entry : values.entrySet()) {
            if (!USD.equals(entry.getKey())) {
                result.rates.add(create(entry.getKey(), entry.getValue()));
            }
        }
        result.rates.add(create(USD, 1.0));
        BillingUtilities.fillTitles(result);
        for (TL_wallet.currencyRate rate : result.rates) {
            if ("AED".equals(rate.currency)) {
                // its sign is only in a font of the wallet
                rate.symbol = rate.currency;
            }
        }
        return result.rates;
    }

    private static TL_wallet.currencyRate create(String currency, double value) {
        final TL_wallet.currencyRate rate = new TL_wallet.currencyRate();
        rate.currency = currency;
        rate.rate = value;
        // what fillTitles leaves when it can't read the list of currencies
        rate.title = currency;
        rate.symbol = USD.equals(currency) ? "$" : currency;
        rate.symbolLeft = USD.equals(currency);
        rate.spaceBetween = !rate.symbolLeft;
        rate.thousandsSeparator = ",";
        rate.decimalSeparator = ".";
        rate.exp = 2;
        return rate;
    }
}
