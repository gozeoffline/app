package core.goze;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ModelDownloadTest {
    @Test
    public void everyDownloadIsAKnownOfficialFile() {
        for (String kind : new String[] {ModelStore.TRANSLATION, ModelStore.CHAT}) {
            ModelDownload d = ModelDownload.of(kind);
            assertEquals(kind, ModelStore.knownKind(d.sha256));
            assertTrue(d.address, d.address.startsWith("https://huggingface.co/" + d.repository + "/resolve/"));
            assertTrue(d.address, d.address.endsWith("/" + d.name));
            assertTrue(d.size > 1_000_000_000L);
        }
        assertNull(ModelDownload.of("other"));
    }

    @Test
    public void onlyHuggingFaceHosts() {
        assertTrue(ModelDownload.allowedHost("huggingface.co"));
        assertTrue(ModelDownload.allowedHost("cdn-lfs.HuggingFace.co"));
        assertTrue(ModelDownload.allowedHost("us.aws.cdn.hf.co"));
        assertFalse(ModelDownload.allowedHost(null));
        assertFalse(ModelDownload.allowedHost(""));
        assertFalse(ModelDownload.allowedHost("evilhuggingface.co"));
        assertFalse(ModelDownload.allowedHost("huggingface.co.example.com"));
        assertFalse(ModelDownload.allowedHost("hf.co.example.com"));
    }

    @Test
    public void rangeMustContinueTheFile() {
        assertTrue(ModelDownload.continues("bytes 1000-1009/1348432160", 1000, 1348432160L));
        assertTrue(ModelDownload.continues(" bytes 0-99/100 ", 0, 100));
        assertFalse(ModelDownload.continues(null, 0, 100));
        assertFalse(ModelDownload.continues("bytes 10000-10009/1348432160", 1000, 1348432160L));
        assertFalse(ModelDownload.continues("bytes 1000-1009/999", 1000, 1348432160L));
        assertFalse(ModelDownload.continues("bytes */1348432160", 1000, 1348432160L));
    }
}
