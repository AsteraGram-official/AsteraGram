package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;

/** A control inside a card, with its name above it. */
@SuppressLint("ViewConstructor")
public final class PageBox extends FrameLayout implements PageLive {

    private final TextView title;

    public PageBox(Context context, CharSequence name, View control, HomeColors colors) {
        super(context);
        setClipChildren(false);
        setClipToPadding(false);
        int top = dp(13);
        if (name != null) {
            title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
            title.setTypeface(AndroidUtilities.bold());
            title.setText(name);
            title.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
            title.setTextColor(colors.ink);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            final LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            params.setMargins(dp(15), dp(14), dp(15), 0);
            addView(title, params);
            top = dp(45);
        } else {
            title = null;
        }
        final LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.setMargins(dp(13), top, dp(13), dp(13));
        if (control instanceof PageChips) {
            control.setPadding(0, 0, 0, 0); // the box has its own
        }
        AndroidUtilities.removeFromParent(control);
        addView(control, params);
    }

    @Override
    public void setRunning(boolean running) {
    }

    @Override
    public void setColors(HomeColors colors) {
        if (title != null) {
            title.setTextColor(colors.ink);
        }
    }
}
