package com.asteragram.messenger.preferences.home;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import androidx.core.graphics.PathParser;

/** The icons of the settings' pages: lines in a square of 24, each with a bright color of its own. */
public enum PageIcon {
    BACK(0xFF5F7385, "M20 12H4.5M11 5.500 4.500 12l6.500 6.500"),
    USER(0xFFFF2D78, "M8 8.5a4 4 0 1 0 8 0a4 4 0 1 0 -8 0zM4.500 20c.8-4 3.700-6 7.500-6s6.700 2 7.500 6"),
    BELL(0xFFFF3B30, "M6 16.500V11a6 6 0 0 1 12 0v5.500l1.500 1.500h-15zM10 21h4"),
    TRANSLATE(0xFF1677FF, "M3 6h9M7.500 3.500V6c0 4-2 6.500-4.500 8M5 9.500c1.200 2.200 3 3.700 5.500 4.500M12.500 20.500l4-10 4 10M13.900 17h5.200"),
    DATA(0xFFFF8A00, "M4.500 6c0-1.700 3.400-3 7.500-3s7.500 1.300 7.500 3-3.400 3-7.500 3-7.500-1.300-7.500-3zM4.500 6v6c0 1.700 3.400 3 7.500 3s7.500-1.300 7.500-3V6M4.500 12v6c0 1.700 3.400 3 7.500 3s7.500-1.300 7.500-3v-6"),
    PHONE(0xFF0AA5E0, "M9.5 3h5a2.5 2.5 0 0 1 2.5 2.5v13a2.5 2.5 0 0 1 -2.5 2.5h-5a2.5 2.5 0 0 1 -2.5 -2.5v-13a2.5 2.5 0 0 1 2.5 -2.5zM11 18h2"),
    SHIELD(0xFF12A84E, "M12 3l7.500 2.800v5.700c0 4.600-3 7.900-7.500 9.500-4.500-1.600-7.500-4.900-7.500-9.500V5.800zM8.700 12l2.300 2.300 4.300-4.600"),
    PLANE(0xFF1E9BFF, "M20.500 4 3.500 10.500l6 2.500m11-9L15 20l-5.500-7m11-9-11 9"),
    READ(0xFF00A86B, "M2.500 12.500l4.500 4.500L16 7M11.500 16.500l.5.500L21.500 7"),
    CHECK(0xFF12A84E, "M5 12.500l4.500 4.500L19 7.500"),
    EYE(0xFFFF8A00, "M2.500 12S6 5.500 12 5.500 21.500 12 21.500 12 18 18.500 12 18.500 2.500 12 2.500 12zM9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z"),
    ONLINE(0xFF16B34A, "M5.8 8.5a3.7 3.7 0 1 0 7.4 0a3.7 3.7 0 1 0 -7.4 0zM3 19.500c.6-3.500 3-5.300 6.500-5.300 1.500 0 2.800.3 3.900 1", null, "M15 17.5a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z"),
    BIN(0xFFFF3B30, "M4 6.500h16M9 6V3.500h6V6M6 6.500l1 14h10l1-14M10 10.500v6M14 10.500v6"),
    ARROW(0xFF5F7385, "M5 12h14M13 6l6 6-6 6"),
    CHEVRON(0xFF5F7385, "M9 5l7 7-7 7"),
    PEN(0xFFFF8A00, "M4 20l1-4.500L16.500 4 20 7.500 8.500 19zM14 6.500 17.500 10"),
    TYPING(0xFF1677FF, "M4 5h16v11H11l-5 4v-4H4z", "M8.500 10.500h.01M12 10.500h.01M15.500 10.500h.01", null),
    CENTER(0xFF0A9BD8, "M4 6h16M7.500 12h9M5.500 18h13"),
    SENDER(0xFFFF2D78, "M3 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0zM13 7h8M4 16h17M4 20h11"),
    GLASS(0xFF00A9C7, "M12 3s6.500 7 6.500 11.500a6.500 6.500 0 0 1-13 0C5.500 10 12 3 12 3zM9 15a3 3 0 0 0 3 3"),
    SNOW(0xFF1E9BFF, "M12 2.500v19M3.800 7.300l16.400 9.400M20.200 7.300 3.800 16.700M9.500 4.500 12 7l2.500-2.500M9.500 19.500 12 17l2.500 2.500"),
    GARLAND(0xFFF59A00, "M3 4c3 5 15 5 18 0M4.3 11a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0zM9.8 13a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0zM15.3 11a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0z"),
    SPRING(0xFFFF5A1F, "M6 4h12M6 20h12M6 4l12 3.200L6 10.400l12 3.200L6 16.800 18 20"),
    TIMER(0xFFFF8A00, "M4.5 13.5a7.5 7.5 0 1 0 15 0a7.5 7.5 0 1 0 -15 0zM12 9.500v4l2.500 2M9.500 3h5"),
    VIBRATION(0xFF5F7385, "M10 4h4a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-4a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2zM4.500 9v6M19.500 9v6M2 11v2M22 11v2"),
    CLOCK(0xFFFF8A00, "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0zM12 7v5l3.500 2"),
    PIN(0xFFFF3B5C, "M9 3.500h6l-1 6 3.500 3.500h-11L10 9.500zM12 13v7.500"),
    NOTE(0xFF16B34A, "M9 18V5.500l11-2V16M4 18a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM15 16a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z"),
    PEOPLE(0xFF0AA5E0, "M5.5 8.5a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0zM2.500 19c.6-3.500 3-5.200 6.500-5.200s5.900 1.700 6.500 5.200M15.500 5.300a3.500 3.500 0 0 1 0 6.400M18 14.500c2 .8 3 2.300 3.500 4.500"),
    CHAT(0xFF16B34A, "M12 4c5 0 8.500 3.200 8.500 7.400s-3.500 7.400-8.500 7.400c-1 0-2-.1-2.900-.4L4.500 20l1.300-3.600C4.300 15 3.500 13.300 3.500 11.400 3.500 7.200 7 4 12 4z"),
    GEAR(0xFF5F7385, "M8.8 12a3.2 3.2 0 1 0 6.4 0a3.2 3.2 0 1 0 -6.4 0zM12 2.800v3M12 18.200v3M2.800 12h3M18.200 12h3M5.500 5.500l2.100 2.100M16.400 16.400l2.100 2.100M18.500 5.500l-2.100 2.100M7.600 16.400l-2.100 2.100"),
    NEWS(0xFFFF5A1F, "M7 4.5h10a3 3 0 0 1 3 3v9a3 3 0 0 1 -3 3h-10a3 3 0 0 1 -3 -3v-9a3 3 0 0 1 3 -3zM8 9h8M8 12.500h8M8 16h4.500"),
    SLIDERS(0xFF00A396, "M4 8h8M18 8h2M4 16h2M12 16h8M12.2 8a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0 -5.6 0zM6.2 16a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0 -5.6 0z"),
    PLUS(0xFF12A84E, "M12 5v14M5 12h14"),
    WIFI(0xFF1E9BFF, "M3 9.500c5.300-4.700 12.700-4.700 18 0M6.300 13.200c3.400-3 8-3 11.400 0M9.500 16.700c1.500-1.300 3.500-1.300 5 0", "M12 20h.01", null),
    KEY(0xFFF59A00, "M4 15.5a4 4 0 1 0 8 0a4 4 0 1 0 -8 0zM11 12.500 20 3.500M16.500 7l3 3"),
    MOBILE(0xFF16B34A, "M5 20v-4M10 20v-8M15 20V8M20 20V4"),
    SWAP(0xFF00A396, "M4 8h14l-3.500-3.500M20 16H6l3.500 3.500"),
    SEARCH(0xFF1677FF, "M4.5 11a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0zM16 16l4.500 4.500"),
    RESET(0xFFFF8A00, "M4.500 11a7.800 7.800 0 1 1 1.400 5.500M4.500 5v6h6"),
    PUZZLE(0xFF1F6BFF, "M4 8h4.500a2.300 2.300 0 1 1 4.500 0H17v4.300a2.300 2.300 0 1 1 0 4.500V20H4z"),
    CLOUD(0xFF1E9BFF, "M7 18.500a4.300 4.300 0 0 1-.4-8.600 5.700 5.700 0 0 1 11-.5A4.600 4.600 0 0 1 17 18.500z"),
    BOLT(0xFFF59A00, "M13 2.500 5 13.500h6l-1 8 8-11h-6z"),
    IMAGE(0xFFFF2D78, "M6.5 4.5h11a3 3 0 0 1 3 3v9a3 3 0 0 1 -3 3h-11a3 3 0 0 1 -3 -3v-9a3 3 0 0 1 3 -3zM7.2 10a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0zM4 17l5-4 3.500 2.500L16 12l4.500 4"),
    MOON(0xFF2F5BEA, "M19.500 14.500A8 8 0 1 1 10 4.200a6.500 6.500 0 0 0 9.500 10.300z"),
    GLOBE(0xFF0AA5E0, "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0zM3.500 12h17M12 3.500c5 5 5 12 0 17-5-5-5-12 0-17z"),
    LEAF(0xFF16B34A, "M5 19C4 10 9 4.500 20 4.500 20 15 14.500 20 7 17.500M5 19c2-5 5-7.500 9-9.500"),
    STICKER(0xFFF59A00, "M20 12a8 8 0 1 0-8 8c1 0 8-7 8-8zM12 20c0-5 3-8 8-8"),
    SEND(0xFF5F7385, "M12 19V5M6 11l6-6 6 6"),
    ARCHIVE(0xFF1677FF, "M4 5h16v4H4zM5.500 9v10.500h13V9M10 13h4"),
    PLAY(0xFFFF3B5C, "M7 4.500v15l12-7.500z"),
    PAUSE(0xFF00A396, "M8 5v14M16 5v14"),
    EAR(0xFFFF8A00, "M7 10a5 5 0 1 1 9.500 2.200c-1 1.800-2.800 2.300-3 4.300-.2 2.300-1.700 3.500-3.500 3.500S7 18.500 7 17M10 10a2 2 0 1 1 3.500 1.300"),
    RETURN(0xFF1677FF, "M20 5v8H5M9 8.500 4.500 13 9 17.500"),
    RULER(0xFFF59A00, "M3 15.500 15.500 3 21 8.500 8.500 21zM7 12l2 2M10 9l2 2M13 6l2 2"),
    SHARE(0xFF1E9BFF, "M4 12v7.500h16V12M12 15V3.500M7.500 8 12 3.500 16.500 8"),
    OPEN(0xFF5F7385, "M14 4h6v6M20 4l-9.500 9.500M18 13.500v6H4.500V6h6"),
    BLUETOOTH(0xFF5F7385, "M7 8l10 8-5 4V4l5 4-10 8"),
    BUG(0xFFFF3B30, "M8 9h8v6a4 4 0 0 1-8 0zM9 9a3 3 0 0 1 6 0M3.500 8 8 11M20.500 8 16 11M3 14h5M16 14h5M4.500 20 8.500 17M19.500 20l-4-3"),
    CODE(0xFF00A396, "M8.500 7 3.500 12l5 5M15.500 7l5 5-5 5"),
    LOCK(0xFFFF5A1F, "M8 10.5h8a3 3 0 0 1 3 3v4a3 3 0 0 1 -3 3h-8a3 3 0 0 1 -3 -3v-4a3 3 0 0 1 3 -3zM8 10.500V8a4 4 0 0 1 8 0v2.500"),
    HEART(0xFFFF3B5C, null, null, "M12 20.5S3 15 3 8.9C3 6 5.2 4 7.7 4c1.800 0 3.400 1 4.300 2.600C12.900 5 14.500 4 16.300 4 18.800 4 21 6 21 8.900 21 15 12 20.500 12 20.500z"),
    STAR(0xFFF59A00, null, null, "M12 3l2.700 5.700 6.300.8-4.600 4.300 1.200 6.200-5.600-3.100L6.400 20l1.200-6.200L3 9.500l6.300-.8z");

