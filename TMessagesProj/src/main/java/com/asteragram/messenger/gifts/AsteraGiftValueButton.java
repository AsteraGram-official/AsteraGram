/*

 AsteraGram: the button over the gifts of a profile that opens the count of their price.

*/

package com.asteragram.messenger.gifts;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.asteragram.messenger.utils.ui.AsteraGlassShell;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

public class AsteraGiftValueButton extends FrameLayout {

    public static final int HEIGHT_DP = 54;

    private final RectF rect = new RectF();
    private final TextView textView;

    public AsteraGiftValueButton(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);

        final CharSequence title = LocaleController.getString(R.string.AsteraGiftValueButton);
        final SpannableStringBuilder text = new SpannableStringBuilder("c  ").append(title);
        final ColoredImageSpan icon = new ColoredImageSpan(R.drawable.msg_calculator);
        icon.setSize(dp(20));
        text.setSpan(icon, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        textView = new TextView(context);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        textView.setTypeface(AndroidUtilities.bold());
        textView.setGravity(Gravity.CENTER);
        textView.setSingleLine(true);
        textView.setEllipsize(TextUtils.TruncateAt.END);
        textView.setText(text);
        ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        addView(textView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 16, 0, 16, 0));

        setContentDescription(title);
        ScaleStateListAnimator.apply(this, .02f, 1.2f);
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        rect.set(dp(5), dp(4), getWidth() - dp(5), getHeight() - dp(8));
        final boolean dark = ColorUtils.calculateLuminance(textView.getCurrentTextColor() | 0xFF000000) > .5f;
        AsteraGlassShell.draw(canvas, rect, rect.height() / 2f, 1f, dark, true);
        canvas.save();
        canvas.translate(0, rect.centerY() - getHeight() / 2f);
        super.dispatchDraw(canvas);
        canvas.restore();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(Button.class.getName());
    }
}
