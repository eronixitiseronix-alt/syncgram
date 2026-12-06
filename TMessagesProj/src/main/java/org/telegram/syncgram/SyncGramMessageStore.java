package org.telegram.syncgram;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SyncGramMessageStore extends SQLiteOpenHelper {

    private static final String DB_NAME = "syncgram_messages.db";
    private static final int DB_VERSION = 1;

    private static final String TABLE_DELETED = "deleted_messages";
    private static final String TABLE_EDITS = "edit_history";

    private static volatile SyncGramMessageStore instance;
    private static final ConcurrentHashMap<String, Boolean> deletedCache = new ConcurrentHashMap<>();
    private static volatile boolean cacheLoaded = false;
    private static final ExecutorService dbExecutor = Executors.newSingleThreadExecutor();

    public static class EditEntry {
        public final String oldText;
        public final long editedAt;

        public EditEntry(String oldText, long editedAt) {
            this.oldText = oldText;
            this.editedAt = editedAt;
        }
    }

    private SyncGramMessageStore(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    public static SyncGramMessageStore getInstance() {
        if (instance == null) {
            synchronized (SyncGramMessageStore.class) {
                if (instance == null && ApplicationLoader.applicationContext != null) {
                    instance = new SyncGramMessageStore(ApplicationLoader.applicationContext);
                    instance.loadCacheAsync();
                }
            }
        }
        return instance;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_DELETED + " (" +
                "account INTEGER NOT NULL, " +
                "dialog_id INTEGER NOT NULL, " +
                "msg_id INTEGER NOT NULL, " +
                "deleted_at INTEGER NOT NULL, " +
                "PRIMARY KEY (account, dialog_id, msg_id))");
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_EDITS + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "account INTEGER NOT NULL, " +
                "dialog_id INTEGER NOT NULL, " +
                "msg_id INTEGER NOT NULL, " +
                "old_text TEXT, " +
                "edited_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_edits_lookup ON " + TABLE_EDITS + " (account, dialog_id, msg_id)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    private static String cacheKey(int account, long dialogId, int msgId) {
        return account + ":" + dialogId + ":" + msgId;
    }

    private void loadCacheAsync() {
        if (cacheLoaded) {
            return;
        }
        dbExecutor.execute(() -> {
            if (cacheLoaded) {
                return;
            }
            try {
                SQLiteDatabase db = getReadableDatabase();
                try (Cursor cursor = db.query(TABLE_DELETED, new String[]{"account", "dialog_id", "msg_id"}, null, null, null, null, null)) {
                    while (cursor.moveToNext()) {
                        int acc = cursor.getInt(0);
                        long did = cursor.getLong(1);
                        int mid = cursor.getInt(2);
                        deletedCache.put(cacheKey(acc, did, mid), Boolean.TRUE);
                    }
                }
                cacheLoaded = true;
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    public static void markDeleted(int account, long dialogId, Collection<Integer> msgIds) {
        if (msgIds == null || msgIds.isEmpty()) {
            return;
        }
        final ArrayList<Integer> copy = new ArrayList<>(msgIds);
        for (int mid : copy) {
            deletedCache.put(cacheKey(account, dialogId, mid), Boolean.TRUE);
        }
        final SyncGramMessageStore store = getInstance();
        if (store == null) {
            return;
        }
        final long now = System.currentTimeMillis();
        dbExecutor.execute(() -> {
            try {
                SQLiteDatabase db = store.getWritableDatabase();
                db.beginTransaction();
                try {
                    for (int mid : copy) {
                        ContentValues cv = new ContentValues();
                        cv.put("account", account);
                        cv.put("dialog_id", dialogId);
                        cv.put("msg_id", mid);
                        cv.put("deleted_at", now);
                        db.insertWithOnConflict(TABLE_DELETED, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                    }
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    public static boolean isDeleted(int account, long dialogId, int msgId) {
        if (!SyncGramConfig.isSaveDeletedEnabled()) {
            return false;
        }
        getInstance();
        if (Boolean.TRUE.equals(deletedCache.get(cacheKey(account, dialogId, msgId)))) {
            return true;
        }
        // Non-channel deletions arrive with key = 0 in TL_updateDeleteMessages
        return dialogId > 0 && Boolean.TRUE.equals(deletedCache.get(cacheKey(account, 0L, msgId)));
    }

    public static void saveEditHistory(int account, long dialogId, int msgId, String oldText) {
        if (!SyncGramConfig.isSaveEditHistoryEnabled() || oldText == null || oldText.isEmpty()) {
            return;
        }
        final SyncGramMessageStore store = getInstance();
        if (store == null) {
            return;
        }
        final long now = System.currentTimeMillis();
        dbExecutor.execute(() -> {
            try {
                SQLiteDatabase db = store.getWritableDatabase();
                ContentValues cv = new ContentValues();
                cv.put("account", account);
                cv.put("dialog_id", dialogId);
                cv.put("msg_id", msgId);
                cv.put("old_text", oldText);
                cv.put("edited_at", now);
                db.insert(TABLE_EDITS, null, cv);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    public static List<EditEntry> getEditHistory(int account, long dialogId, int msgId) {
        List<EditEntry> result = new ArrayList<>();
        final SyncGramMessageStore store = getInstance();
        if (store == null) {
            return result;
        }
        try {
            SQLiteDatabase db = store.getReadableDatabase();
            try (Cursor c = db.query(
                    TABLE_EDITS,
                    new String[]{"old_text", "edited_at"},
                    "account=? AND dialog_id=? AND msg_id=?",
                    new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(msgId)},
                    null, null, "edited_at ASC"
            )) {
                while (c.moveToNext()) {
                    result.add(new EditEntry(c.getString(0), c.getLong(1)));
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return result;
    }

    public static void clearAll() {
        deletedCache.clear();
        final SyncGramMessageStore store = getInstance();
        if (store == null) {
            return;
        }
        dbExecutor.execute(() -> {
            try {
                SQLiteDatabase db = store.getWritableDatabase();
                db.delete(TABLE_DELETED, null, null);
                db.delete(TABLE_EDITS, null, null);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }
}