    public final int color;
    private final String line, dots, fill;
    private Path linePath, dotsPath, fillPath;

    PageIcon(int color, String line) {
        this(color, line, null, null);
    }

    /**
     * @param dots drawn with a thick line
     * @param fill a filled shape
     */
    PageIcon(int color, String line, String dots, String fill) {
        this.color = color;
        this.line = line;
        this.dots = dots;
        this.fill = fill;
    }

    private void make() {
        if (linePath == null && dotsPath == null && fillPath == null) {
            linePath = line == null ? null : PathParser.createPathFromPathData(line);
            dotsPath = dots == null ? null : PathParser.createPathFromPathData(dots);
            fillPath = fill == null ? null : PathParser.createPathFromPathData(fill);
        }
    }

    /** With the color and the shader of the paint. */
    public void draw(Canvas canvas, float centerX, float centerY, float size, Paint paint) {
        make();
        final float width = paint.getStrokeWidth();
        final Paint.Style style = paint.getStyle();
        canvas.save();
        canvas.translate(centerX - size / 2f, centerY - size / 2f);
        canvas.scale(size / 24f, size / 24f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        if (linePath != null) {
            paint.setStrokeWidth(1.8f);
            canvas.drawPath(linePath, paint);
        }
        if (dotsPath != null) {
            paint.setStrokeWidth(2.6f);
            canvas.drawPath(dotsPath, paint);
        }
        if (fillPath != null) {
            paint.setStyle(Paint.Style.FILL);
            canvas.drawPath(fillPath, paint);
        }
        canvas.restore();
        paint.setStyle(style);
        paint.setStrokeWidth(width);
    }
}
