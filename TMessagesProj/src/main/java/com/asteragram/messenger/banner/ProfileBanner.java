/*

 AsteraGram: profile banner, ported from Telegyou.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.banner;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;

/** Own profile banner (local copy on the phone, one for every account) and banner drawing. */
public class ProfileBanner {

    /** What is known of the banner of an account. */
    private static final class Own {
        final long userId;
        volatile Bitmap picture;
        volatile boolean loaded;
        volatile boolean loading;
        volatile boolean video;
        volatile boolean decodingVideo;
        volatile long failedVideo; // the clip that can't be shown: not to try at every frame

        Own(long userId) {
            this.userId = userId;
        }

        File file() {
            return new File(ApplicationLoader.applicationContext.getFilesDir(), "asteragram_banner_" + userId + ".jpg");
        }

        File videoFile() {
            return new File(ApplicationLoader.applicationContext.getFilesDir(), "asteragram_banner_" + userId + ".mp4");
        }

        /** Real Telegram user ids are positive: the clips of others are kept by them. */
        long videoKey() {
            return -userId;
        }

        synchronized void load() {
            if (loaded) {
                return;
            }
            takeOldFiles();
            try {
                if (file().exists()) {
                    picture = BitmapFactory.decodeFile(file().getAbsolutePath());
                }
                video = videoFile().length() > 0;
            } catch (Throwable t) {
                FileLog.e(t);
            }
            loaded = true;
        }
    }

    private static final HashMap<Long, Own> OWN = new HashMap<>();
    private static boolean oldFilesTaken;

    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint SHADE = new Paint();
    private static final Rect SRC = new Rect();
    private static final RectF DST = new RectF();

    private static Own own(long userId) {
        synchronized (OWN) {
            Own own = OWN.get(userId);
            if (own == null) {
                OWN.put(userId, own = new Own(userId));
            }
            return own;
        }
    }

    private static Own loaded(long userId) {
        final Own own = own(userId);
        own.load();
        return own;
    }

