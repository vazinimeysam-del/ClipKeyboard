package com.custom.clipkeyboard;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class ClipboardDbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "clip_keyboard.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE_CLIPS = "clips";
    private static final String TABLE_META = "meta";
    private static final String META_LAST_NUMBER = "last_copy_number";

    private static ClipboardDbHelper instance;

    public static synchronized ClipboardDbHelper getInstance(Context context) {
        if (instance == null) {
            instance = new ClipboardDbHelper(context.getApplicationContext());
        }
        return instance;
    }

    private ClipboardDbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_CLIPS + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "copy_number INTEGER NOT NULL, " +
                "content TEXT NOT NULL, " +
                "pinned INTEGER NOT NULL DEFAULT 0, " +
                "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_copy_number ON " + TABLE_CLIPS + "(copy_number)");
        db.execSQL("CREATE TABLE " + TABLE_META + " (" +
                "key TEXT PRIMARY KEY, " +
                "value INTEGER NOT NULL)");
        ContentValues initMeta = new ContentValues();
        initMeta.put("key", META_LAST_NUMBER);
        initMeta.put("value", 0);
        db.insert(TABLE_META, null, initMeta);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    public synchronized int addClip(String content) {
        if (content == null || content.isEmpty()) {
            return -1;
        }
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            int nextNumber = getLastCopyNumberInternal(db) + 1;
            ContentValues metaValues = new ContentValues();
            metaValues.put("key", META_LAST_NUMBER);
            metaValues.put("value", nextNumber);
            db.insertWithOnConflict(TABLE_META, null, metaValues, SQLiteDatabase.CONFLICT_REPLACE);

            ContentValues values = new ContentValues();
            values.put("copy_number", nextNumber);
            values.put("content", content);
            values.put("pinned", 0);
            values.put("created_at", System.currentTimeMillis());
            db.insert(TABLE_CLIPS, null, values);
            db.setTransactionSuccessful();
            return nextNumber;
        } finally {
            db.endTransaction();
        }
    }

    private int getLastCopyNumberInternal(SQLiteDatabase db) {
        int last = 0;
        Cursor cursor = db.rawQuery("SELECT value FROM " + TABLE_META + " WHERE key = ?", new String[]{META_LAST_NUMBER});
        try {
            if (cursor.moveToFirst()) {
                last = cursor.getInt(0);
            }
        } finally {
            cursor.close();
        }
        return last;
    }

    public synchronized List<ClipboardItem> getAllClips(boolean newestFirst, String searchQuery) {
        List<ClipboardItem> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String order = newestFirst ? "pinned DESC, copy_number DESC" : "pinned DESC, copy_number ASC";
        Cursor cursor;
        if (searchQuery != null && !searchQuery.trim().isEmpty()) {
            String like = "%" + searchQuery.trim() + "%";
            cursor = db.query(TABLE_CLIPS, null, "content LIKE ?", new String[]{like}, null, null, order);
        } else {
            cursor = db.query(TABLE_CLIPS, null, null, null, null, null, order);
        }
        try {
            int idxId = cursor.getColumnIndexOrThrow("id");
            int idxNum = cursor.getColumnIndexOrThrow("copy_number");
            int idxContent = cursor.getColumnIndexOrThrow("content");
            int idxPinned = cursor.getColumnIndexOrThrow("pinned");
            int idxCreated = cursor.getColumnIndexOrThrow("created_at");
            while (cursor.moveToNext()) {
                list.add(new ClipboardItem(
                        cursor.getLong(idxId),
                        cursor.getInt(idxNum),
                        cursor.getString(idxContent),
                        cursor.getInt(idxPinned) == 1,
                        cursor.getLong(idxCreated)
                ));
            }
        } finally {
            cursor.close();
        }
        return list;
    }

    public synchronized void togglePin(long id, boolean currentlyPinned) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("pinned", currentlyPinned ? 0 : 1);
        db.update(TABLE_CLIPS, values, "id = ?", new String[]{String.valueOf(id)});
    }

    public synchronized void deleteClip(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_CLIPS, "id = ?", new String[]{String.valueOf(id)});
        resetCounterIfEmptyInternal(db);
    }

    public synchronized void clearUnpinned() {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_CLIPS, "pinned = 0", null);
        resetCounterIfEmptyInternal(db);
    }

    private void resetCounterIfEmptyInternal(SQLiteDatabase db) {
        Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_CLIPS, null);
        try {
            if (cursor.moveToFirst() && cursor.getInt(0) == 0) {
                ContentValues metaValues = new ContentValues();
                metaValues.put("key", META_LAST_NUMBER);
                metaValues.put("value", 0);
                db.insertWithOnConflict(TABLE_META, null, metaValues, SQLiteDatabase.CONFLICT_REPLACE);
            }
        } finally {
            cursor.close();
        }
    }

    public synchronized int getTotalCount() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_CLIPS, null);
        try {
            if (cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        } finally {
            cursor.close();
        }
        return 0;
    }

    public static String toPersianDigits(String input) {
        if (input == null) {
            return "";
        }
        char[] persian = {'۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹'};
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c >= '0' && c <= '9') {
                sb.append(persian[c - '0']);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
