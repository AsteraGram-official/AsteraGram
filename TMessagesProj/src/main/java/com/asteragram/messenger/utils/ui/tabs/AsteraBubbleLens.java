/*

 AsteraGram: the bubble of the selected tab in the hand. It is lifted off its panel: grows over the panel's edges and becomes
 a clear drop of glass, which magnifies the icons under it and bends them at its rim, as in iOS. Let go, it springs back.

*/

package com.asteragram.messenger.utils.ui.tabs;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RecordingCanvas;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.os.Build;
import android.os.SystemClock;

import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

public final class AsteraBubbleLens {

    public interface Content {
        void draw(Canvas canvas);
    }

    /** How much bigger the icons are under the lifted bubble. */
    private static final float ZOOM = 0.15f;

    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean lifted;
    private float lift, liftVelocity;
    private float stretch;
    private float lastX = Float.NaN;
    private long lastFrame;
    private Refraction refraction;
    private boolean refractionFailed;

    /** Takes the bubble off the panel or lets it go. */
    public void setLifted(boolean value) {
        if (lifted != value) {
            lifted = value;
            lastFrame = 0;
        }
    }

    public void reset() {
        lifted = false;
        lift = liftVelocity = stretch = 0;
        lastX = Float.NaN;
        lastFrame = 0;
    }

    /** The bubble isn't at rest: its owner draws it with {@link #draw}. */
    public boolean isActive() {
        return lifted || lift != 0;
    }

    /** 0: lies in the panel, 1: in the hand. A little past both while it springs. */
    public float getLift() {
        return lift;
    }

    /**
     * One frame of the springs, for a bubble whose center is at x.
     *
     * @return whether another frame is needed
     */
    public boolean step(float x) {
        final long now = SystemClock.uptimeMillis();
        final float dt = lastFrame == 0 ? .016f : Math.max(.001f, Math.min(.032f, (now - lastFrame) / 1000f));
        lastFrame = now;
        final float target = lifted ? 1f : 0f;
        for (int i = 0; i < 4; i++) {
            final float h = dt / 4f;
            liftVelocity += ((target - lift) * 340f - liftVelocity * (lifted ? 21f : 23f)) * h;
            lift += liftVelocity * h;
        }
        // pixels in a second: the faster, the longer
        final float speed = Float.isNaN(lastX) ? 0 : Math.abs(x - lastX) / dt;
        lastX = x;
        final float pull = .30f * (1f - (float) Math.exp(-speed / dp(900)));
        stretch += (pull - stretch) * Math.min(1f, dt * (pull > stretch ? 22f : 11f));
        if (!lifted && Math.abs(lift) < .004f && Math.abs(liftVelocity) < .06f && stretch < .01f) {
            reset();
            return false;
        }
        return !lifted || Math.abs(lift - 1f) > .002f || Math.abs(liftVelocity) > .02f || stretch > .004f;
    }

    /**
     * From the place of the resting bubble to the one of the lifted: it reaches over the edges of the panel.
     *
     * @param panelTop    the panel under the bubble
     * @param over        how far it goes over the panel
     */
    public void shape(RectF bubble, float panelTop, float panelBottom, float over) {
        final float width = bubble.width() * (1f + .10f * lift + stretch) + dp(6) * lift;
        final float top = AndroidUtilities.lerp(bubble.top, panelTop - over, lift);
        final float bottom = AndroidUtilities.lerp(bubble.bottom, panelBottom + over, lift);
        final float squeeze = (bottom - top) * stretch * .26f / 2f;
        final float cx = bubble.centerX();
        bubble.set(cx - width / 2f, top + squeeze, cx + width / 2f, bottom - squeeze);
    }

    /**
     * Draws the content, and the bubble over it with the same content in it, closer.
     *
     * @param content is drawn twice, without the bubble
     */
    public void draw(Canvas canvas, RectF bubble, Content content, Theme.ResourcesProvider resourcesProvider) {
        rect.set(bubble);
        if (rect.width() < 1 || rect.height() < 1) {
            content.draw(canvas);
            return;
        }
        final float amount = Math.max(0f, Math.min(1.15f, lift));
        final float r = Math.min(rect.width(), rect.height()) / 2f;
        path.rewind();
        path.addRoundRect(rect, r, r, Path.Direction.CW);

        canvas.save();
        clipOut(canvas);
        content.draw(canvas);
        if (amount > .02f) {
            shadow.setColor(0xFF000000);
            shadow.setShadowLayer(dpf2(9) * amount, 0, dpf2(3) * amount, Theme.multAlpha(0x3D000000, Math.min(1f, amount)));
            canvas.drawPath(path, shadow);
        }
        canvas.restore();

        final float zoom = 1f + ZOOM * amount;
        if (!refract(canvas, content, r, zoom, amount)) {
            canvas.save();
            canvas.clipPath(path);
            canvas.scale(zoom, zoom, rect.centerX(), rect.centerY());
            content.draw(canvas);
            canvas.restore();
        }
        AsteraLiquidBubble.draw(canvas, rect, 1f, amount, resourcesProvider);
    }

    private void clipOut(Canvas canvas) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            canvas.clipOutPath(path);
        } else {
            canvas.clipPath(path, android.graphics.Region.Op.DIFFERENCE);
        }
    }

    private boolean refract(Canvas canvas, Content content, float r, float zoom, float amount) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || refractionFailed || amount <= .01f
                || !canvas.isHardwareAccelerated() || LiteMode.isPowerSaverApplied()) {
            return false;
        }
        try {
            if (refraction == null) {
                refraction = new Refraction();
            }
            refraction.draw(canvas, content, rect, r, zoom, amount);
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            refractionFailed = true;
            return false;
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
    private static final class Refraction {
        private final RenderNode node = new RenderNode("AsteraBubbleLens");
        private final RuntimeShader shader = new RuntimeShader(AndroidUtilities.readRes(R.raw.astera_bubble_lens));

        void draw(Canvas canvas, Content content, RectF rect, float r, float zoom, float amount) {
            final int pad = dp(2);
            final int left = (int) Math.floor(rect.left) - pad, top = (int) Math.floor(rect.top) - pad;
            final int right = (int) Math.ceil(rect.right) + pad, bottom = (int) Math.ceil(rect.bottom) + pad;
            node.setPosition(left, top, right, bottom);
            final RecordingCanvas recording = node.beginRecording(right - left, bottom - top);
            try {
                recording.translate(-left, -top);
                recording.scale(zoom, zoom, rect.centerX(), rect.centerY());
                content.draw(recording);
            } finally {
                node.endRecording();
            }
            shader.setFloatUniform("body", rect.left - left, rect.top - top, rect.right - left, rect.bottom - top);
            shader.setFloatUniform("radius", r);
            shader.setFloatUniform("depth", Math.min(r, dpf2(15)));
            shader.setFloatUniform("power", dpf2(13) * amount);
            shader.setFloatUniform("split", dpf2(1.5f) * amount);
            node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "img"));
            canvas.drawRenderNode(node);
        }
    }
}
