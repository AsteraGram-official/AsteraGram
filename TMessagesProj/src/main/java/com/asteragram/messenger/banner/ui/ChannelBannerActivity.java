/*

 AsteraGram: channel/group cover banner screen.

 Admin check is invisible to the user: the client briefly writes a one-time code
 into the channel/group description (only an admin can), the server verifies it
 against the public t.me page, then the client restores the original description.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.banner.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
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
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

public class ChannelBannerActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    private static final int PICK_PHOTO = 7751;
    private static final int ABOUT_MAX = 255;

    private final long chatId;
    private String username;
    private TLRPC.ChatFull chatInfo;
    private boolean infoReady;
    private boolean busy;
    private String pendingRestoreAbout;
    private LinearLayout content;

    public ChannelBannerActivity(long chatId) {
        this.chatId = chatId;
    }

    /** Public chats are keyed by @username (admin verified via the public t.me page);
     *  private groups/channels have no public page, so they are keyed by their numeric id. */
    private boolean isIdBased() {
        return username == null;
    }

    private String bannerKey() {
        return username != null ? username : ("tgid:" + chatId);
    }

    @Override
    public boolean onFragmentCreate() {
        TLRPC.Chat chat = getMessagesController().getChat(chatId);
        username = chat != null ? ChatObject.getPublicUsername(chat) : null;
        chatInfo = getMessagesController().getChatFull(chatId);
        if (chatInfo != null) {
            infoReady = true;
        } else {
            getNotificationCenter().addObserver(this, NotificationCenter.chatInfoDidLoad);
            getMessagesController().loadFullChat(chatId, getClassGuid(), true);
        }
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.chatInfoDidLoad);
        // Safety net: if we edited the description and never restored it, restore now.
        if (pendingRestoreAbout != null) {
            restoreAbout(pendingRestoreAbout, 0);
            pendingRestoreAbout = null;
        }
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.chatInfoDidLoad) {
            TLRPC.ChatFull full = (TLRPC.ChatFull) args[0];
            if (full != null && full.id == chatId) {
                chatInfo = full;
                infoReady = true;
                rebuild();
            }
        }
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
        rebuild();
        return fragmentView;
    }

    private void rebuild() {
        if (content == null) {
            return;
        }
        Context context = content.getContext();
        content.removeAllViews();

        TextView title = new TextView(context);
        title.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        if (isIdBased()) {
            title.setText(getString(R.string.AsteraChannelBannerIntroPrivate));
        } else {
            title.setText(LocaleController.formatString(R.string.AsteraChannelBannerIntro, "@" + username));
        }
        content.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 4, 4, 0));

        ButtonWithCounterView pickButton = new ButtonWithCounterView(context, getResourceProvider());
        pickButton.setText(getString(busy ? R.string.AsteraBannerWait : R.string.AsteraChannelBannerPick), false);
        pickButton.setOnClickListener(v -> {
            if (busy) {
                return;
            }
            if (!infoReady) {
                toast(getString(R.string.AsteraBannerWait));
                return;
            }
            pick();
        });
        content.addView(pickButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 16, 0, 0));

        TextView remove = new TextView(context);
        remove.setText(getString(R.string.AsteraChannelBannerRemove));
        remove.setTextColor(getThemedColor(Theme.key_text_RedRegular));
        remove.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        remove.setTypeface(AndroidUtilities.bold());
        remove.setGravity(Gravity.CENTER);
        remove.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(12), getThemedColor(Theme.key_windowBackgroundWhite), Theme.multAlpha(getThemedColor(Theme.key_text_RedRegular), 0.12f)));
        remove.setOnClickListener(v -> {
            if (busy || !infoReady) {
                return;
            }
            runFlow(null, true);
        });
        content.addView(remove, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 10, 0, 0));

        addInfo(context, getString(R.string.AsteraChannelBannerInfo));
    }

    private void addInfo(Context context, String text) {
        TextView info = new TextView(context);
        info.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText4));
        info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        info.setGravity(Gravity.CENTER_HORIZONTAL);
        info.setText(text);
        content.addView(info, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 16, 8, 0));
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

    private String currentAbout() {
        return chatInfo != null && chatInfo.about != null ? chatInfo.about : "";
    }

    private String aboutWithCode(String original, String code) {
        if (original == null) {
            original = "";
        }
        if (original.length() + code.length() + 1 <= ABOUT_MAX) {
            return original.isEmpty() ? code : original + "\n" + code;
        }
        return code;
    }

    private void editAbout(String about, Utilities.Callback<Boolean> onResponse) {
        try {
            TLRPC.TL_messages_editChatAbout req = new TLRPC.TL_messages_editChatAbout();
            req.peer = getMessagesController().getInputPeer(-chatId);
            req.about = about != null ? about : "";
            getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                // the server refuses to write the text that is there already
                final boolean ok = error == null || error.text != null && error.text.contains("NOT_MODIFIED");
                if (ok && chatInfo != null) {
                    chatInfo.about = req.about;
                }
                if (onResponse != null) {
                    onResponse.run(ok);
                }
            }));
        } catch (Throwable t) {
            FileLog.e(t);
            AndroidUtilities.runOnUIThread(() -> {
                if (onResponse != null) {
                    onResponse.run(false);
                }
            });
        }
    }

    /** The code must not stay in the description of the channel, so a refusal is not the end. */
    private void restoreAbout(String original, int attempt) {
        editAbout(original, ok -> {
            if (!ok && attempt < 4) {
                AndroidUtilities.runOnUIThread(() -> restoreAbout(original, attempt + 1), 3000L << attempt);
            }
        });
    }

    /** The whole invisible admin-verified flow: write code -> upload/remove -> restore description. */
    private void runFlow(final Bitmap bitmap, final boolean remove) {
        busy = true;
        rebuild();

        // Private group/channel: no public t.me page to verify against, so upload directly
        // keyed by the chat id (no description editing, no code).
        if (isIdBased()) {
            final AsteraChannelBanner.Callback done = error -> {
                busy = false;
                toast(error == null
                        ? getString(remove ? R.string.AsteraBannerRemoved : R.string.AsteraBannerDone)
                        : mapError(error));
                rebuild();
            };
            if (remove) {
                AsteraChannelBanner.removeBanner(bannerKey(), done);
            } else {
                AsteraChannelBanner.setBanner(bannerKey(), bitmap, done);
            }
            return;
        }

        final String original = currentAbout();
        AsteraChannelBanner.requestCode(username, (code, codeErr) -> {
            if (code == null) {
                busy = false;
                toast(getString(R.string.AsteraChannelBannerRetry));
                rebuild();
                return;
            }
            pendingRestoreAbout = original;
            editAbout(aboutWithCode(original, code), edited -> {
                if (!edited) {
                    // no right to change the description, or no network: the server would find no code there
                    restoreAbout(original, 0);
                    pendingRestoreAbout = null;
                    busy = false;
                    toast(getString(R.string.AsteraChannelBannerRetry));
                    rebuild();
                    return;
                }
                // give t.me a moment to reflect the edited description
                AndroidUtilities.runOnUIThread(() -> {
                    AsteraChannelBanner.Callback done = error -> {
                        restoreAbout(original, 0);
                        pendingRestoreAbout = null;
                        busy = false;
                        toast(error == null
                                ? getString(remove ? R.string.AsteraBannerRemoved : R.string.AsteraBannerDone)
                                : mapError(error));
                        rebuild();
                    };
                    if (remove) {
                        AsteraChannelBanner.removeBanner(username, done);
                    } else {
                        AsteraChannelBanner.setBanner(username, bitmap, done);
                    }
                }, 3500);
            });
        });
    }

    private String mapError(String error) {
        if (error == null) {
            return null;
        }
        switch (error) {
            case "code_not_found":
            case "no_code":
                return getString(R.string.AsteraChannelBannerRetry);
            case "too_big":
                return getString(R.string.AsteraBannerErrorPhoto);
            default:
                return getString(R.string.AsteraChannelBannerRetry);
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != PICK_PHOTO) {
            return;
        }
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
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
                runFlow(picked, false);
            });
        });
    }
}
