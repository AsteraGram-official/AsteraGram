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
        {"Caladea.ttf", "Caladea"},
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

    public static synchronized String selectedId(Context context) {
        if (selected == null) {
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
                String id = md5Hex(f[0]);
                if (id == null) continue;
                File dst = new File(dir, id);
                if (!dst.isFile()) {
                    File tmp = File.createTempFile("seed-", ".tmp", dir);
                    boolean ok = false;
                    try (InputStream in = context.getAssets().open("astera_fonts/" + f[0]);
                            FileOutputStream out = new FileOutputStream(tmp)) {
                        byte[] buf = new byte[8192];
                        for (int n; (n = in.read(buf)) != -1; ) out.write(buf, 0, n);
                        ok = true;
                    } catch (Throwable t) {
                        tmp.delete();
                    }
                    if (!ok || !tmp.renameTo(dst)) {
                        tmp.delete();
                        continue;
                    }
                }
                if (!(p.getAll().get(FONT_PREFIX + id) instanceof String)) {
                    p.edit().putString(FONT_PREFIX + id, f[1]).apply();
                }
            }
        } catch (Throwable ignore) {
        }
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
