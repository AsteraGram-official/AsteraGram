package com.asteragram.messenger.preferences.home;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;

import java.util.Arrays;

/** A drawing on a page of the settings: an example of a chat that shows what the switches under it do. */
@SuppressLint("ViewConstructor")
public abstract class PageScene extends HomeScene {

    /** the pairs of the people in the examples */
    static final int[][] PEOPLE = { { 0xFFFF8A5C, 0xFFFF2D6F }, { 0xFF45C8FF, 0xFF1677FF }, { 0xFF9BE23F, 0xFF12A84E }, { 0xFFFFD02E, 0xFFFF7A1A } };
    static final int NONE = 0, LEFT = 1, RIGHT = 2;

    private final Path bubblePath = new Path();
    private final float[] corners = new float[8];

    PageScene(Context context, float minWidthDp, float heightDp) {
        super(context, minWidthDp, heightDp, 0, true);
    }

    PageScene(Context context, float minWidthDp, float heightDp, boolean endless) {
        super(context, minWidthDp, heightDp, 0, endless);
    }

    /** 0..1 of a scene that goes again and again, and the same place when it stands still. */
    static float cycle(long now, long length, float still) {
        return now == 0 ? still : now % length / (float) length;
    }

    /** Up and down, 0..1. */
    static float wave(long now, long length, float shift) {
        return now == 0 ? 0 : (float) (1 - Math.cos((now % length / (double) length + shift) * Math.PI * 2)) / 2f;
    }

    final Paint words(float size, boolean bold, int color) {
        return words(size, bold ? AndroidUtilities.bold() : AndroidUtilities.regular(), color);
    }

    final Paint words(float size, Typeface face, int color) {
        text.setShader(null);
        text.setTypeface(face);
        text.setTextSize(size);
        text.setColor(color);
        text.setTextAlign(Paint.Align.LEFT);
        return text;
    }

    /** A line of text with the middle of its letters at y. */
    final float line(Canvas canvas, CharSequence value, float x, float y, float room) {
        if (value == null || room <= 0) {
            return 0;
        }
        final CharSequence shown = TextUtils.ellipsize(value, text, room, TextUtils.TruncateAt.END);
        canvas.drawText(shown, 0, shown.length(), x, y - (text.ascent() + text.descent()) / 2f, text);
        return text.measureText(shown, 0, shown.length());
    }

    final float center(Canvas canvas, CharSequence value, float x, float y, float room) {
        final CharSequence shown = TextUtils.ellipsize(value, text, room, TextUtils.TruncateAt.END);
        final float width = text.measureText(shown, 0, shown.length());
        canvas.drawText(shown, 0, shown.length(), x - width / 2f, y - (text.ascent() + text.descent()) / 2f, text);
        return width;
    }

    final void icon(Canvas canvas, PageIcon icon, float x, float y, float size, int color, float weight) {
        icon.draw(canvas, x, y, size, line(color, weight));
    }

    final void avatar(Canvas canvas, CharSequence letter, int person, float x, float y, float radius, float corner, float alpha) {
        final int[] pair = PEOPLE[person % PEOPLE.length];
        rect.set(x - radius, y - radius, x + radius, y + radius);
        fill(pair[0], pair[1], rect.left, rect.top, rect.right, rect.bottom).setAlpha(Math.round(255 * alpha));
        final float r = Math.min(radius, corner);
        canvas.drawRoundRect(rect, r, r, fill);
        words(radius * .92f, true, alpha(0xFFFFFFFF, alpha));
        center(canvas, letter, x, y, radius * 2);
    }

    final void avatar(Canvas canvas, CharSequence letter, int person, float x, float y, float radius) {
        avatar(canvas, letter, person, x, y, radius, radius, 1f);
    }

    /** A round or square plate of a bright color with an icon. */
    final void plate(Canvas canvas, PageIcon icon, int color, float x, float y, float size, float corner, float alpha) {
        final float half = size / 2f;
        rect.set(x - half, y - half, x + half, y + half);
        bright(color, rect.left, rect.top, rect.right, rect.bottom).setAlpha(Math.round(255 * alpha));
        canvas.drawRoundRect(rect, corner, corner, fill);
        icon(canvas, icon, x, y, size * .56f, alpha(0xFFFFFFFF, alpha), 1.9f);
    }

    /** The bubble of a message: clear glass, or that of the own one. */
    final void bubble(Canvas canvas, float left, float top, float right, float bottom, float radius, int tail, boolean mine, float alpha) {
        if (alpha <= 0) {
            return;
        }
        final float r = Math.min(radius, (bottom - top) / 2f);
        Arrays.fill(corners, r);
        if (tail == LEFT) {
            corners[6] = corners[7] = Math.min(r, 5);
        } else if (tail == RIGHT) {
            corners[4] = corners[5] = Math.min(r, 5);
        }
        rect.set(left, top, right, bottom);
        bubblePath.rewind();
        bubblePath.addRoundRect(rect, corners, Path.Direction.CW);
        canvas.drawPath(bubblePath, fill(alpha(mine ? colors.solid : colors.glass && !colors.dark ? 0x8CFFFFFF : colors.soft, alpha)));
        if (!mine) {
            rect.inset(.55f, .55f);
            bubblePath.rewind();
            bubblePath.addRoundRect(rect, corners, Path.Direction.CW);
            canvas.drawPath(bubblePath, line(alpha(colors.line, alpha), 1.1f));
        }
    }

    final int inkOf(boolean mine) {
        return mine ? colors.on : colors.ink;
    }

    /** The size of a drawing that grows a bit for a moment: 0..1 from the start of it. */
    static float bump(float t, float much) {
        return t <= 0 || t >= 1 ? 1f : 1f + much * (float) Math.sin(t * Math.PI * 2.5f) * (1f - t);
    }
}
