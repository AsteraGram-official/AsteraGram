package com.asteragram.messenger.deleted;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;

import com.asteragram.messenger.ExteraConfig;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.Components.ColoredImageSpan;

/** AsteraGram: how a deleted message looks in its chat: faded, with a mark before the time. See the settings of the mod. */
public final class DeletedMark {

    public static final int ICON_NONE = 0;

    private static final int[] ICONS = {
        0, R.drawable.astera_mark_arrow, R.drawable.astera_mini_deleted, R.drawable.astera_mark_cross, R.drawable.astera_mark_ban, R.drawable.astera_mark_eye
    };

    private DeletedMark() {
    }

    public static int[] getIcons() {
        return ICONS;
    }

    public static int getIcon() {
        final int index = ExteraConfig.getDeletedMarkIcon();
        return index >= 0 && index < ICONS.length ? ICONS[index] : 0;
    }

    public static String getText() {
        final String text = ExteraConfig.getDeletedMarkText().trim();
        return TextUtils.isEmpty(text) ? LocaleController.getString(R.string.AsteraDeletedMark) : text;
    }

    /** Of a whole message, 1 is not faded. */
    public static float getAlpha() {
        return Math.max(10, Math.min(100, ExteraConfig.getDeletedOpacity())) / 100f;
    }

    /** The mark, then the time. */
    public static CharSequence before(CharSequence time) {
        final SpannableStringBuilder result = new SpannableStringBuilder();
        final int icon = getIcon(), color = ExteraConfig.getDeletedMarkColor();
        if (icon != 0) {
            result.append("\uFFFC ");
            final ColoredImageSpan span = new ColoredImageSpan(icon, ColoredImageSpan.ALIGN_CENTER);
            span.setSize(dp(11));
            if (color != 0) {
                span.setOverrideColor(color);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                span.setContentDescription(LocaleController.getString(R.string.AsteraGhostDeletedMarker));
            }
            result.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        final int start = result.length();
        result.append(getText());
        if (color != 0) {
            result.setSpan(new ForegroundColorSpan(color), start, result.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return result.append(' ').append(time);
    }
}
