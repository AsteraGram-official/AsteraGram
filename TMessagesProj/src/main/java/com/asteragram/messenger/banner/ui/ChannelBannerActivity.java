/*

 AsteraGram: channel/group cover banner screen.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.banner.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.asteragram.messenger.banner.AsteraChannelBanner;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

public class ChannelBannerActivity extends BaseFragment {

    private static final int PICK_PHOTO = 7751;

    private final long chatId;
    private String username;
    private String code;
    private boolean busy;
    private LinearLayout content;

    public ChannelBannerActivity(long chatId) {
        this.chatId = chatId;
    }

    @Override
    public boolean onFragmentCreate() {
        TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(chatId);
        username = chat != null ? ChatObject.getPublicUsername(chat) : null;
        return super.onFragmentCreate();
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(getString(R.string.AsteraChannelBannerMenu));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        FrameLayout frame = new FrameLayout(context);
        frame.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        ScrollView scroll = new ScrollView(context);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(16), dp(16), dp(24));
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        frame.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        fragmentView = frame;

        if (username != null) {
            requestCode();
        }
        rebuild();
        return fragmentView;
    }

    private void rebuild() {
        if (content == null) {
            return;
        }
        Context context = content.getContext();
        content.removeAllViews();

        if (username == null) {
            TextView info = new TextView(context);
            info.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText4));
            info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            info.setGravity(Gravity.CENTER_HORIZONTAL);
            info.setText(getString(R.string.AsteraChannelBannerPublicOnly));
            content.addView(info, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 24, 8, 0));
            return;
        }

        TextView step1 = new TextView(context);
        step1.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        step1.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        step1.setText(LocaleController.formatString(R.string.AsteraChannelBannerStep1, "@" + username));
        content.addView(step1, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 4, 4, 0));

        TextView codeView = new TextView(context);
        codeView.setText(code != null ? code : "…");
        codeView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        codeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        codeView.setTypeface(AndroidUtilities.bold());
        codeView.setGravity(Gravity.CENTER);
        codeView.setPadding(dp(16), dp(14), dp(16), dp(14));
        codeView.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(12), getThemedColor(Theme.key_windowBackgroundWhite), getThemedColor(Theme.key_listSelector)));
        codeView.setOnClickListener(v -> {
            if (code != null) {
                AndroidUtilities.addToClipboard(code);
                toast(getString(R.string.AsteraChannelBannerCodeCopied));
            }
        });
        content.addView(codeView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 12, 4, 0));

        ButtonWithCounterView pickButton = new ButtonWithCounterView(context, getResourceProvider());
        pickButton.setText(getString(busy ? R.string.AsteraBannerWait : R.string.AsteraChannelBannerPick), false);
        pickButton.setOnClickListener(v -> {
            if (busy || code == null) {
                return;
            }
            pick();
        });
        content.addView(pickButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 18, 0, 0));

        TextView remove = new TextView(context);
        remove.setText(getString(R.string.AsteraChannelBannerRemove));
        remove.setTextColor(getThemedColor(Theme.key_text_RedRegular));
        remove.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        remove.setTypeface(AndroidUtilities.bold());
        remove.setGravity(Gravity.CENTER);
        remove.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(12), getThemedColor(Theme.key_windowBackgroundWhite), Theme.multAlpha(getThemedColor(Theme.key_text_RedRegular), 0.12f)));
        remove.setOnClickListener(v -> {
            if (busy || code == null) {
                return;
            }
            busy = true;
            rebuild();
            AsteraChannelBanner.removeBanner(username, error -> {
                busy = false;
                toast(error == null ? getString(R.string.AsteraBannerRemoved) : mapError(error));
                rebuild();
            });
        });
        content.addView(remove, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 10, 0, 0));

        TextView info = new TextView(context);
        info.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText4));
        info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        info.setGravity(Gravity.CENTER_HORIZONTAL);
        info.setText(getString(R.string.AsteraChannelBannerInfo));
        content.addView(info, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 16, 8, 0));
    }

    private void requestCode() {
        AsteraChannelBanner.requestCode(username, (c, error) -> {
            if (c != null) {
                code = c;
            }
            rebuild();
        });
    }

    private void pick() {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, PICK_PHOTO);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void toast(String text) {
        if (getParentActivity() != null && text != null) {
            Toast.makeText(getParentActivity(), text, Toast.LENGTH_LONG).show();
        }
    }

    private String mapError(String error) {
        if (error == null) {
            return null;
        }
        switch (error) {
            case "code_not_found":
            case "no_code":
                return getString(R.string.AsteraChannelBannerCodeMissing);
            case "too_big":
                return getString(R.string.AsteraBannerErrorPhoto);
            default:
                return getString(R.string.AsteraTranscribeError);
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != PICK_PHOTO) {
            return;
        }
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null || username == null) {
            return;
        }
        final Uri uri = data.getData();
        busy = true;
        rebuild();
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bitmap = null;
            try {
                bitmap = ImageLoader.loadBitmap(null, uri, 1440, 1440, true);
            } catch (Throwable t) {
                FileLog.e(t);
            }
            final Bitmap picked = bitmap;
            AndroidUtilities.runOnUIThread(() -> {
                if (picked == null) {
                    busy = false;
                    toast(getString(R.string.AsteraBannerErrorPhoto));
                    rebuild();
                    return;
                }
                AsteraChannelBanner.setBanner(username, picked, error -> {
                    busy = false;
                    toast(error == null ? getString(R.string.AsteraBannerDone) : mapError(error));
                    rebuild();
                });
            });
        });
    }
}
