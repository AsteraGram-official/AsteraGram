package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;

/** What a card says when there is nothing in it. */
@SuppressLint("ViewConstructor")
public final class PageEmpty extends LinearLayout implements PageLive {

    private final TextView title, info;

    public PageEmpty(Context context, PageIcon icon, CharSequence name, CharSequence about, HomeColors colors) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setPadding(dp(24), dp(26), dp(24), dp(28));
        final Icon picture = new Icon(context, icon);
        addView(picture, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        title = text(context, name, 17);
        title.setTypeface(AndroidUtilities.bold());
        info = about == null ? null : text(context, about, 14);
        picture.setColors(colors);
        setColors(colors);
    }

    private TextView text(Context context, CharSequence value, int size) {
        final TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setText(value);
        view.setGravity(Gravity.CENTER);
        final LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(size == 17 ? 12 : 4);
        addView(view, params);
        return view;
    }

    @Override
    public void setRunning(boolean running) {
    }

    @Override
    public void setColors(HomeColors colors) {
        title.setTextColor(colors.ink);
        if (info != null) {
            info.setTextColor(colors.sub);
        }
    }

    private static final class Icon extends PageScene {

        private final PageIcon icon;

        Icon(Context context, PageIcon icon) {
            super(context, 60, 60);
            this.icon = icon;
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            canvas.save();
            canvas.translate(0, -3 * wave(now, 4200, 0));
            plate(canvas, icon, colors.tone(0), width / 2f, 30, 54, 18, 1);
            canvas.restore();
        }
    }
}