    /** There used to be one banner for all the accounts of the phone. It goes to who has published it, or to the current one. */
    private static void takeOldFiles() {
        synchronized (OWN) {
            if (oldFilesTaken) {
                return;
            }
            oldFilesTaken = true;
            try {
                final File dir = ApplicationLoader.applicationContext.getFilesDir();
                final File picture = new File(dir, "asteragram_banner.jpg"), video = new File(dir, "asteragram_banner.mp4");
                if (!picture.exists() && !video.exists()) {
                    return;
                }
                final ArrayList<Long> owners = new ArrayList<>();
                for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                    if (UserConfig.getInstance(account).isClientActivated() && BannerNet.published(account)) {
                        owners.add(UserConfig.getInstance(account).getClientUserId());
                    }
                }
                if (owners.isEmpty() && UserConfig.getInstance(UserConfig.selectedAccount).isClientActivated()) {
                    owners.add(UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId());
                }
                for (long id : owners) {
                    final Own own = new Own(id);
                    if (picture.exists() && !own.file().exists()) {
                        copy(picture, own.file());
                    }
                    if (video.exists() && !own.videoFile().exists()) {
                        copy(video, own.videoFile());
                    }
                }
                if (!owners.isEmpty()) {
                    picture.delete();
                    video.delete();
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
    }

    /** Video banner file for the upload, or null when no video is chosen. */
    public static File getVideoFile(long userId) {
        final Own own = loaded(userId);
        return own.video ? own.videoFile() : null;
    }

    public static boolean hasVideo(long userId) {
        return loaded(userId).video;
    }

    /** Copies the chosen clip and updates the still cover with its first frame. Not for the UI thread. */
    public static boolean saveVideo(long userId, File src) {
        if (src == null || !src.exists()) {
            return false;
        }
        final Own own = loaded(userId);
        try {
            File dst = own.videoFile();
            File tmp = new File(dst.getAbsolutePath() + ".tmp");
            copy(src, tmp);
            if (!tmp.renameTo(dst)) {
                tmp.delete();
                return false;
            }
            own.video = true;
            own.failedVideo = 0;
            AndroidUtilities.runOnUIThread(() -> BannerVideo.invalidate(own.videoKey()));
            Bitmap poster = BannerVideo.posterFrame(dst);
            if (poster != null) {
                save(own, poster);
            }
            return true;
        } catch (Throwable t) {
            FileLog.e(t);
            return false;
        }
    }

    private static void removeVideo(Own own) {
        own.video = false;
        AndroidUtilities.runOnUIThread(() -> BannerVideo.invalidate(own.videoKey()));
        try {
            own.videoFile().delete();
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static void copy(File src, File dst) throws Exception {
        try (FileInputStream in = new FileInputStream(src); FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        }
    }

    public static Bitmap get(long userId) {
        return loaded(userId).picture;
    }

    /** Saves a photo banner. A new photo replaces an older video banner. Not for the UI thread. */
    public static boolean savePhoto(long userId, Bitmap b) {
        if (b == null) {
            return false;
        }
        final Own own = loaded(userId);
        if (!save(own, b)) {
            return false;
        }
        removeVideo(own);
        return true;
    }

    private static boolean save(Own own, Bitmap b) {
        try {
            File tmp = new File(own.file().getAbsolutePath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                b.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
            if (!tmp.renameTo(own.file())) {
                return false;
            }
            own.picture = b;
            return true;
        } catch (Throwable t) {
            FileLog.e(t);
            return false;
        }
    }

    public static void remove(long userId) {
        final Own own = loaded(userId);
        own.picture = null;
        try {
            own.file().delete();
        } catch (Throwable t) {
            FileLog.e(t);
        }
        removeVideo(own);
    }

    /** Draws the own banner in the profile header; fade 0..1 is how much it is hidden under media. */
    public static void draw(View view, Canvas canvas, long userId, int width, int height, float fade) {
        final Own own = own(userId);
        if (!own.loaded) {
            if (!own.loading) {
                own.loading = true;
                Utilities.globalQueue.postRunnable(() -> {
                    own.load();
                    if (view != null) {
                        AndroidUtilities.runOnUIThread(view::invalidate);
                    }
                });
            }
            return;
        }
        if (own.video) {
            BannerVideo.Anim anim = BannerVideo.get(own.videoKey());
            if (anim == null) {
                requestDecode(view, own);
            } else {
                Bitmap frame = anim.frameFor(System.currentTimeMillis());
                if (frame != null) {
                    drawBitmap(canvas, frame, width, height, fade);
                    if (view != null && fade < 1f) {
                        view.postInvalidateDelayed(anim.getFrameDelayMs());
                    }
                    return;
                }
            }
        }
        drawBitmap(canvas, own.picture, width, height, fade);
    }

    private static void requestDecode(final View view, final Own own) {
        if (own.decodingVideo) {
            return;
        }
        final File f = own.videoFile();
        final long version = f.lastModified();
        if (version == 0 || version == own.failedVideo) {
            return;
        }
        own.decodingVideo = true;
        BannerVideo.QUEUE.execute(() -> {
            BannerVideo.Anim a = BannerVideo.decode(f);
            AndroidUtilities.runOnUIThread(() -> {
                own.decodingVideo = false;
                if (f.lastModified() == version) { // or else another clip was chosen meanwhile
                    if (a == null) {
                        own.failedVideo = version;
                    } else {
                        BannerVideo.put(own.videoKey(), a);
                    }
                }
                if (view != null) {
                    view.invalidate();
                }
            });
        });
    }

    public static void drawBitmap(Canvas canvas, Bitmap b, int width, int height, float fade) {
        if (b == null || b.isRecycled() || width <= 0 || height <= 0) {
            return;
        }
        int alpha = (int) (255 * Math.max(0f, Math.min(1f, 1f - fade)));
        if (alpha <= 0) {
            return;
        }
        float scale = Math.max(width / (float) b.getWidth(), height / (float) b.getHeight());
        int sw = Math.max(1, Math.min(b.getWidth(), Math.round(width / scale)));
        int sh = Math.max(1, Math.min(b.getHeight(), Math.round(height / scale)));
        int sx = (b.getWidth() - sw) / 2;
        int sy = (b.getHeight() - sh) / 2;
        SRC.set(sx, sy, sx + sw, sy + sh);
        DST.set(0, 0, width, height);
        PAINT.setAlpha(alpha);
        canvas.drawBitmap(b, SRC, DST, PAINT);
        // darken a little so the name and status stay readable on any picture
        SHADE.setColor((int) (alpha * 0.34f) << 24);
        canvas.drawRect(DST, SHADE);
    }
}
