/*

 AsteraGram: 24-hour stories for mod users, on the user's own Supabase project.
 A self-contained screen (post + list + viewer); it does not touch Telegram's
 own stories UI.

 Licensed under the GNU GPL v. 3 or later.

*/

package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import com.asteragram.messenger.AsteraStories;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class AsteraStoriesActivity extends BaseFragment {

    private static final int PICK_PHOTO = 8801;
    private static final int PICK_VIDEO = 8802;
    private static final int MAX_VIDEO_BYTES = 8 * 1024 * 1024;

    private LinearLayout content;
    private boolean busy;
    private List<AsteraStories.Story> stories = new ArrayList<>();

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(getString(R.string.AsteraStories));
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
        loadFeed();
        return fragmentView;
    }

    private void rebuild() {
        if (content == null) {
            return;
        }
        Context context = content.getContext();
        content.removeAllViews();

        TextView note = new TextView(context);
        note.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText4));
        note.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        note.setGravity(Gravity.CENTER_HORIZONTAL);
        note.setText(getString(R.string.AsteraStoriesNote));
        content.addView(note, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        ButtonWithCounterView photoBtn = new ButtonWithCounterView(context, getResourceProvider());
        photoBtn.setText(getString(busy ? R.string.AsteraBannerWait : R.string.AsteraStoriesPostPhoto), false);
        photoBtn.setOnClickListener(v -> {
            if (!busy) {
                pick("image/*", PICK_PHOTO);
            }
        });
        content.addView(photoBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 0, 0, 8));

        ButtonWithCounterView videoBtn = new ButtonWithCounterView(context, getResourceProvider());
        videoBtn.setText(getString(busy ? R.string.AsteraBannerWait : R.string.AsteraStoriesPostVideo), false);
        videoBtn.setOnClickListener(v -> {
            if (!busy) {
                pick("video/*", PICK_VIDEO);
            }
        });
        content.addView(videoBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 0, 0, 8));

        TextView header = new TextView(context);
        header.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueHeader));
        header.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        header.setTypeface(AndroidUtilities.bold());
        header.setText(getString(R.string.AsteraStoriesFeed));
        content.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 16, 4, 6));

        if (stories.isEmpty()) {
            TextView empty = new TextView(context);
            empty.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText4));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            empty.setText(getString(R.string.AsteraStoriesEmpty));
            content.addView(empty, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 4, 4, 0));
            return;
        }

        final long self = UserConfig.getInstance(currentAccount).getClientUserId();
        for (final AsteraStories.Story story : stories) {
            LinearLayout rowView = new LinearLayout(context);
            rowView.setOrientation(LinearLayout.HORIZONTAL);
            rowView.setGravity(Gravity.CENTER_VERTICAL);
            rowView.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(12), getThemedColor(Theme.key_windowBackgroundWhite), getThemedColor(Theme.key_listSelector)));
            rowView.setPadding(dp(14), dp(12), dp(14), dp(12));

            TextView label = new TextView(context);
            label.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            String name = authorName(story.authorId);
            String kind = getString("video".equals(story.type) ? R.string.AsteraStoriesVideo : R.string.AsteraStoriesPhoto);
            label.setText(name + "  ·  " + kind);
            rowView.addView(label, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

            if (story.authorId == self) {
                TextView del = new TextView(context);
                del.setText(getString(R.string.Delete));
                del.setTextColor(getThemedColor(Theme.key_text_RedRegular));
                del.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                del.setPadding(dp(8), dp(4), dp(8), dp(4));
                del.setOnClickListener(v -> {
                    AsteraStories.delete(self, story.id, err -> loadFeed());
                });
                rowView.addView(del, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            }

            rowView.setOnClickListener(v -> openViewer(story));
            content.addView(rowView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        }
    }

    private String authorName(long authorId) {
        try {
            TLRPC.User u = getMessagesController().getUser(authorId);
            if (u != null) {
                return UserObject.getUserName(u);
            }
        } catch (Exception ignore) {
        }
        return "#" + authorId;
    }

    private void loadFeed() {
        List<Long> ids = new ArrayList<>();
        long self = UserConfig.getInstance(currentAccount).getClientUserId();
        ids.add(self);
        try {
            ArrayList<TLRPC.TL_contact> contacts = getContactsController().contacts;
            if (contacts != null) {
                for (TLRPC.TL_contact c : contacts) {
                    if (c != null && c.user_id != 0) {
                        ids.add(c.user_id);
                    }
                }
            }
        } catch (Exception ignore) {
        }
        AsteraStories.feed(ids, new AsteraStories.FeedCallback() {
            @Override
            public void onResult(List<AsteraStories.Story> result) {
                stories = result;
                rebuild();
            }

            @Override
            public void onError(String reason) {
            }
        });
    }

    private void pick(String type, int requestCode) {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType(type);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, requestCode);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void toast(String text) {
        if (getParentActivity() != null && text != null) {
            Toast.makeText(getParentActivity(), text, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != PICK_PHOTO && requestCode != PICK_VIDEO) {
            return;
        }
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Uri uri = data.getData();
        final boolean isVideo = requestCode == PICK_VIDEO;
        busy = true;
        rebuild();
        Utilities.globalQueue.postRunnable(() -> {
            byte[] bytes = null;
            String error = null;
            try {
                if (isVideo) {
                    bytes = readUri(uri, MAX_VIDEO_BYTES + 1);
                    if (bytes != null && bytes.length > MAX_VIDEO_BYTES) {
                        error = getString(R.string.AsteraStoriesVideoTooBig);
                        bytes = null;
                    }
                } else {
                    Bitmap bmp = ImageLoader.loadBitmap(null, uri, 1280, 1280, true);
                    if (bmp != null) {
                        ByteArrayOutputStream bos = new ByteArrayOutputStream();
                        int q = 85;
                        do {
                            bos.reset();
                            bmp.compress(Bitmap.CompressFormat.JPEG, q, bos);
                            q -= 10;
                        } while (bos.size() > 2 * 1024 * 1024 && q >= 40);
                        bytes = bos.toByteArray();
                    }
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
            final byte[] payload = bytes;
            final String err = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (payload == null) {
                    busy = false;
                    toast(err != null ? err : getString(R.string.AsteraStoriesError));
                    rebuild();
                    return;
                }
                long self = UserConfig.getInstance(currentAccount).getClientUserId();
                AsteraStories.upload(self, isVideo ? "video" : "photo", payload, uploadErr -> {
                    busy = false;
                    toast(uploadErr == null ? getString(R.string.AsteraStoriesPosted) : getString(R.string.AsteraStoriesError));
                    loadFeed();
                });
            });
        });
    }

    private byte[] readUri(Uri uri, int max) {
        try (InputStream in = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[32768];
            int n;
            int total = 0;
            while ((n = in.read(buf)) != -1) {
                total += n;
                bos.write(buf, 0, n);
                if (total > max) {
                    break;
                }
            }
            return bos.toByteArray();
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }

    private void openViewer(AsteraStories.Story story) {
        if (getParentActivity() == null || story.url == null || story.url.isEmpty()) {
            return;
        }
        final Context context = getParentActivity();
        final FrameLayout container = new FrameLayout(context);
        container.setBackgroundColor(0xE6000000);

        final android.app.Dialog dialog = new android.app.Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen);

        if ("video".equals(story.type)) {
            VideoView video = new VideoView(context);
            video.setVideoURI(Uri.parse(story.url));
            video.setOnPreparedListener(mp -> {
                mp.setLooping(true);
                video.start();
            });
            container.addView(video, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));
        } else {
            final ImageView image = new ImageView(context);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            container.addView(image, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));
            final String url = story.url;
            Utilities.globalQueue.postRunnable(() -> {
                Bitmap bmp = null;
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    InputStream in = c.getInputStream();
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        bos.write(buf, 0, n);
                    }
                    in.close();
                    c.disconnect();
                    byte[] d = bos.toByteArray();
                    bmp = BitmapFactory.decodeByteArray(d, 0, d.length);
                } catch (Throwable t) {
                    FileLog.e(t);
                }
                final Bitmap result = bmp;
                AndroidUtilities.runOnUIThread(() -> {
                    if (result != null) {
                        image.setImageBitmap(result);
                    }
                });
            });
        }

        TextView tag = new TextView(context);
        tag.setText(getString(R.string.AsteraStoriesTag));
        tag.setTextColor(Color.WHITE);
        tag.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tag.setPadding(dp(12), dp(6), dp(12), dp(6));
        container.addView(tag, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 24, 0, 0));

        container.setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(container);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
    }
}
