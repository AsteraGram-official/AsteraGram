package com.asteragram.messenger.nowplaying;

import android.content.ComponentName;
import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.text.TextUtils;

import com.asteragram.messenger.ExteraConfig;

import java.util.ArrayList;
import java.util.List;

/**
 * AsteraGram: a notification-listener that reads whatever media is currently playing on the phone
 * (Spotify, YouTube Music, any player) through {@link MediaSessionManager} and publishes the track
 * via {@link AsteraNowPlaying}. Only active while the user turned the feature on; without it the
 * service does nothing. Everything is wrapped in try/catch so it can never crash the app.
 */
public class AsteraNowPlayingService extends NotificationListenerService {

    private MediaSessionManager sessionManager;
    private ComponentName component;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<MediaController> watched = new ArrayList<>();

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsChanged = controllers -> {
        rebindControllers(controllers);
        scheduleRead();
    };

    private final MediaController.Callback controllerCallback = new MediaController.Callback() {
        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            scheduleRead();
        }

        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            scheduleRead();
        }

        @Override
        public void onSessionDestroyed() {
            scheduleRead();
        }
    };

    private final Runnable readTask = this::readAndPublish;

    @Override
    public void onListenerConnected() {
        try {
            component = new ComponentName(this, AsteraNowPlayingService.class);
            sessionManager = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (sessionManager != null) {
                sessionManager.addOnActiveSessionsChangedListener(sessionsChanged, component);
                rebindControllers(sessionManager.getActiveSessions(component));
                scheduleRead();
            }
        } catch (Throwable ignore) {
        }
    }

    @Override
    public void onListenerDisconnected() {
        try {
            if (sessionManager != null) {
                sessionManager.removeOnActiveSessionsChangedListener(sessionsChanged);
            }
            unbindControllers();
            handler.removeCallbacks(readTask);
        } catch (Throwable ignore) {
        }
    }

    private void rebindControllers(List<MediaController> controllers) {
        try {
            unbindControllers();
            if (controllers == null) {
                return;
            }
            for (MediaController c : controllers) {
                if (c == null) continue;
                try {
                    c.registerCallback(controllerCallback, handler);
                    watched.add(c);
                } catch (Throwable ignore) {
                }
            }
        } catch (Throwable ignore) {
        }
    }

    private void unbindControllers() {
        for (MediaController c : watched) {
            try {
                c.unregisterCallback(controllerCallback);
            } catch (Throwable ignore) {
            }
        }
        watched.clear();
    }

    private void scheduleRead() {
        handler.removeCallbacks(readTask);
        handler.postDelayed(readTask, 600);
    }

    private void readAndPublish() {
        try {
            if (!ExteraConfig.getNowPlayingEnabled()) {
                return;
            }
            if (sessionManager == null) {
                return;
            }
            List<MediaController> controllers;
            try {
                controllers = sessionManager.getActiveSessions(component);
            } catch (Throwable t) {
                return;
            }
            MediaController best = null;
            for (MediaController c : controllers) {
                if (c == null) continue;
                PlaybackState st = c.getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING) {
                    best = c;
                    break;
                }
            }
            if (best == null) {
                // nothing actively playing -> clear
                AsteraNowPlaying.clear();
                return;
            }
            MediaMetadata md = best.getMetadata();
            if (md == null) {
                return;
            }
            String title = md.getString(MediaMetadata.METADATA_KEY_TITLE);
            if (TextUtils.isEmpty(title)) {
                title = md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            }
            String artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (TextUtils.isEmpty(artist)) {
                artist = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
            }
            if (TextUtils.isEmpty(title)) {
                return;
            }
            String app = best.getPackageName();
            AsteraNowPlaying.publish(title, artist, app, true);
            handler.removeCallbacks(readTask);
            handler.postDelayed(readTask, AsteraNowPlaying.REPEAT + 1000);
        } catch (Throwable ignore) {
        }
    }

    /** Asks the system to rebind the listener so onListenerConnected runs after the toggle changes. */
    public static void refresh(Context context) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                ComponentName cn = new ComponentName(context, AsteraNowPlayingService.class);
                requestRebind(cn);
            }
        } catch (Throwable ignore) {
        }
    }
}
