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
import android.view.MotionEvent;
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
    private long autoOpenUserId;

    public AsteraStoriesActivity() {
    }

    // Opens straight into the given user's stories once the feed loads (used by the
    // AsteraGram story ring on a profile avatar).
    public AsteraStoriesActivity(long autoOpenUserId) {
        this.autoOpenUserId = autoOpenUserId;
    }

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
        AsteraStories.feed(self, ids, new AsteraStories.FeedCallback() {
            @Override
            public void onResult(List<AsteraStories.Story> result) {
                stories = result;
                rebuild();
                if (autoOpenUserId != 0) {
                    final long target = autoOpenUserId;
                    autoOpenUserId = 0;
                    for (AsteraStories.Story s : stories) {
                        if (s != null && s.authorId == target && s.url != null && !s.url.isEmpty()) {
                            openViewer(s);
                            break;
                        }
                    }
                }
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

    // Tapping a story opens that author's stories as a Telegram-style sequence.
    private void openViewer(AsteraStories.Story tapped) {
        if (getParentActivity() == null || tapped == null) {
            return;
        }
        List<AsteraStories.Story> seq = new ArrayList<>();
        int start = 0;
        for (AsteraStories.Story s : stories) {
            if (s != null && s.authorId == tapped.authorId && s.url != null && !s.url.isEmpty()) {
                if (s == tapped) {
                    start = seq.size();
                }
                seq.add(s);
            }
        }
        if (seq.isEmpty()) {
            return;
        }
        new StoryPlayer(getParentActivity(), seq, start).show();
    }

    // A self-contained, Telegram-style story player. Lives only inside this mod screen
    // and touches no Telegram UI. Progress bars on top, tap right/left to move,
    // press and hold to pause, swipe down to close.
    private final class StoryPlayer extends FrameLayout {

        private static final long PHOTO_MS = 5000;

        private final android.app.Dialog dialog;
        private final List<AsteraStories.Story> items;
        private int index;

        private final SegmentBar bars;
        private final FrameLayout stage;
        private final TextView title;
        private final TextView viewsLabel;
        private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());

        private ImageView image;
        private VideoView video;
        private boolean paused;
        private long photoElapsed;
        private long lastTickAt;
        private Runnable ticker;
        private int loadToken;

        private float downX, downY;
        private long downAt;
        private boolean verticalDrag;

        StoryPlayer(Context context, List<AsteraStories.Story> items, int startIndex) {
            super(context);
            this.items = items;
            this.index = Math.max(0, Math.min(startIndex, items.size() - 1));
            setBackgroundColor(0xF2000000);

            stage = new FrameLayout(context);
            addView(stage, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

            bars = new SegmentBar(context);
            addView(bars, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 3, Gravity.TOP, 10, 14, 10, 0));

            title = new TextView(context);
            title.setTextColor(Color.WHITE);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            title.setTypeface(AndroidUtilities.bold());
            title.setShadowLayer(dp(3), 0, dp(1), 0x80000000);
            addView(title, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT, 12, 26, 60, 0));

            TextView close = new TextView(context);
            close.setText("\u2715");
            close.setTextColor(Color.WHITE);
            close.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            close.setPadding(dp(14), dp(10), dp(14), dp(10));
            close.setOnClickListener(v -> dismiss());
            addView(close, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT, 0, 16, 4, 0));

            viewsLabel = new TextView(context);
            viewsLabel.setTextColor(Color.WHITE);
            viewsLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            viewsLabel.setShadowLayer(dp(3), 0, dp(1), 0x80000000);
            viewsLabel.setVisibility(View.GONE);
            addView(viewsLabel, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM | Gravity.LEFT, 14, 0, 0, 22));

            final long self = UserConfig.getInstance(currentAccount).getClientUserId();
            if (!items.isEmpty() && items.get(0).authorId == self) {
                TextView del = new TextView(context);
                del.setText(getString(R.string.Delete));
                del.setTextColor(Color.WHITE);
                del.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                del.setPadding(dp(14), dp(8), dp(14), dp(8));
                del.setOnClickListener(v -> {
                    if (index >= 0 && index < items.size()) {
                        AsteraStories.delete(self, items.get(index).id, err -> {});
                    }
                    dismiss();
                    loadFeed();
                });
                addView(del, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM | Gravity.RIGHT, 0, 0, 8, 20));
            }

            dialog = new android.app.Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            dialog.setContentView(this);
            dialog.setOnDismissListener(d -> stop());
        }

        void show() {
            dialog.show();
            showCurrent();
        }

        private void dismiss() {
            try {
                dialog.dismiss();
            } catch (Throwable ignore) {
            }
        }

        private void stop() {
            if (ticker != null) {
                handler.removeCallbacks(ticker);
            }
            if (video != null) {
                try {
                    video.stopPlayback();
                } catch (Throwable ignore) {
                }
            }
        }

        private void showCurrent() {
            if (index < 0 || index >= items.size()) {
                dismiss();
                return;
            }
            final AsteraStories.Story story = items.get(index);
            final int token = ++loadToken;
            photoElapsed = 0;
            paused = false;
            bars.setCount(items.size());
            bars.setActive(index, 0f);
            title.setText(authorName(story.authorId) + "  ·  AsteraGram");

            final long self = UserConfig.getInstance(currentAccount).getClientUserId();
            if (story.authorId == self) {
                viewsLabel.setText("\uD83D\uDC41 " + story.views);
                viewsLabel.setVisibility(View.VISIBLE);
            } else {
                viewsLabel.setVisibility(View.GONE);
                AsteraStories.view(story.id, self);
            }

            stage.removeAllViews();
            image = null;
            if (video != null) {
                try {
                    video.stopPlayback();
                } catch (Throwable ignore) {
                }
                video = null;
            }

            if ("video".equals(story.type)) {
                video = new VideoView(getContext());
                video.setVideoURI(Uri.parse(story.url));
                video.setOnPreparedListener(mp -> {
                    mp.setLooping(false);
                    if (!paused) {
                        video.start();
                    }
                });
                video.setOnCompletionListener(mp -> next());
                video.setOnErrorListener((mp, what, extra) -> {
                    next();
                    return true;
                });
                stage.addView(video, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));
            } else {
                image = new ImageView(getContext());
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                stage.addView(image, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));
                final String url = story.url;
                final ImageView target = image;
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
                        if (token == loadToken && result != null) {
                            target.setImageBitmap(result);
                        }
                    });
                });
            }
            startTicker();
        }

        private void startTicker() {
            if (ticker != null) {
                handler.removeCallbacks(ticker);
            }
            lastTickAt = System.currentTimeMillis();
            ticker = () -> {
                long now = System.currentTimeMillis();
                long dt = now - lastTickAt;
                lastTickAt = now;
                if (!paused) {
                    if (video != null) {
                        try {
                            int dur = video.getDuration();
                            int pos = video.getCurrentPosition();
                            if (dur > 0) {
                                bars.setActive(index, Math.min(1f, pos / (float) dur));
                            }
                        } catch (Throwable ignore) {
                        }
                    } else {
                        photoElapsed += dt;
                        float p = Math.min(1f, photoElapsed / (float) PHOTO_MS);
                        bars.setActive(index, p);
                        if (p >= 1f) {
                            next();
                            return;
                        }
                    }
                }
                handler.postDelayed(ticker, 60);
            };
            handler.postDelayed(ticker, 60);
        }

        private void next() {
            if (index + 1 >= items.size()) {
                dismiss();
            } else {
                index++;
                showCurrent();
            }
        }

        private void prev() {
            if (index <= 0) {
                photoElapsed = 0;
                if (video != null) {
                    try {
                        video.seekTo(0);
                    } catch (Throwable ignore) {
                    }
                }
                bars.setActive(index, 0f);
            } else {
                index--;
                showCurrent();
            }
        }

        private void setPaused(boolean p) {
            paused = p;
            if (video != null) {
                try {
                    if (p) {
                        video.pause();
                    } else {
                        video.start();
                    }
                } catch (Throwable ignore) {
                }
            }
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            return true;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    downAt = System.currentTimeMillis();
                    verticalDrag = false;
                    setPaused(true);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dy = ev.getY() - downY;
                    float dx = ev.getX() - downX;
                    if (!verticalDrag && dy > dp(12) && dy > Math.abs(dx)) {
                        verticalDrag = true;
                    }
                    if (verticalDrag) {
                        setTranslationY(Math.max(0, dy));
                        setAlpha(Math.max(0.3f, 1f - dy / dp(400)));
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    long held = System.currentTimeMillis() - downAt;
                    float dy = ev.getY() - downY;
                    if (verticalDrag) {
                        if (dy > dp(120)) {
                            dismiss();
                        } else {
                            animate().translationY(0).alpha(1f).setDuration(150).start();
                            setPaused(false);
                        }
                        return true;
                    }
                    if (held < 250 && Math.abs(dy) < dp(12)) {
                        if (ev.getX() < getWidth() * 0.33f) {
                            prev();
                        } else {
                            next();
                        }
                    }
                    setPaused(false);
                    return true;
                }
            }
            return true;
        }
    }

    // Instagram/Telegram-style top progress segments.
    private final class SegmentBar extends View {
        private int count = 1;
        private int active = 0;
        private float progress = 0f;
        private final android.graphics.Paint bg = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint fg = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF r = new android.graphics.RectF();

        SegmentBar(Context context) {
            super(context);
            bg.setColor(0x55FFFFFF);
            fg.setColor(0xFFFFFFFF);
        }

        void setCount(int c) {
            count = Math.max(1, c);
            invalidate();
        }

        void setActive(int a, float p) {
            active = a;
            progress = Math.max(0f, Math.min(1f, p));
            invalidate();
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            final float gap = dp(3);
            final float h = getHeight();
            final float total = getWidth() - gap * (count - 1);
            final float seg = total / count;
            float x = 0;
            for (int i = 0; i < count; i++) {
                r.set(x, 0, x + seg, h);
                canvas.drawRoundRect(r, h / 2f, h / 2f, bg);
                float fill = i < active ? 1f : (i == active ? progress : 0f);
                if (fill > 0) {
                    r.set(x, 0, x + seg * fill, h);
                    canvas.drawRoundRect(r, h / 2f, h / 2f, fg);
                }
                x += seg + gap;
            }
        }
    }
}
