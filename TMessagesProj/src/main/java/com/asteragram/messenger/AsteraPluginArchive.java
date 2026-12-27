package com.asteragram.messenger;

import java.io.File;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Checks the new archive entry points without loading any plugin code. */
public final class AsteraPluginArchive {
    private static final long MAX_FILE = 32L * 1024 * 1024;
    private static final long MAX_UNCOMPRESSED = 64L * 1024 * 1024;
    private static final int MAX_ENTRIES = 512;
    private static final Set<String> SOURCE_EXTENSIONS = new HashSet<>(Arrays.asList(
        "py", "yml", "yaml", "json", "txt", "md", "png", "jpg", "jpeg", "webp", "svg"
    ));

    private AsteraPluginArchive() {}

    public static boolean isSourceArchive(File file) {
        if (file == null || !file.isFile() || file.length() <= 0 || file.length() > MAX_FILE) return false;
        try (ZipFile zip = new ZipFile(file)) {
            if (zip.size() <= 0 || zip.size() > MAX_ENTRIES) return false;
            Set<String> names = new HashSet<>();
            boolean manifest = false;
            boolean source = false;
            long total = 0;
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name.isEmpty() || name.startsWith("/") || name.contains("\\") ||
                    name.contains(":") || name.indexOf(0) >= 0 ||
                    !names.add(name.toLowerCase(Locale.ROOT))) return false;
                for (String part : name.split("/")) {
                    if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
                }
                if (entry.isDirectory()) continue;
                long size = entry.getSize();
                if (size < 0 || size > MAX_UNCOMPRESSED - total) return false;
                total += size;
                int dot = name.lastIndexOf('.');
                if (dot < 0) return false;
                String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
                if (!SOURCE_EXTENSIONS.contains(ext)) return false;
                // Opening a stream checks that the entry is readable (no password prompt).
                try (InputStream stream = zip.getInputStream(entry)) {
                    byte[] magic = new byte[4];
                    int count = 0;
                    while (count < magic.length) {
                        int n = stream.read(magic, count, magic.length - count);
                        if (n <= 0) break;
                        count += n;
                    }
                    if (count == 4 &&
                        ((magic[0] == 0x7f && magic[1] == 'E' && magic[2] == 'L' && magic[3] == 'F') ||
                         (magic[0] == 'd' && magic[1] == 'e' && magic[2] == 'x' && magic[3] == '\n') ||
                         (magic[0] == 'P' && magic[1] == 'K') ||
                         (magic[2] == 13 && magic[3] == 10 && ext.equals("py")))) return false;
                }
                if (name.equals("refmap.yml") || name.equals("refmap.yaml") || name.equals("refmap.json") ||
                    name.equals("metainfo.yml") || name.equals("metainfo.yaml") || name.equals("metainfo.json")) manifest = true;
                if (ext.equals("py")) source = true;
            }
            return manifest && source;
        } catch (Exception e) {
            return false;
        }
    }
}
