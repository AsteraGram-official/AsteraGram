package com.asteragram.messenger.holiday;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

public final class AsteraYearRecapBanner extends LinearLayout implements Theme.Colorable {
    private final Theme.ResourcesProvider resourcesProvider;
    private final ImageView icon;
    private final ImageView close;
    private final TextView title;
    private final TextView subtitle;

    public AsteraYearRecapBanner(Context context, Theme.ResourcesProvider resourcesProvider, Runnable open, Runnable dismiss) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(3), AndroidUtilities.dp(2), AndroidUtilities.dp(3));
        icon = new ImageView(context);
        icon.setImageResource(R.drawable.msg_stats);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        addView(icon, LayoutHelper.createLinear(36, 36));

        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        params.setMarginStart(AndroidUtilities.dp(6));
        params.setMarginEnd(AndroidUtilities.dp(6));
        addView(labels, params);
        title = makeLabel(context, R.string.AsteraYearRecapTitle, 14, true);
        subtitle = makeLabel(context, R.string.AsteraYearRecapBannerSubtitle, 12, false);
        labels.addView(title);
        labels.addView(subtitle);

        close = new ImageView(context);
        close.setImageResource(R.drawable.msg_close);
        close.setScaleType(ImageView.ScaleType.CENTER);
        close.setContentDescription(LocaleController.getString(R.string.Close));
        addView(close, LayoutHelper.createLinear(44, 44));
        close.setOnClickListener(view -> dismiss.run());
        setOnClickListener(view -> open.run());
        updateColors();
    }

    private static TextView makeLabel(Context context, int string, float size, boolean bold) {
        TextView label = new TextView(context);
        label.setText(LocaleController.getString(string));
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        label.setTypeface(bold ? AndroidUtilities.bold() : AndroidUtilities.regular());
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        return label;
    }

    @Override
    public void updateColors() {
        int background = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        int primary = readable(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider), background);
        int secondary = readable(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider), background);
        icon.setColorFilter(primary);
        title.setTextColor(primary);
        subtitle.setTextColor(secondary);
        close.setColorFilter(secondary);
        close.setBackground(Theme.createSelectorDrawable(Theme.multAlpha(secondary, .12f)));
    }

    private static int readable(int color, int background) {
        int opaqueBackground = ColorUtils.setAlphaComponent(background, 255);
        if (ColorUtils.calculateContrast(color, opaqueBackground) >= 4.5) {
            return color;
        }
        return ColorUtils.calculateContrast(Color.WHITE, opaqueBackground) >= ColorUtils.calculateContrast(Color.BLACK, opaqueBackground) ? Color.WHITE : Color.BLACK;
    }
}
