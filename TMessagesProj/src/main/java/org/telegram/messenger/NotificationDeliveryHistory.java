package org.telegram.messenger;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

final class NotificationDeliveryHistory {
    private static final int LIMIT = 8192;
    private static final long RETENTION_MS = 30L * 24 * 60 * 60 * 1000;
    private final LinkedHashMap<String, Long> entries = new LinkedHashMap<>();
    private boolean dirty;

    NotificationDeliveryHistory(String encoded, long now) {
        if (encoded != null && !encoded.isEmpty()) {
            for (String line : encoded.split("\n")) {
                int separator = line.lastIndexOf('|');
                if (separator <= 0) continue;
                try {
                    long timestamp = Long.parseLong(line.substring(separator + 1));
                    if (timestamp > 0 && (timestamp > now || now - timestamp <= RETENTION_MS)) {
                        entries.put(line.substring(0, separator), timestamp);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        trim(now);
    }

    static String messageKey(long dialogId, int messageId, long randomId, int eventKind, int date, long fromId, int payloadHash) {
        if (eventKind == 0 && messageId != 0) return "m:" + dialogId + ":" + messageId;
        if (eventKind == 0 && randomId != 0) return randomKey(randomId);
        return "e:" + eventKind + ":" + dialogId + ":" + messageId + ":" + randomId + ":" + date + ":" + fromId + ":" + payloadHash;
    }

    static String randomKey(long randomId) {
        return randomId == 0 ? null : "r:" + randomId;
    }

    static String storyKey(long dialogId, int storyId) {
        return "s:" + dialogId + ":" + storyId;
    }

    boolean contains(String key, long now) {
        if (key == null) return false;
        Long timestamp = entries.get(key);
        return timestamp != null && (timestamp > now || now - timestamp <= RETENTION_MS);
    }

    void record(String key, long now) {
        if (key == null || contains(key, now)) return;
        entries.remove(key);
        entries.put(key, now);
        dirty = true;
        if (entries.size() > LIMIT) trim(now);
    }

    private void trim(long now) {
        Iterator<Map.Entry<String, Long>> iterator = entries.entrySet().iterator();
        while (iterator.hasNext()) {
            long timestamp = iterator.next().getValue();
            if (entries.size() > LIMIT || timestamp <= now && now - timestamp > RETENTION_MS) {
                iterator.remove();
                dirty = true;
            }
        }
    }

    boolean isDirty() {
        return dirty;
    }

    String encode(long now) {
        trim(now);
        StringBuilder result = new StringBuilder();
        for (Map.Entry<String, Long> entry : entries.entrySet()) {
            result.append(entry.getKey()).append('|').append(entry.getValue()).append('\n');
        }
        return result.toString();
    }

    void saved() {
        dirty = false;
    }
}
