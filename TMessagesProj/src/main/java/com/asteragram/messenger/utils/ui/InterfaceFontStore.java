package com.asteragram.messenger.utils.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Interface fonts are copied to private storage; the picker URI is not retained. */
public final class InterfaceFontStore {
    private static final String SELECTED = "selected";
    private static final String FONT_PREFIX = "font_";
    private static final int MAX_COUNT = 24;

    // AsteraGram: fonts shipped with the app, shown in the picker alongside imported ones.
    private static final String[][] BUNDLED = {
        {"LiberationSans.ttf", "Liberation Sans"},
        {"LiberationSerif.ttf", "Liberation Serif"},
        {"LiberationMono.ttf", "Liberation Mono"},
        {"DejaVuSans.ttf", "DejaVu Sans"},
        {"DejaVuSerif.ttf", "DejaVu Serif"},
        {"DejaVuMono.ttf", "DejaVu Mono"},
        {"Carlito.ttf", "Carlito"},
        // in the place of Caladea, which has no Cyrillic letters: half of a line was in another font
        {"NotoSerif.ttf", "Noto Serif", "Caladea.ttf"},
        {"FreeSans.ttf", "FreeSans"},
        {"FreeMono.ttf", "FreeMono"},
    };
    private static final int MAX_BYTES = 12 * 1024 * 1024;
    private static final HashMap<String, Typeface> styled = new HashMap<>();
    private static String selected;
    private static Typeface base;
    private static boolean attemptedLoad;

    private InterfaceFontStore() {}

    public static final class Entry {
        public final String id;
        public final String name;
        Entry(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("asteragram_interface_fonts", Context.MODE_PRIVATE);
    }

    private static File dir(Context context) {
        return new File(context.getFilesDir(), "asteragram_interface_fonts");
    }

    private static boolean validId(String id) {
        return id != null && id.matches("[0-9a-f]{32}");
    }

    public static ArrayList<Entry> entries(Context context) {
        ArrayList<Entry> result = new ArrayList<>();
        for (Map.Entry<String, ?> pref : prefs(context).getAll().entrySet()) {
            if (!pref.getKey().startsWith(FONT_PREFIX) || !(pref.getValue() instanceof String)) continue;
            String id = pref.getKey().substring(FONT_PREFIX.length());
            if (validId(id) && new File(dir(context), id).isFile()) {
                result.add(new Entry(id, (String) pref.getValue()));
            }
        }
        result.sort((a, b) -> {
            int order = a.name.compareToIgnoreCase(b.name);
            return order == 0 ? a.id.compareTo(b.id) : order;
        });
        return result;
    }

    /** Those of the app come back by themselves, so there is no use in deleting them. */
    public static boolean isBundled(String id) {
        for (String[] f : BUNDLED) {
            if (id.equals(md5Hex(f[f.length - 1]))) return true;
        }
        return false;
    }

    private static final HashMap<String, Typeface> samples = new HashMap<>();
    private static final HashMap<String, Boolean> russian = new HashMap<>();

    /** The font itself, to show its name with it. Null if it can't be read. */
    public static synchronized Typeface sample(Context context, String id, boolean bold) {
        if (!validId(id)) return null;
        String key = bold ? id + "b" : id;
        if (!samples.containsKey(key)) {
            Typeface font = load(new File(dir(context), id));
            if (font != null && bold) font = Typeface.create(font, Typeface.BOLD);
            samples.put(key, font);
        }
        return samples.get(key);
    }

    /** {@link #hasCyrillic} reads the file, so its answer is kept. */
    public static synchronized boolean isRussian(Context context, String id) {
        Boolean known = russian.get(id);
        if (known == null) russian.put(id, known = hasCyrillic(context, id));
        return known;
    }

    public static synchronized String selectedId(Context context) {
        if (selected == null) {
            replaceGivenUp(context);
            String value = prefs(context).getString(SELECTED, "");
            selected = validId(value) && new File(dir(context), value).isFile() ? value : "";
        }
        return selected;
    }

    public static String selectedTitle() {
        Context context = ApplicationLoader.applicationContext;
        if (context == null) return null;
        String id = selectedId(context);
        return id.isEmpty() ? null : prefs(context).getString(FONT_PREFIX + id, null);
    }

    public static synchronized void select(Context context, String id) {
        selected = validId(id) && new File(dir(context), id).isFile() ? id : "";
        prefs(context).edit().putString(SELECTED, selected).apply();
        styled.clear();
        base = null;
        attemptedLoad = false;
    }

    public static synchronized boolean remove(Context context, String id) {
        if (!validId(id)) return false;
        File file = new File(dir(context), id);
        if (file.exists() && !file.delete()) return false;
        prefs(context).edit().remove(FONT_PREFIX + id).apply();
        if (id.equals(selectedId(context))) select(context, null);
        return true;
    }

