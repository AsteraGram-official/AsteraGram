/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.messenger;

import android.text.TextUtils;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

public class GcmPushListenerService extends FirebaseMessagingService {

    @Override
    public void onMessageReceived(RemoteMessage message) {
        String payload = message.getData().get("p");
        PushDiagnostic.note("fcm", "payload=" + !TextUtils.isEmpty(payload) + ", original_priority=" + message.getOriginalPriority() + ", priority=" + message.getPriority() + ", sent_at=" + message.getSentTime());
        if (TextUtils.isEmpty(payload)) {
            return;
        }
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("FCM push received: priority=" + message.getPriority() + ", originalPriority=" + message.getOriginalPriority());
        }
        PushListenerController.processRemoteMessage(PushListenerController.PUSH_TYPE_FIREBASE, payload, message.getSentTime());
    }

    @Override
    public void onNewToken(@NonNull String token) {
        AndroidUtilities.runOnUIThread(() -> {
            ApplicationLoader.postInitApplication();
            PushDiagnostic.note("token", "refreshed");
            PushListenerController.sendRegistrationToServer(PushListenerController.PUSH_TYPE_FIREBASE, token);
        });
    }
}
