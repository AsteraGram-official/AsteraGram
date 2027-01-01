package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.Components.EditTextBoldCursor;

/** A line for a few words, of glass. */
@SuppressLint("ViewConstructor")
public final class PageField extends EditTextBoldCursor implements PageLive {

    public PageField(Context context, CharSequence hint, HomeColors colors) {
        super(context);
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        setTypeface(AndroidUtilities.regular());
        setSingleLine(true);
        setHint(hint);
        setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        setGravity(Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT));
        setPadding(dp(16), 0, dp(16), 0);
        setMinimumHeight(dp(50));
        setCursorWidth(1.5f);
        setColors(colors);
    }

    @Override
    public void setRunning(boolean running) {
    }

    @Override
    public void setColors(HomeColors colors) {
        setTextColor(colors.ink);
        setHintTextColor(HomeScene.alpha(colors.sub, .85f));
        setCursorColor(colors.readable(colors.a, .1f));
        final GradientDrawable plate = new GradientDrawable();
        plate.setColor(colors.soft);
        plate.setCornerRadius(dpf2(18));
        plate.setStroke(Math.max(1, Math.round(dpf2(1.1f))), colors.line);
        setBackground(plate);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(50), MeasureSpec.EXACTLY));
    }
}
