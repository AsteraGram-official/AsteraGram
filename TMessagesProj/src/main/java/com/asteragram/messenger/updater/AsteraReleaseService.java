package com.asteragram.messenger.updater;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.LaunchActivity;

public final class AsteraReleaseService extends Service {
    private static final String CHANNEL = "asteragram_release_download";
    private static final int NOTIFICATION_ID = 0x41535452;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String lastText;
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            if (!AsteraReleaseDownload.hasWorker()) {
                stopForeground(true);
                stopSelf();
                return;
            }
            AsteraReleaseDownload.Snapshot state = AsteraReleaseDownload.currentSnapshot();
            String text = AsteraReleaseUi.buttonText(state);
            if (!text.equals(lastText)) {
                lastText = text;
                getSystemService(NotificationManager.class).notify(NOTIFICATION_ID, notification(state));
            }
            handler.postDelayed(this, 1000);
        }
    };

    static void ensureStarted(Context context) {
        try {
            Intent intent = new Intent(context, AsteraReleaseService.class);
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
            else context.startService(intent);
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, LocaleController.getString(R.string.UpdateAvailable), NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
        try {
            startForeground(NOTIFICATION_ID, notification(AsteraReleaseDownload.currentSnapshot()));
        } catch (RuntimeException e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        AsteraReleaseDownload.resumePending(this);
        handler.removeCallbacks(refresh);
        handler.post(refresh);
        return START_STICKY;
    }

    private Notification notification(AsteraReleaseDownload.Snapshot state) {
        Intent intent = new Intent(this, LaunchActivity.class).setAction(Intent.ACTION_MAIN)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open = PendingIntent.getActivity(this, NOTIFICATION_ID, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return builder.setSmallIcon(R.drawable.msg_download)
                .setContentTitle(LocaleController.getString(R.string.UpdateAvailable))
                .setContentText(AsteraReleaseUi.buttonText(state))
                .setContentIntent(open)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setProgress(100, Math.round(state.progress * 100), state.status == AsteraReleaseDownload.Status.VERIFYING)
                .build();
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        AsteraReleaseDownload.pauseWorker();
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
