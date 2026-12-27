/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.camera;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.Utilities;
import org.telegram.utils.recorder.round.RoundVideoSession;

import java.io.File;
import java.io.FileOutputStream;

public final class RoundVideoUiHelper {

    private static Bitmap frontCameraThumb;
    private static Bitmap backCameraThumb;

    private RoundVideoUiHelper() {
    }

    @Nullable
    public static Bitmap getCameraThumb(@NonNull RoundVideoSession.CameraFacing facing) {
        boolean front = facing == RoundVideoSession.CameraFacing.FRONT;
        Bitmap thumb = front ? frontCameraThumb : backCameraThumb;
        if (thumb != null) return thumb;
        try {
            thumb = BitmapFactory.decodeFile(getCameraThumbFile(facing).getAbsolutePath());
        } catch (Throwable ignore) {
        }
        if (front) {
            frontCameraThumb = thumb;
        } else {
            backCameraThumb = thumb;
        }
        return thumb;
    }

    public static void storeCameraThumb(@NonNull RoundVideoSession.CameraFacing facing, @NonNull Bitmap thumb) {
        if (facing == RoundVideoSession.CameraFacing.FRONT) {
            frontCameraThumb = thumb;
        } else {
            backCameraThumb = thumb;
        }
        File file = getCameraThumbFile(facing);
        Utilities.globalQueue.postRunnable(() -> {
            try (FileOutputStream stream = new FileOutputStream(file)) {
                thumb.compress(Bitmap.CompressFormat.JPEG, 87, stream);
            } catch (Throwable ignore) {
            }
        });
    }

    private static File getCameraThumbFile(@NonNull RoundVideoSession.CameraFacing facing) {
        return new File(ApplicationLoader.getFilesDirFixed(), facing == RoundVideoSession.CameraFacing.FRONT ? "icthumb_front.jpg" : "icthumb_back.jpg");
    }
}