    public static Entry importFont(Context context, Uri uri) throws IOException {
        if (!"content".equals(uri.getScheme())) throw new IOException("Unsupported source");
        if (entries(context).size() >= MAX_COUNT) throw new IOException("Font library is full");
        File dir = dir(context);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Font storage unavailable");
        String name = null;
        try (android.database.Cursor cursor = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
        } catch (RuntimeException ignored) {
            // Some document providers do not expose a display name.
        }
        name = name == null ? "" : name.replaceAll("[\\p{Cc}\\p{Cf}/\\\\]", "").trim();
        if (name.length() > 80) name = name.substring(0, 80);
        String id = UUID.randomUUID().toString().replace("-", "");
        File tmp = File.createTempFile("import-", ".tmp", dir);
        try {
            try (InputStream input = context.getContentResolver().openInputStream(uri);
                    FileOutputStream output = new FileOutputStream(tmp)) {
                if (input == null) throw new IOException("Could not open font");
                byte[] buffer = new byte[8192];
                int total = 0;
                for (int count; (count = input.read(buffer)) != -1; ) {
                    if (count == 0) throw new IOException("Could not read font");
                    total += count;
                    if (total > MAX_BYTES) throw new IOException("Font exceeds size limit");
                    output.write(buffer, 0, count);
                }
            }
            boolean isOtf = validateSfnt(tmp);
            if (load(tmp) == null) throw new IOException("Android could not parse font");
            if (name.isEmpty()) name = "Font-" + id.substring(0, 8) + (isOtf ? ".otf" : ".ttf");
            return publish(context, dir, tmp, id, name);
        } finally {
            tmp.delete();
        }
    }

    /** Copies the bundled fonts into private storage once, so they appear in the picker. */
    public static synchronized void seedBundled(Context context) {
        try {
            File dir = dir(context);
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            SharedPreferences p = prefs(context);
            for (String[] f : BUNDLED) {
                String id = md5Hex(f[f.length - 1]);
                if (id == null) continue;
                File dst = new File(dir, id);
                if (!dst.isFile() && !copyBundled(context, f[0], dir, dst)) {
                    continue;
                }
                if (!(p.getAll().get(FONT_PREFIX + id) instanceof String)) {
                    p.edit().putString(FONT_PREFIX + id, f[1]).apply();
                }
            }
        } catch (Throwable ignore) {
        }
    }

