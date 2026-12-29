package app.hushgram.extension.instagram.direct;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import app.hushgram.extension.instagram.download.StoredDmMedia;
import app.hushgram.extension.shared.Utils;
import app.hushgram.extension.shared.settings.HushgramPause;
import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class MessageStorage {
    private static final ExecutorService io = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(256), new ThreadPoolExecutor.AbortPolicy());
    private static final ExecutorService media = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(48), new ThreadPoolExecutor.AbortPolicy());
    private static final Set<String> initialized = new HashSet<>();
    private MessageStorage() {}

    public static boolean available() { return false; }

    static SharedPreferences preferences() {
        return Utils.getContext().getSharedPreferences("shaigram_message_storage", Context.MODE_PRIVATE);
    }

    static boolean enabled(String account) { return preferences().getBoolean("enabled:" + account, false); }
    static long epoch(String account) { return preferences().getLong("epoch:" + account, 0); }

    private static boolean current(String account, long epoch) {
        return Utils.settingsReady() && enabled(account) && epoch == epoch(account);
    }

    private static boolean live(String account, long epoch) {
        return current(account, epoch) && !HushgramPause.isPaused();
    }

    static boolean visible(String account, String thread) {
        return account != null && account.equals(ChatAccounts.active()) && !MessagesLock.messagesLocked()
                && !ChatLocks.listed(account, thread) && !HiddenChats.savedListed(account, thread);
    }

    static void notice(String text) {
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(Utils.getContext(), text, Toast.LENGTH_SHORT).show());
    }

    private static void failed(String account) {
        preferences().edit().putLong("failed:" + account, System.currentTimeMillis()).apply();
    }

    static void queue(Runnable task) {
        try { io.execute(task); }
        catch (RejectedExecutionException full) { notice("Message storage is busy. Try again shortly."); }
    }

    static MessageArchive open(String account) {
        MessageArchive archive = new MessageArchive(Utils.getContext(), account);
        if (initialized.add(account)) {
            try { archive.interrupted(); }
            catch (RuntimeException e) { initialized.remove(account); archive.close(); throw e; }
        }
        return archive;
    }

    private static Object field(Object object, String name) throws ReflectiveOperationException {
        return object == null ? null : object.getClass().getField(name).get(object);
    }

    private static String account(Object observer) throws ReflectiveOperationException {
        Object session = field(observer, "A00");
        if (session == null || !session.getClass().getName().equals("com.instagram.common.session.UserSession")) return null;
        String account = (String)field(session, "userId");
        return account != null && account.matches("[0-9]{1,30}") ? account : null;
    }

    private static String thread(Object key) throws ReflectiveOperationException {
        if (key == null || !key.getClass().getName().equals("com.instagram.model.direct.DirectThreadKey")) return null;
        String id = (String)field(key, "A00");
        return id == null || id.isEmpty() || id.length() > 256 ? null : id;
    }

    private static String bounded(String text, int length) {
        return text == null ? "" : text.substring(0, Math.min(length, text.length()));
    }

    private static String name(Object thread, String sender) {
        try {
            Object user = thread == null ? null : thread.getClass().getMethod("Dtv", String.class).invoke(thread, sender);
            String name = (String)field(field(user, "A08"), "A7R");
            return name != null && name.matches("[a-zA-Z0-9._]{1,30}") ? "@" + name : "";
        } catch (ReflectiveOperationException | RuntimeException ignored) { return ""; }
    }

    public static void received(Object observer, Object message, Object summary, Object key) {
        capture(observer, message, summary, key, false);
    }

    public static void removed(Object observer, Object message, Object key) {
        capture(observer, message, null, key, true);
    }

    private static void capture(Object observer, Object message, Object summary, Object key, boolean removed) {
        try {
            if (!Utils.settingsReady() || HushgramPause.isPaused()) return;
            String account = account(observer), thread = thread(key);
            if (account == null || thread == null || !enabled(account) || !ChatMessages.isMessage(message)) return;
            if (ChatLocks.listed(account, thread) || HiddenChats.savedListed(account, thread)) return;
            String id = ChatMessages.id(message);
            if (id == null || id.isEmpty() || id.length() > 256) return;
            long epoch = epoch(account);
            MessageArchive.Row row = MessageArchive.Row.of(thread, id, System.currentTimeMillis());
            row.sender = bounded(ChatMessages.sender(message), 64);
            row.name = row.sender.equals(account) ? "You" : name(summary, row.sender);
            row.body = bounded(ChatMessages.text(message), 8192);
            row.kind = bounded(ChatMessages.kind(message), 64);
            row.sent = ChatHistory.millis(ChatMessages.time(message));
            row.removed = removed ? row.captured : 0;
            StoredDmMedia.Source source = StoredDmMedia.read(message);
            try { io.execute(() -> persist(account, epoch, row, source)); }
            catch (RejectedExecutionException full) { failed(account); }
        } catch (Throwable ignored) {}
    }

    public static void removedId(Object observer, Object key, Object timestamp, String id) {
        try {
            if (!Utils.settingsReady() || HushgramPause.isPaused()) return;
            String account = account(observer), thread = thread(key);
            if (account == null || thread == null || !enabled(account) || id == null || id.isEmpty() || id.length() > 256) return;
            if (ChatLocks.listed(account, thread) || HiddenChats.savedListed(account, thread)) return;
            long epoch = epoch(account), now = System.currentTimeMillis();
            io.execute(() -> {
                if (!live(account, epoch)) return;
                try (MessageArchive archive = open(account)) {
                    archive.removed(thread, id, now);
                    archive.prune();
                } catch (Exception e) { failed(account); }
            });
        } catch (Throwable ignored) {}
    }

    private static void persist(String account, long epoch, MessageArchive.Row row, StoredDmMedia.Source source) {
        if (!live(account, epoch)) return;
        try (MessageArchive archive = open(account)) {
            archive.put(row);
            if (source != null && !row.media.equals("saved") && !row.media.equals("pending")) {
                archive.media(row.token, "pending", "", 0);
                File into = archive.mediaFile(row.token);
                try { media.execute(() -> download(account, epoch, row.token, source, into)); }
                catch (RejectedExecutionException full) {
                    archive.media(row.token, "failed", "", 0);
                    failed(account);
                }
            } else if (source == null && row.media.equals("none") && !row.kind.isEmpty()
                    && !row.kind.equals("TEXT") && !row.kind.equals("LIKE")) {
                archive.media(row.token, "unavailable", "", 0);
            }
            archive.prune();
        } catch (Exception e) { failed(account); }
    }

    private static void download(String account, long epoch, String token, StoredDmMedia.Source source, File into) {
        File tmp = null;
        try {
            if (!live(account, epoch)) { interrupted(account, epoch, token); return; }
            File folder = into.getParentFile();
            if (!folder.isDirectory() && !folder.mkdirs()) throw new java.io.IOException();
            tmp = File.createTempFile(token, ".part", folder);
            String mime = StoredDmMedia.fetch(Utils.getContext(), source, tmp, () -> !live(account, epoch));
            File completed = tmp;
            io.execute(() -> {
                try {
                    if (!current(account, epoch)) return;
                    try (MessageArchive archive = open(account)) {
                        if (archive.get(token) == null) return;
                        if (HushgramPause.isPaused()) { archive.media(token, "failed", "", 0); return; }
                        if (mime != null && completed.isFile() && completed.renameTo(into)) {
                            archive.media(token, "saved", mime, into.length());
                            archive.prune();
                        } else {
                            archive.media(token, "failed", "", 0);
                            failed(account);
                        }
                    }
                } catch (Exception e) { failed(account); }
                finally { completed.delete(); }
            });
            tmp = null;
        } catch (Exception e) {
            interrupted(account, epoch, token);
        } finally { if (tmp != null) tmp.delete(); }
    }

    private static void interrupted(String account, long epoch, String token) {
        queue(() -> {
            if (!current(account, epoch)) return;
            try (MessageArchive archive = open(account)) { archive.media(token, "failed", "", 0); }
            catch (Exception ignored) {}
            failed(account);
        });
    }

    public static void show(Activity activity) { show(activity, null); }

    static void show(Activity activity, String thread) {
        if (activity == null || activity.isFinishing()) return;
        MessagesLock.confirmChatsThen(activity, () -> MessageStorageScreen.show(activity, thread));
    }
}
