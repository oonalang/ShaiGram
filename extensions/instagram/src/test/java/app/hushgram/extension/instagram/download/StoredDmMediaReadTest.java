package app.hushgram.extension.instagram.download;

import static org.junit.Assert.*;
import com.instagram.model.direct.gifs.DirectAnimatedMedia;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class StoredDmMediaReadTest {
    public static final class Message {
        public DirectAnimatedMedia A0b;
        public DirectAnimatedMedia.Packed A0c;
    }

    @Test public void directGifRepresentationKeepsItsOriginalAddress() {
        Message message = new Message();
        message.A0b = new DirectAnimatedMedia("https://media.tenor.com/a.gif");
        StoredDmMedia.Source source = StoredDmMedia.read(message);
        assertNotNull(source);
        assertEquals("https://media.tenor.com/a.gif", source.url);
        assertEquals(Downloader.Kind.IMAGE, source.kind);
        assertTrue(source.provider);
    }

    @Test public void packedGifRepresentationUsesTheNativeConverter() {
        Message message = new Message();
        message.A0c = new DirectAnimatedMedia.Packed("https://media2.giphy.com/a.gif");
        StoredDmMedia.Source source = StoredDmMedia.read(message);
        assertNotNull(source);
        assertEquals("https://media2.giphy.com/a.gif", source.url);
        assertEquals(Downloader.Kind.IMAGE, source.kind);
    }

    @Test public void gifDeliveredAsMp4UsesVideoValidation() {
        Message message = new Message();
        message.A0c = new DirectAnimatedMedia.Packed("https://media.giphy.com/a.MP4?format=mp4");
        StoredDmMedia.Source source = StoredDmMedia.read(message);
        assertNotNull(source);
        assertEquals(Downloader.Kind.VIDEO, source.kind);
    }
}
