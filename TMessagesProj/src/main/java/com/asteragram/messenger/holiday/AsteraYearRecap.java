package com.asteragram.messenger.holiday;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;

import java.util.Calendar;
import java.util.TimeZone;

final class AsteraYearRecap {
    static final int YEAR = 2026;
    static final String QUERY = "SELECT "
            + "COUNT(CASE WHEN out = 1 THEN 1 END), "
            + "COUNT(CASE WHEN out = 0 THEN 1 END), "
            + "COUNT(DISTINCT uid), MIN(date), MAX(date) "
            + "FROM messages_v2 "
            + "WHERE date >= ? AND date < ? AND mid > 0 AND send_state = 0 "
            + "AND out IN (0, 1) AND uid != ? "
            + "AND (uid < 0 OR (uid > 0 AND (uid & 6917529027641081856) = 0))";

    interface Callback {
        void complete(Snapshot snapshot);
    }

    static final class Snapshot {
        final long outgoing;
        final long incoming;
        final long dialogs;
        final long firstDate;
        final long lastDate;
        final TimeZone timeZone;

        Snapshot(long outgoing, long incoming, long dialogs, long firstDate, long lastDate, TimeZone timeZone) {
            this.outgoing = outgoing;
            this.incoming = incoming;
            this.dialogs = dialogs;
            this.firstDate = firstDate;
            this.lastDate = lastDate;
            this.timeZone = timeZone;
        }

        boolean isEmpty() {
            return outgoing == 0 && incoming == 0;
        }
    }

    private AsteraYearRecap() {
    }

    static boolean isSameAccount(int account, long userId) {
        if (userId == 0 || account != UserConfig.selectedAccount || !UserConfig.isValidAccount(account)) {
            return false;
        }
        return UserConfig.getInstance(account).getClientUserId() == userId;
    }

    static void load(int account, long userId, Callback callback) {
        if (!isSameAccount(account, userId)) {
            callback.complete(null);
            return;
        }
        TimeZone timeZone = TimeZone.getDefault();
        long now = System.currentTimeMillis() / 1000;
        long start = yearStart(YEAR, timeZone);
        long end = Math.min(yearStart(YEAR + 1, timeZone), now + 1);
        MessagesStorage storage = MessagesStorage.getInstance(account);
        boolean posted = storage.getStorageQueue().postRunnable(() -> {
            Snapshot snapshot = null;
            SQLiteCursor cursor = null;
            try {
                if (isSameAccount(account, userId)) {
                    cursor = storage.getDatabase().queryFinalized(QUERY, start, end, userId);
                    if (cursor.next()) {
                        snapshot = new Snapshot(
                                cursor.longValue(0), cursor.longValue(1), cursor.longValue(2),
                                cursor.isNull(3) ? 0 : cursor.longValue(3),
                                cursor.isNull(4) ? 0 : cursor.longValue(4), timeZone);
                    }
                }
            } catch (Exception error) {
                FileLog.e(error);
            } finally {
                if (cursor != null) {
                    cursor.dispose();
                }
            }
            Snapshot result = snapshot;
            AndroidUtilities.runOnUIThread(() -> callback.complete(isSameAccount(account, userId) ? result : null));
        });
        if (!posted) {
            callback.complete(null);
        }
    }

    private static long yearStart(int year, TimeZone timeZone) {
        Calendar calendar = Calendar.getInstance(timeZone);
        calendar.clear();
        calendar.set(year, Calendar.JANUARY, 1, 0, 0, 0);
        return calendar.getTimeInMillis() / 1000;
    }
}
