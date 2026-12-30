package org.telegram.ui.ActionBar;

final class AsteraTextContrast {
    static final double MIN_RATIO = 4.5;
    private static final int BLACK = 0xff000000;
    private static final int WHITE = 0xffffffff;

    private AsteraTextContrast() {}

    static int readable(int foreground, int... backgrounds) {
        return readable(foreground, MIN_RATIO, backgrounds);
    }

    /** Almost without a color of its own. */
    static boolean isGray(int color) {
        final int r = (color >>> 16) & 255, g = (color >>> 8) & 255, b = color & 255;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) <= 40;
    }

    static int readable(int foreground, double needed, int[] backgrounds) {
        if (backgrounds.length == 0 || worstRatio(foreground, backgrounds) >= needed) {
            return foreground;
        }
        int target = worstRatio(BLACK, backgrounds) >= worstRatio(WHITE, backgrounds) ? BLACK : WHITE;
        if (worstRatio(target, backgrounds) < needed) {
            return worstRatio(target, backgrounds) > worstRatio(foreground, backgrounds) ? target : foreground;
        }
        int low = 0;
        int high = 256;
        while (low + 1 < high) {
            int middle = (low + high) / 2;
            if (worstRatio(mix(foreground, target, middle), backgrounds) >= needed) {
                high = middle;
            } else {
                low = middle;
            }
        }
        return mix(foreground, target, high);
    }

    static int preferredText(int background) {
        return ratio(BLACK, background) >= ratio(WHITE, background) ? BLACK : WHITE;
    }

    static double ratio(int foreground, int background) {
        background |= 0xff000000;
        foreground = composite(foreground, background);
        double first = luminance(foreground);
        double second = luminance(background);
        return (Math.max(first, second) + 0.05) / (Math.min(first, second) + 0.05);
    }

    static int composite(int foreground, int background) {
        int alpha = foreground >>> 24;
        int result = 0xff000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int channel = (((foreground >>> shift) & 255) * alpha + ((background >>> shift) & 255) * (255 - alpha) + 127) / 255;
            result |= channel << shift;
        }
        return result;
    }

    private static double worstRatio(int foreground, int[] backgrounds) {
        double ratio = Double.POSITIVE_INFINITY;
        for (int background : backgrounds) {
            ratio = Math.min(ratio, ratio(foreground, background));
        }
        return ratio;
    }

    private static int mix(int first, int second, int weight) {
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int channel = (((first >>> shift) & 255) * (256 - weight) + ((second >>> shift) & 255) * weight + 128) / 256;
            result |= channel << shift;
        }
        return result;
    }

    private static double luminance(int color) {
        return 0.2126 * linear((color >>> 16) & 255) + 0.7152 * linear((color >>> 8) & 255) + 0.0722 * linear(color & 255);
    }

    private static double linear(int channel) {
        double value = channel / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }
}
