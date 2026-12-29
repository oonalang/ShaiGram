package app.hushgram.extension.instagram.direct;

import static org.junit.Assert.*;
import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class MessageArchiveTest {
    private Context context;
    private MessageArchive archive;

    @Before public void setup() {
        context = RuntimeEnvironment.getApplication();
        MessageArchive.erase(context, "101");
        MessageArchive.erase(context, "202");
        archive = new MessageArchive(context, "101");
    }

    @After public void close() { if (archive != null) archive.close(); }

    private static MessageArchive.Row text(String thread, String message, String body, long time) {
        MessageArchive.Row row = MessageArchive.Row.of(thread, message, time);
        row.body = body;
        row.sender = "303";
        row.name = "@test_sender";
        row.kind = "TEXT";
        row.sent = time - 1;
        return row;
    }

    @Test public void removalRetainsTextSenderAndOriginalTime() {
        MessageArchive.Row row = text("11", "55", "Keep the original", 100);
        archive.put(row);
        archive.removed("11", "55", 200);
        MessageArchive.Row stored = archive.get(row.token);
        assertEquals("Keep the original", stored.body);
        assertEquals("@test_sender", stored.name);
        assertEquals("303", stored.sender);
        assertEquals(100, stored.captured);
        assertEquals(99, stored.sent);
        assertEquals(200, stored.removed);
    }

    @Test public void laterUpdateCannotUndoADeletion() {
        archive.put(text("11", "55", "original", 100));
        archive.removed("11", "55", 200);
        archive.put(text("11", "55", "", 300));
        MessageArchive.Row stored = archive.list().get(0);
        assertEquals("original", stored.body);
        assertEquals(200, stored.removed);
    }

    @Test public void deletionBeforeDeliveryKeepsUnknownStatusUntilContentArrives() {
        archive.removed("11", "55", 200);
        assertTrue(archive.list().get(0).body.isEmpty());
        archive.put(text("11", "55", "late delivery", 250));
        MessageArchive.Row stored = archive.list().get(0);
        assertEquals("late delivery", stored.body);
        assertEquals(200, stored.removed);
    }

    @Test public void sameMessageIdInOtherThreadsAndAccountsStaysSeparate() {
        archive.put(text("11", "55", "one", 100));
        archive.put(text("22", "55", "two", 101));
        try (MessageArchive other = new MessageArchive(context, "202")) {
            other.put(text("11", "55", "other account", 102));
            archive.removed("11", "55", 200);
            assertEquals(0, other.list().get(0).removed);
            assertEquals("other account", other.list().get(0).body);
        }
        assertEquals(2, archive.list().size());
        assertEquals(0, archive.get(MessageArchive.token("22", "55")).removed);
    }

    @Test public void duplicateUpdateKeepsTheAttachmentAndSingleRow() {
        MessageArchive.Row row = text("11", "55", "photo", 100);
        archive.put(row);
        archive.media(row.token, "saved", "image/jpeg", 13);
        archive.put(text("11", "55", "photo", 200));
        assertEquals(1, archive.list().size());
        MessageArchive.Row stored = archive.get(row.token);
        assertEquals("saved", stored.media);
        assertEquals("image/jpeg", stored.mime);
        assertEquals(13, stored.bytes);
    }

    @Test public void pruningDropsTheOldestRowsAtTheRecordLimit() {
        for (int i = 0; i < MessageArchive.MAX_ROWS + 3; i++) archive.put(text("11", "m" + i, "body", i + 1));
        archive.prune();
        assertEquals(MessageArchive.MAX_ROWS, archive.list().size());
        assertNull(archive.get(MessageArchive.token("11", "m0")));
        assertNotNull(archive.get(MessageArchive.token("11", "m1002")));
    }

    @Test public void byteLimitRemovesOldAttachmentAndItsEntry() throws Exception {
        MessageArchive.Row old = text("11", "old", "", 1), recent = text("11", "new", "", 2);
        archive.put(old);
        archive.put(recent);
        archive.folder.mkdirs();
        File oldFile = archive.mediaFile(old.token);
        assertTrue(oldFile.createNewFile());
        archive.media(old.token, "saved", "video/mp4", MessageArchive.MAX_BYTES);
        archive.media(recent.token, "saved", "video/mp4", 1);
        archive.prune();
        assertFalse(oldFile.exists());
        assertNull(archive.get(old.token));
        assertNotNull(archive.get(recent.token));
    }

    @Test public void interruptedDownloadsAreVisibleAsFailedAndPartialsAreRemoved() throws Exception {
        MessageArchive.Row row = text("11", "55", "", 1);
        archive.put(row);
        archive.media(row.token, "pending", "", 0);
        archive.folder.mkdirs();
        File part = new File(archive.folder, "interrupted.part");
        assertTrue(part.createNewFile());
        archive.interrupted();
        assertEquals("failed", archive.get(row.token).media);
        assertFalse(part.exists());
    }

    @Test public void erasingRemovesOriginalMediaAndMetadata() throws Exception {
        MessageArchive.Row row = text("11", "55", "body", 1);
        archive.put(row);
        archive.folder.mkdirs();
        File file = archive.mediaFile(row.token);
        try (FileOutputStream out = new FileOutputStream(file)) { out.write(new byte[]{1, 2, 3}); }
        MessageArchive.erase(context, "101");
        assertFalse(file.exists());
        assertTrue(archive.list().isEmpty());
    }

    @Test public void fileNamesCannotEscapeTheAccountFolder() {
        assertThrows(IllegalArgumentException.class, () -> archive.mediaFile("../../outside"));
        assertThrows(IllegalArgumentException.class, () -> new MessageArchive(context, "../202"));
        assertNotEquals(MessageArchive.token("a", "bc"), MessageArchive.token("ab", "c"));
    }
}
