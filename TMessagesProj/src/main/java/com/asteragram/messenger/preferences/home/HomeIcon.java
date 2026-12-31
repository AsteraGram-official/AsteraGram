package com.asteragram.messenger.preferences.home;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import androidx.core.graphics.PathParser;

/** The line icons on the tiles, in a square of 24. */
enum HomeIcon {
    USER("M8 8.5a4 4 0 1 0 8 0a4 4 0 1 0-8 0zM4.5 20c.8-4 3.7-6 7.5-6s6.7 2 7.5 6"),
    BELL("M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15zM10 21h4"),
    TRANSLATE("M3 6h9M7.5 3.5V6c0 4-2 6.500-4.500 8M5 9.500c1.200 2.200 3 3.700 5.500 4.500M12.500 20.500l4-10 4 10M13.900 17h5.200"),
    DATA_TOP("M4.5 6c0-1.700 3.400-3 7.500-3s7.500 1.300 7.500 3-3.400 3-7.500 3-7.500-1.300-7.500-3z"),
    DATA_MIDDLE("M4.5 6v6c0 1.700 3.400 3 7.500 3s7.500-1.300 7.500-3V6"),
    DATA_BOTTOM("M4.500 12v6c0 1.700 3.400 3 7.500 3s7.500-1.300 7.500-3v-6"),
    PHONE("M9.5 3h5a2.500 2.500 0 0 1 2.500 2.500v13a2.500 2.500 0 0 1-2.500 2.500h-5a2.500 2.500 0 0 1-2.500-2.500v-13a2.500 2.500 0 0 1 2.500-2.500zM11 18h2"),
    SHIELD("M12 3l7.500 2.800v5.700c0 4.600-3 7.900-7.500 9.500-4.500-1.600-7.500-4.900-7.500-9.500V5.800zM8.700 12l2.300 2.300 4.300-4.600"),
    PLANE("M20.500 4L3.500 10.500l6 2.500M20.500 4L15 20l-5.500-7M20.500 4L9.500 13"),
    ONLINE("M5.800 8.500a3.700 3.700 0 1 0 7.400 0a3.700 3.700 0 1 0-7.400 0zM3 19.500c.6-3.500 3-5.300 6.500-5.300 1.500 0 2.800.3 3.900 1"),
    READ("M2.500 12.500l4.500 4.500L16 7M11.500 16.500l.5.500L21.500 7"),
    EYE("M2.500 12S6 5.500 12 5.500 21.500 12 21.500 12 18 18.500 12 18.500 2.500 12 2.500 12zM9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0z"),
    HEART("M12 20.500S3 15 3 8.900C3 6 5.200 4 7.700 4c1.800 0 3.400 1 4.300 2.600C12.900 5 14.500 4 16.300 4 18.800 4 21 6 21 8.900 21 15 12 20.500 12 20.500z"),
    BIN("M4 6.500h16M9 6V3.500h6V6M6 6.500l1 14h10l1-14"),
    ARROW("M5 12h14M13 6l6 6-6 6");

    private final String data;
    private Path path;

    HomeIcon(String data) {
        this.data = data;
    }

    Path getPath() {
        if (path == null) {
            path = PathParser.createPathFromPathData(data);
        }
        return path;
    }

    /** Draws with a stroke of 1.8 of the 24, or filled with a paint that fills. */
    void draw(Canvas canvas, float centerX, float centerY, float size, Paint paint) {
        canvas.save();
        canvas.translate(centerX - size / 2f, centerY - size / 2f);
        canvas.scale(size / 24f, size / 24f);
        final float width = paint.getStrokeWidth();
        paint.setStrokeWidth(1.8f);
        canvas.drawPath(getPath(), paint);
        paint.setStrokeWidth(width);
        canvas.restore();
    }
}
