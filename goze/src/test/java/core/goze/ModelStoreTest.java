package core.goze;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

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
}
