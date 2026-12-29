package app.hushgram.extension.instagram.download;

import static org.junit.Assert.*;
import java.net.InetAddress;
import java.net.URL;
import org.junit.Test;

public class MessageProviderPolicyTest {
    private static MediaUrlPolicy publicHost() {
        return new MediaUrlPolicy(host -> new InetAddress[]{InetAddress.getByName("157.240.22.19")});
    }

    @Test public void providersAreLimitedToMessageArchiveRequests() throws Exception {
        for (String host : new String[]{"media.tenor.com", "c.tenor.com", "media.giphy.com", "media2.giphy.com"}) {
            URL url = new URL("https://" + host + "/media.gif");
            assertNotNull(publicHost().refusal(url));
            assertNull(publicHost().withMessageProviders().refusal(url));
        }
    }

    @Test public void providerLookalikesAndOtherHostsAreRejected() throws Exception {
        for (String host : new String[]{"media.tenor.com.example.org", "other.giphy.com", "giphy.com", "example.org", "127.0.0.1"})
            assertNotNull(publicHost().withMessageProviders().refusal(new URL("https://" + host + "/media.gif")));
        assertNotNull(publicHost().withMessageProviders().refusal(new URL("http://media.tenor.com/a.gif")));
        assertNotNull(publicHost().withMessageProviders().refusal(new URL("https://media.tenor.com:8443/a.gif")));
    }

    @Test public void providerDnsAndRedirectChecksRemainActive() throws Exception {
        MediaUrlPolicy local = new MediaUrlPolicy(host -> new InetAddress[]{InetAddress.getByName("127.0.0.1")});
        assertNotNull(local.withMessageProviders().refusal(new URL("https://media.tenor.com/a.gif")));
        assertNotNull(publicHost().withMessageProviders().refusal(new URL("https://media.tenor.com@other.example/a.gif")));
        assertNull(publicHost().withMessageProviders().refusal(new URL("https://scontent.cdninstagram.com/a.jpg")));
    }
}
