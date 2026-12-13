package core.goze.theme;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * A small QR encoder (ISO/IEC 18004): byte mode, error correction level M, versions 1–10 (at most 213 bytes). No
 * external library and no dependency on Android. Drawing: {@link Ui#qr}.
 */
public final class QrCode {
    /** Number of modules per side (without the quiet zone). */
    public final int size;
    public final int version;
    private final boolean[][] modules; // [y][x], true = dark
    private final boolean[][] reserved; // is it a fixed pattern (finder, alignment, format)

    private static final int[] ECC = {-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26};
    private static final int[] BLOCKS = {-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5};
    private static final int FORMAT_M = 0; // level M in the format bits

    public boolean isDark(int x, int y) {
        return modules[y][x];
    }

    /** Encodes with the smallest version that fits; IllegalArgumentException if none does. */
    public static QrCode encode(String text) {
        return encode(text, -1);
    }

    /** mask −1: the mask with the lowest penalty is chosen; 0–7: that mask (for tests). */
    public static QrCode encode(String text, int mask) {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        for (int s = 1; s <= 10; s++) {
            int bit = 4 + (s < 10 ? 8 : 16) + data.length * 8;
            if (bit <= dataCodewords(s) * 8) return new QrCode(s, data, mask);
        }
        throw new IllegalArgumentException("text too long for QR: " + data.length + " bytes");
    }

    private QrCode(int s, byte[] data, int mask) {
        version = s;
        size = s * 4 + 17;
        modules = new boolean[size][size];
        reserved = new boolean[size][size];
        fixedPatterns();
        placeCodewords(addErrorCorrection(makeDataCodewords(data)));
        if (mask < 0) {
            int atLeast = Integer.MAX_VALUE;
            for (int m = 0; m < 8; m++) {
                applyMask(m);
                formatBits(m);
                int c = penalty();
                if (c < atLeast) {
                    atLeast = c;
                    mask = m;
                }
                applyMask(m); // XOR: undoes it
            }
        }
        applyMask(mask);
        formatBits(mask);
    }

    // ---------------------------------------------------------------- data

    private static int rawModules(int s) {
        int n = (16 * s + 128) * s + 64;
        if (s >= 2) {
            int h = s / 7 + 2;
            n -= (25 * h - 10) * h - 55;
            if (s >= 7) n -= 36;
        }
        return n;
    }

    private static int dataCodewords(int s) {
        return rawModules(s) / 8 - ECC[s] * BLOCKS[s];
    }

    private byte[] makeDataCodewords(byte[] data) {
        int capacity = dataCodewords(version);
        byte[] b = new byte[capacity];
        int[] position = {0};
        appendBits(b, position, 0x4, 4); // byte mode
        appendBits(b, position, data.length, version < 10 ? 8 : 16);
        for (byte x : data) appendBits(b, position, x & 0xFF, 8);
        appendBits(b, position, 0, Math.min(4, capacity * 8 - position[0])); // terminator
        position[0] = (position[0] + 7) / 8 * 8;
        for (int i = position[0] / 8, d = 0; i < capacity; i++, d ^= 1) b[i] = (byte) (d == 0 ? 0xEC : 0x11);
        return b;
    }

    private static void appendBits(byte[] b, int[] position, int value, int length) {
        for (int i = length - 1; i >= 0; i--, position[0]++) {
            if (((value >>> i) & 1) != 0) b[position[0] >>> 3] |= (byte) (0x80 >>> (position[0] & 7));
        }
    }

    /** Splits into blocks, adds Reed–Solomon to each block and interleaves them column by column. */
    private byte[] addErrorCorrection(byte[] data) {
        int blocks = BLOCKS[version];
        int extraLength = ECC[version];
        int raw = rawModules(version) / 8;
        int shortBlock = blocks - raw % blocks;
        int shortLength = raw / blocks;
        byte[] divisor = rsDivisor(extraLength);
        byte[][] b = new byte[blocks][];
        for (int i = 0, k = 0; i < blocks; i++) {
            int n = shortLength - extraLength + (i < shortBlock ? 0 : 1);
            byte[] part = Arrays.copyOfRange(data, k, k + n);
            k += n;
            byte[] block = Arrays.copyOf(part, shortLength + 1);
            byte[] extra = rsRemainder(part, divisor);
            System.arraycopy(extra, 0, block, block.length - extraLength, extra.length);
            b[i] = block;
        }
        byte[] result = new byte[raw];
        for (int i = 0, k = 0; i < b[0].length; i++) {
            for (int j = 0; j < blocks; j++) {
                // the place left empty in short blocks is skipped
                if (i != shortLength - extraLength || j >= shortBlock) result[k++] = b[j][i];
            }
        }
        return result;
    }

    private static byte[] rsDivisor(int degree) {
        byte[] r = new byte[degree];
        r[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < degree; j++) {
                r[j] = (byte) multiply(r[j] & 0xFF, root);
                if (j + 1 < degree) r[j] ^= r[j + 1];
            }
            root = multiply(root, 0x02);
        }
        return r;
    }

    private static byte[] rsRemainder(byte[] data, byte[] divisor) {
        byte[] r = new byte[divisor.length];
        for (byte x : data) {
            int factor = (x ^ r[0]) & 0xFF;
            System.arraycopy(r, 1, r, 0, r.length - 1);
            r[r.length - 1] = 0;
            for (int i = 0; i < r.length; i++) r[i] ^= (byte) multiply(divisor[i] & 0xFF, factor);
        }
        return r;
    }

    /** Multiplication in GF(2^8), reduction polynomial 0x11D. */
    private static int multiply(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }

    // ---------------------------------------------------------------- placement

    private void set(int x, int y, boolean isDark) {
        modules[y][x] = isDark;
        reserved[y][x] = true;
    }

    private void fixedPatterns() {
        for (int i = 0; i < size; i++) {
            set(6, i, i % 2 == 0);
            set(i, 6, i % 2 == 0);
        }
        finder(3, 3);
        finder(size - 4, 3);
        finder(3, size - 4);
        int[] h = alignmentPositions();
        for (int i = 0; i < h.length; i++) {
            for (int j = 0; j < h.length; j++) {
                boolean corners = (i == 0 && j == 0) || (i == 0 && j == h.length - 1)
                        || (i == h.length - 1 && j == 0);
                if (!corners) alignment(h[i], h[j]);
            }
        }
        formatBits(0); // reserves the place; the real value is written after masking
        versionBits();
    }

    private void finder(int x, int y) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int u = Math.max(Math.abs(dx), Math.abs(dy));
                int xx = x + dx, yy = y + dy;
                if (xx >= 0 && xx < size && yy >= 0 && yy < size) set(xx, yy, u != 2 && u != 4);
            }
        }
    }

    private void alignment(int x, int y) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) set(x + dx, y + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
        }
    }

    private int[] alignmentPositions() {
        if (version == 1) return new int[0];
        int n = version / 7 + 2;
        int step = (version * 4 + n * 2 + 1) / (n * 2 - 2) * 2;
        int[] r = new int[n];
        r[0] = 6;
        for (int i = n - 1, k = size - 7; i >= 1; i--, k -= step) r[i] = k;
        return r;
    }

    private void formatBits(int mask) {
        int data = FORMAT_M << 3 | mask;
        int remainder = data;
        for (int i = 0; i < 10; i++) remainder = (remainder << 1) ^ ((remainder >>> 9) * 0x537);
        int b = (data << 10 | remainder) ^ 0x5412;
        for (int i = 0; i <= 5; i++) set(8, i, bit(b, i));
        set(8, 7, bit(b, 6));
        set(8, 8, bit(b, 7));
        set(7, 8, bit(b, 8));
        for (int i = 9; i < 15; i++) set(14 - i, 8, bit(b, i));
        for (int i = 0; i < 8; i++) set(size - 1 - i, 8, bit(b, i));
        for (int i = 8; i < 15; i++) set(8, size - 15 + i, bit(b, i));
        set(8, size - 8, true); // this module is always dark
    }

    private void versionBits() {
        if (version < 7) return;
        int remainder = version;
        for (int i = 0; i < 12; i++) remainder = (remainder << 1) ^ ((remainder >>> 11) * 0x1F25);
        int b = version << 12 | remainder;
        for (int i = 0; i < 18; i++) {
            boolean k = bit(b, i);
            int a = size - 11 + i % 3, c = i / 3;
            set(a, c, k);
            set(c, a, k);
        }
    }

    private static boolean bit(int x, int i) {
        return ((x >>> i) & 1) != 0;
    }

    /** Two columns at a time from right to left, zigzag up and down; column 6 (timing) is skipped. */
    private void placeCodewords(byte[] v) {
        int i = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            boolean up = ((right + 1) & 2) == 0;
            for (int d = 0; d < size; d++) {
                int y = up ? size - 1 - d : d;
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    if (!reserved[y][x] && i < v.length * 8) {
                        modules[y][x] = bit(v[i >>> 3], 7 - (i & 7));
                        i++;
                    }
                }
            }
        }
    }

    private void applyMask(int m) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (reserved[y][x]) continue;
                boolean t;
                switch (m) {
                    case 0: t = (x + y) % 2 == 0; break;
                    case 1: t = y % 2 == 0; break;
                    case 2: t = x % 3 == 0; break;
                    case 3: t = (x + y) % 3 == 0; break;
                    case 4: t = (x / 3 + y / 2) % 2 == 0; break;
                    case 5: t = x * y % 2 + x * y % 3 == 0; break;
                    case 6: t = (x * y % 2 + x * y % 3) % 2 == 0; break;
                    default: t = ((x + y) % 2 + x * y % 3) % 2 == 0; break;
                }
                if (t) modules[y][x] = !modules[y][x];
            }
        }
    }

    /**
     * The four penalty rules of the standard: long runs, 2×2 blocks, patterns that look like a finder, share of dark
     * modules.
     */
    private int penalty() {
        int c = 0;
        for (int direction = 0; direction < 2; direction++) {
            for (int a = 0; a < size; a++) {
                int array = 1;
                for (int b = 1; b < size; b++) {
                    if (m(direction, a, b) == m(direction, a, b - 1)) {
                        array++;
                        if (array == 5) c += 3;
                        else if (array > 5) c++;
                    } else {
                        array = 1;
                    }
                }
                for (int b = -4; b < size; b++) {
                    if (pattern(direction, a, b, true)) c += 40;
                    if (pattern(direction, a, b, false)) c += 40;
                }
            }
        }
        int isDark = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (modules[y][x]) isDark++;
                if (x > 0 && y > 0) {
                    boolean k = modules[y][x];
                    if (k == modules[y - 1][x] && k == modules[y][x - 1] && k == modules[y - 1][x - 1]) c += 3;
                }
            }
        }
        int total = size * size;
        int k = (Math.abs(isDark * 20 - total * 10) + total - 1) / total - 1;
        return c + Math.max(0, k) * 10;
    }

    private static final boolean[] FINDER = {true, false, true, true, true, false, true};

    /** Are the 11 modules from b on "0000 1011101" (inFront) or "1011101 0000"? Outside the symbol counts as light. */
    private boolean pattern(int direction, int a, int b, boolean inFront) {
        for (int i = 0; i < 11; i++) {
            boolean expected = inFront ? (i >= 4 && FINDER[i - 4]) : (i < 7 && FINDER[i]);
            int k = b + i;
            boolean real = k >= 0 && k < size && m(direction, a, k);
            if (real != expected) return false;
        }
        return true;
    }

    private boolean m(int direction, int a, int b) {
        return direction == 0 ? modules[a][b] : modules[b][a];
    }
}
