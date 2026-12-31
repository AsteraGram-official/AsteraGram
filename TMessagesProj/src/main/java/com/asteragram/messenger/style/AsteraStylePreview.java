package com.asteragram.messenger.style;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.asteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;

/** AsteraGram: the own avatar and name with the picked colors, as others see them. */
@SuppressLint("ViewConstructor")
public class AsteraStylePreview extends LinearLayout {

    private final int account;
    private final Theme.ResourcesProvider resourcesProvider;
    private final BackupImageView avatarView;
    private final TextView nameView;
    private final TextView infoView;

    public AsteraStylePreview(Context context, int account, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.account = account;
        this.resourcesProvider = resourcesProvider;
        setOrientation(VERTICAL);
        setPadding(dp(16), dp(20), dp(16), dp(18));

        final TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
        avatarView = new BackupImageView(context) {
            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                AsteraUserStyle.drawFrame(canvas, UserConfig.getInstance(account).getClientUserId(), getImageReceiver());
            }
        };
        avatarView.setRoundRadius(ExteraConfig.getAvatarCorners(88));
        if (user != null) {
            avatarView.setForUserOrChat(user, new AvatarDrawable(user));
        }
        addView(avatarView, LayoutHelper.createLinear(88, 88, Gravity.CENTER_HORIZONTAL));

        nameView = new TextView(context);
        nameView.setTextSize(20);
        nameView.setTypeface(AndroidUtilities.bold());
        nameView.setGravity(Gravity.CENTER);
        nameView.setSingleLine();
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        nameView.setText(user == null ? "" : Emoji.replaceEmoji(UserObject.getUserName(user), nameView.getPaint().getFontMetricsInt(), false));
        addView(nameView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 0));

        infoView = new TextView(context);
        infoView.setTextSize(14);
        infoView.setGravity(Gravity.CENTER);
        infoView.setText(LocaleController.getString(R.string.AsteraMyStylePreview));
        addView(infoView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
        update();
    }

    public void update() {
        final int color = AsteraUserStyle.getNameColor(UserConfig.getInstance(account).getClientUserId(), resourcesProvider);
        nameView.setTextColor(color != 0 ? color : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
        infoView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider));
        avatarView.invalidate();
    }
}
