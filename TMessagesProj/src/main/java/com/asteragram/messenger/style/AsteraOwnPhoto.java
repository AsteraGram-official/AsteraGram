package com.asteragram.messenger.style;

import android.graphics.Canvas;
import android.view.View;

import com.asteragram.messenger.ExteraConfig;
import com.asteragram.messenger.preferences.home.StyleScenes;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageReceiver;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AvatarDrawable;

/** AsteraGram: the photo of the user for a view that draws everything itself. */
public final class AsteraOwnPhoto implements StyleScenes.Photo {

    private final TLRPC.User user;
    private ImageReceiver receiver;
    private boolean attached;

    public AsteraOwnPhoto(TLRPC.User user) {
        this.user = user;
    }

    /** The view which is drawn again when the photo is loaded. */
    public void setView(View view) {
        receiver = new ImageReceiver(view);
        if (user != null) {
            receiver.setForUserOrChat(user, new AvatarDrawable(user));
        }
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                attach(true);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                attach(false);
            }
        });
        attach(view.isAttachedToWindow());
    }

    private void attach(boolean value) {
        if (attached == value) {
            return;
        }
        attached = value;
        if (value) {
            receiver.onAttachedToWindow();
        } else {
            receiver.onDetachedFromWindow();
        }
    }

    @Override
    public float draw(Canvas canvas, float x, float y, float size) {
        final int radius = ExteraConfig.getAvatarCorners(size / AndroidUtilities.density);
        if (receiver != null) {
            receiver.setRoundRadius(radius);
            receiver.setImageCoords(x, y, size, size);
            receiver.draw(canvas);
        }
        return Math.min(radius, size / 2f);
    }
}