    private static boolean copyBundled(Context context, String asset, File dir, File dst) throws IOException {
        File tmp = File.createTempFile("seed-", ".tmp", dir);
        boolean ok = false;
        try (InputStream in = context.getAssets().open("astera_fonts/" + asset);
                FileOutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) != -1; ) out.write(buf, 0, n);
            ok = true;
        } catch (Throwable ignore) {
        }
        if (!ok || !tmp.renameTo(dst)) {
            tmp.delete();
            return false;
        }
        return true;
    }

    /** A bundled font was given up for another: who has chosen it gets the new one under the same id. */
    private static void replaceGivenUp(Context context) {
        try {
            SharedPreferences p = prefs(context);
            for (String[] f : BUNDLED) {
                if (f.length < 3) continue;
                String id = md5Hex(f[2]);
                Object name = id == null ? null : p.getAll().get(FONT_PREFIX + id);
                if (!(name instanceof String) || f[1].equals(name)) continue;
                File dir = dir(context);
                if (copyBundled(context, f[0], dir, new File(dir, id))) {
                    p.edit().putString(FONT_PREFIX + id, f[1]).apply();
                }
            }
        } catch (Throwable ignore) {
        }
    }

    /** Whether the font has Russian letters. Without them they come from the system's font, in the middle of a line. */
    public static boolean hasCyrillic(Context context, String id) {
        if (!validId(id)) return true;
        try (RandomAccessFile font = new RandomAccessFile(new File(dir(context), id), "r")) {
            return hasCodepoint(font, 0x0416) && hasCodepoint(font, 0x044F);
        } catch (Throwable ignore) {
            return true;
        }
    }

    /** Looks the letter up in the font itself: the system says yes for its own fallback too. */
    private static boolean hasCodepoint(RandomAccessFile font, int code) throws IOException {
        font.seek(4);
        int tables = font.readUnsignedShort();
        long cmap = -1;
        for (int i = 0; i < tables; ++i) {
            font.seek(12 + 16L * i);
            int tag = font.readInt();
            font.readInt();
            long offset = font.readInt() & 0xffffffffL;
            if (tag == 0x636D6170) cmap = offset;
        }
        if (cmap < 0) return true;
        font.seek(cmap + 2);
        int count = font.readUnsignedShort();
        boolean known = false;
        for (int i = 0; i < count; ++i) {
            font.seek(cmap + 4 + 8L * i + 4);
            long start = cmap + (font.readInt() & 0xffffffffL);
            font.seek(start);
            int format = font.readUnsignedShort();
            if (format == 4) {
                known = true;
                font.seek(start + 6);
                int segments = font.readUnsignedShort() / 2;
                long ends = start + 14, starts = ends + 2L * segments + 2;
                long deltas = starts + 2L * segments, ranges = deltas + 2L * segments;
                for (int s = 0; s < segments; ++s) {
                    font.seek(ends + 2L * s);
                    if (font.readUnsignedShort() < code) continue;
                    font.seek(starts + 2L * s);
                    int from = font.readUnsignedShort();
                    if (from > code) break;
                    font.seek(deltas + 2L * s);
                    int delta = font.readUnsignedShort();
                    font.seek(ranges + 2L * s);
                    int range = font.readUnsignedShort();
                    if (range == 0) {
                        if (((code + delta) & 0xffff) != 0) return true;
                    } else {
                        font.seek(ranges + 2L * s + range + 2L * (code - from));
                        if (font.readUnsignedShort() != 0) return true;
                    }
                    break;
                }
            } else if (format == 12) {
                known = true;
                font.seek(start + 12);
                long groups = font.readInt() & 0xffffffffL;
                for (long g = 0; g < Math.min(groups, 20000); ++g) {
                    font.seek(start + 16 + 12 * g);
                    long from = font.readInt() & 0xffffffffL, to = font.readInt() & 0xffffffffL;
                    if (from > code) break;
                    if (to >= code) return true;
                }
            }
        }
        return !known;
    }

    private static String md5Hex(String s) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] d = md.digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    private static synchronized Entry publish(Context context, File dir, File tmp, String id, String name) throws IOException {
        if (entries(context).size() >= MAX_COUNT) throw new IOException("Font library is full");
        File saved = new File(dir, id);
        if (!tmp.renameTo(saved)) throw new IOException("Could not save font");
        if (!prefs(context).edit().putString(FONT_PREFIX + id, name).commit()) {
            saved.delete();
            throw new IOException("Could not save font preference");
        }
        return new Entry(id, name);
    }

    private static boolean validateSfnt(File file) throws IOException {
        try (RandomAccessFile font = new RandomAccessFile(file, "r")) {
            long size = font.length();
            if (size < 12) throw new IOException("Invalid font");
            int magic = font.readInt();
            if (magic != 0x00010000 && magic != 0x4F54544F) throw new IOException("Not a TTF or OTF font");
            int tables = font.readUnsignedShort();
            long directoryEnd = 12L + 16L * tables;
            if (tables < 1 || tables > 256 || directoryEnd > size) throw new IOException("Invalid font tables");
            font.seek(12);
            boolean hasCmap = false;
            boolean hasHead = false;
            for (int i = 0; i < tables; ++i) {
                int tag = font.readInt();
                font.readInt(); // checksum
                long offset = font.readInt() & 0xffffffffL;
                long length = font.readInt() & 0xffffffffL;
                if (offset < directoryEnd || offset + length > size) throw new IOException("Invalid font table");
                if (tag == 0x636D6170 && length >= 4) hasCmap = true;
                if (tag == 0x68656164 && length >= 54) hasHead = true;
            }
            if (!hasCmap || !hasHead) throw new IOException("Missing font tables");
            return magic == 0x4F54544F;
        }
    }

    private static Typeface load(File file) {
        try {
            if (Build.VERSION.SDK_INT >= 26) return new Typeface.Builder(file).build();
            Typeface font = Typeface.createFromFile(file);
            return font == Typeface.DEFAULT ? null : font;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    public static Typeface getTypeface(String path) {
        int weight;
        boolean italic = false;
        switch (path) {
            case AndroidUtilities.TYPEFACE_ROBOTO_REGULAR: weight = 400; break;
            case AndroidUtilities.TYPEFACE_ROBOTO_ITALIC: weight = 400; italic = true; break;
            case AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM: weight = 500; break;
            case AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM_ITALIC: weight = 500; italic = true; break;
            case AndroidUtilities.TYPEFACE_ROBOTO_EXTRA_BOLD: weight = 800; break;
            default: return null; // Do not substitute emoji, code, special displays, or mono fonts.
        }
        Context context = ApplicationLoader.applicationContext;
        if (context == null) return null;
        synchronized (InterfaceFontStore.class) {
            String id = selectedId(context);
            if (id.isEmpty()) return null;
            Typeface value = styled.get(path);
            if (value != null) return value;
            if (!attemptedLoad) {
                attemptedLoad = true;
                base = load(new File(dir(context), id));
            }
            if (base == null) return null;
            if (Build.VERSION.SDK_INT >= 28) value = Typeface.create(base, weight, italic);
            else value = Typeface.create(base, (weight > 400 ? Typeface.BOLD : 0) | (italic ? Typeface.ITALIC : 0));
            if (value != null) styled.put(path, value);
            return value;
        }
    }
}
