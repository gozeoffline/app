package core.goze;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;

public class ModelStoreTest {
    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void digestAndUnknownFile() throws Exception {
        File f = folder.newFile("a.gguf");
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write("abc".getBytes("US-ASCII"));
        }
        String sha = ModelStore.digest(f);
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha);
        assertNull("an unknown file is not accepted", ModelStore.knownKind(sha));
    }

    @Test
    public void knownModelKinds() {
        assertEquals("chat", ModelStore.knownKind("8e30dff3ac4c8434c49a7036fa15564bdbb6044e42bf04550bf1a096ad7e6a52"));
        assertEquals("gemma-4-E2B-it-Q4_0.gguf",
                ModelStore.knownName("8E30DFF3AC4C8434C49A7036FA15564BDBB6044E42BF04550BF1A096AD7E6A52"));
    }

    @Test
    public void aModelOfTheOtherKindIsRecognized() {
        String chat = "8e30dff3ac4c8434c49a7036fa15564bdbb6044e42bf04550bf1a096ad7e6a52";
        String translation = "03e246991a57d31fe01ac203331e032eabd327ffd0098e570411b811f6119af8";
        assertTrue(ModelStore.isOtherKind(translation, ModelStore.CHAT));
        assertTrue(ModelStore.isOtherKind(chat, ModelStore.TRANSLATION));
        assertFalse(ModelStore.isOtherKind(chat, ModelStore.CHAT));
        assertFalse("an unknown file may be of any kind", ModelStore.isOtherKind("00", ModelStore.CHAT));
        assertEquals("Q4_K_M is no longer offered", null,
                ModelStore.knownKind("bae6e591103654ff43ef0de7d1492f6e6df1f955505f6bb2cc52e86fc399a942"));
    }
}
