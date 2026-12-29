package app.hushgram.extension.instagram.direct;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class MessageArchive implements AutoCloseable {
    static final int MAX_ROWS = 1000;
    static final long MAX_BYTES = 512L << 20;
    final File folder;
    private final SQLiteDatabase db;

    static final class Row {
        String token, thread, message, sender = "", name = "", body = "", kind = "";
        String media = "none", mime = "";
        long captured, sent, removed, bytes;

        static Row of(String thread, String message, long now) {
            Row row = new Row();
            row.thread = thread;
            row.message = message;
            row.token = token(thread, message);
            row.captured = now;
            return row;
        }
    }

    MessageArchive(Context context, String account) {
        if (account == null || !account.matches("[0-9]{1,30}")) throw new IllegalArgumentException();
        folder = new File(context.getNoBackupFilesDir(), "dm-files-" + account);
        db = SQLiteDatabase.openOrCreateDatabase(new File(context.getNoBackupFilesDir(), "dm-archive-" + account + ".db"), null);
        try {
            try (Cursor setting = db.rawQuery("PRAGMA secure_delete=ON", null)) { setting.moveToFirst(); }
        db.execSQL("CREATE TABLE IF NOT EXISTS messages (token TEXT PRIMARY KEY, thread TEXT NOT NULL, message TEXT NOT NULL, "
                + "sender TEXT NOT NULL, name TEXT NOT NULL, body TEXT NOT NULL, kind TEXT NOT NULL, captured INTEGER NOT NULL, "
                + "sent INTEGER NOT NULL, removed INTEGER NOT NULL, media TEXT NOT NULL, mime TEXT NOT NULL, bytes INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS message_threads ON messages(thread,captured)");
        } catch (RuntimeException e) { db.close(); throw e; }
    }

    static String token(String thread, String message) {
        if (thread == null || thread.isEmpty() || thread.length() > 256 || message == null || message.isEmpty() || message.length() > 256)
            throw new IllegalArgumentException();
        return UUID.nameUUIDFromBytes((thread + "\u0000" + message).getBytes(StandardCharsets.UTF_8)).toString();
    }

    File mediaFile(String token) {
        if (token == null || !token.matches("[a-f0-9-]{36}")) throw new IllegalArgumentException();
        UUID.fromString(token);
        return new File(folder, token + ".media");
    }

    Row get(String token) {
        try (Cursor c = db.query("messages", null, "token=?", new String[]{token}, null, null, null)) {
            return c.moveToFirst() ? row(c) : null;
        }
    }

    void put(Row row) {
        Row old = get(row.token);
        if (old != null) {
            if (row.sender.isEmpty()) row.sender = old.sender;
            if (row.name.isEmpty()) row.name = old.name;
            if (row.body.isEmpty()) row.body = old.body;
            if (row.kind.isEmpty()) row.kind = old.kind;
            row.sent = row.sent > 0 ? row.sent : old.sent;
            row.captured = old.captured;
            row.removed = Math.max(row.removed, old.removed);
            row.media = old.media;
            row.mime = old.mime;
            row.bytes = old.bytes;
        }
        ContentValues v = new ContentValues();
        v.put("token", row.token);
        v.put("thread", row.thread);
        v.put("message", row.message);
        v.put("sender", row.sender);
        v.put("name", row.name);
        v.put("body", row.body);
        v.put("kind", row.kind);
        v.put("captured", row.captured);
        v.put("sent", row.sent);
        v.put("removed", row.removed);
        v.put("media", row.media);
        v.put("mime", row.mime);
        v.put("bytes", row.bytes);
        db.insertWithOnConflict("messages", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    void removed(String thread, String message, long now) {
        Row row = Row.of(thread, message, now);
        row.removed = now;
        put(row);
    }

    void media(String token, String state, String mime, long bytes) {
        ContentValues v = new ContentValues();
        v.put("media", state);
        v.put("mime", mime == null ? "" : mime);
        v.put("bytes", bytes);
        db.update("messages", v, "token=?", new String[]{token});
    }

    List<Row> list() {
        List<Row> rows = new ArrayList<>();
        try (Cursor c = db.query("messages", null, null, null, null, null, "captured DESC,token", String.valueOf(MAX_ROWS + 1))) {
            while (c.moveToNext()) rows.add(row(c));
        }
        return rows;
    }

    boolean remove(String token) {
        File file = mediaFile(token);
        if (file.exists() && !file.delete()) return false;
        return db.delete("messages", "token=?", new String[]{token}) > 0;
    }

    void prune() {
        long bytes = 0;
        int count = 0;
        List<String> discard = new ArrayList<>();
        try (Cursor c = db.query("messages", new String[]{"token", "bytes"}, null, null, null, null, "captured DESC,token")) {
            while (c.moveToNext()) {
                bytes += c.getLong(1);
                if (++count > MAX_ROWS || bytes > MAX_BYTES) discard.add(c.getString(0));
            }
        }
        for (String token : discard) remove(token);
    }

    void interrupted() {
        db.execSQL("UPDATE messages SET media='failed' WHERE media='pending'");
        File[] files = folder.listFiles();
        if (files != null) for (File file : files) {
            String name = file.getName();
            if (name.endsWith(".part") || (name.endsWith(".media") && get(name.substring(0, name.length() - 6)) == null)) file.delete();
        }
    }

    static void erase(Context context, String account) {
        try (MessageArchive archive = new MessageArchive(context, account)) {
            File[] files = archive.folder.listFiles();
            if (files != null) for (File file : files) if (!file.delete() && file.exists()) throw new IllegalStateException("File could not be erased");
            archive.db.delete("messages", null, null);
        }
    }

    private static Row row(Cursor c) {
        Row row = new Row();
        row.token = c.getString(c.getColumnIndexOrThrow("token"));
        row.thread = c.getString(c.getColumnIndexOrThrow("thread"));
        row.message = c.getString(c.getColumnIndexOrThrow("message"));
        row.sender = c.getString(c.getColumnIndexOrThrow("sender"));
        row.name = c.getString(c.getColumnIndexOrThrow("name"));
        row.body = c.getString(c.getColumnIndexOrThrow("body"));
        row.kind = c.getString(c.getColumnIndexOrThrow("kind"));
        row.captured = c.getLong(c.getColumnIndexOrThrow("captured"));
        row.sent = c.getLong(c.getColumnIndexOrThrow("sent"));
        row.removed = c.getLong(c.getColumnIndexOrThrow("removed"));
        row.media = c.getString(c.getColumnIndexOrThrow("media"));
        row.mime = c.getString(c.getColumnIndexOrThrow("mime"));
        row.bytes = c.getLong(c.getColumnIndexOrThrow("bytes"));
        return row;
    }

    public void close() { db.close(); }
}
