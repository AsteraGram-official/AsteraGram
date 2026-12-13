/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.preferences.components;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Path;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.pm.PackageInfoCompat;

import com.exteragram.messenger.preferences.utils.IconShapeHelper;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RLottieImageView;

public class HeaderSettingsCell extends LinearLayout implements CustomPreferenceCell {

    public final RLottieImageView imageView;
    public final TextView titleTextView;
    public final TextView subtitleTextView;

    private static final int ICON_SIZE_DP = 56;
    private Path shapePath;

    public HeaderSettingsCell(Context context) {
        super(context);

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPaddingRelative(AndroidUtilities.dp(18), AndroidUtilities.dp(14), AndroidUtilities.dp(18), AndroidUtilities.dp(14));

        imageView = new RLottieImageView(context) {
            @Override
            public void draw(@NonNull Canvas canvas) {
                canvas.save();
                canvas.clipPath(getPath());
                super.draw(canvas);
                canvas.restore();
            }
        };
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setImageResource(R.drawable.asteragram_rounded);
        addView(imageView, LayoutHelper.createLinear(ICON_SIZE_DP, ICON_SIZE_DP));

        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(VERTICAL);
        labels.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        labels.setPaddingRelative(AndroidUtilities.dp(14), 0, 0, 0);
        addView(labels, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        titleTextView = new TextView(context);
        titleTextView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        titleTextView.setTypeface(AndroidUtilities.bold());
        titleTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        titleTextView.setText(LocaleController.getString(R.string.exteraAppName));
        titleTextView.setLines(1);
        titleTextView.setMaxLines(1);
        titleTextView.setSingleLine(true);
        titleTextView.setPadding(0, 0, 0, 0);
        titleTextView.setGravity(Gravity.START);
        titleTextView.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(titleTextView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        subtitleTextView = new TextView(context);
        subtitleTextView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        subtitleTextView.setTypeface(AndroidUtilities.regular());
        subtitleTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        subtitleTextView.setLineSpacing(AndroidUtilities.dp(2), 1f);
        PackageInfo info;
        try {
            info = ApplicationLoader.applicationContext.getPackageManager().getPackageInfo(ApplicationLoader.applicationContext.getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException e) {
            throw new RuntimeException(e);
        }
        var sb = new StringBuilder(BuildVars.BUILD_VERSION_STRING);
        if (info != null) {
            sb.append(" (").append(PackageInfoCompat.getLongVersionCode(info)).append(")");
        }
        subtitleTextView.setText(sb);
        subtitleTextView.setGravity(Gravity.START);
        subtitleTextView.setSingleLine(true);
        subtitleTextView.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(subtitleTextView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.START, 0, 2, 0, 0));
    }

    private Path getPath() {
        if (shapePath == null) {
            shapePath = IconShapeHelper.INSTANCE.getFinalIconShapePath(ICON_SIZE_DP, ICON_SIZE_DP, 14);
        }
        return shapePath;
    }

    @Override
    public void invalidate() {
        shapePath = null;
        if (imageView != null) {
            imageView.invalidate();
        }
        super.invalidate();
    }

    @Override
    public boolean isSameCell(@Nullable Object object) {
        if (this == object) return true;
        if (!(object instanceof HeaderSettingsCell other)) return false;
        return imageView.equals(other.imageView) &&
                titleTextView.equals(other.titleTextView) &&
                subtitleTextView.equals(other.subtitleTextView);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
    }
}
