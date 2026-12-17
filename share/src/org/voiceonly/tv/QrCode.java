package org.voiceonly.tv;

import android.graphics.Bitmap;

import java.nio.charset.StandardCharsets;

/**
 * Compact zero-dependency pure-Java QR Code encoder (ISO/IEC 18004, Byte mode, EC Level M, Versions 1..6)
 * for generating crisp TV-scannable Phone QR Pairing codes (capacity up to 106 UTF-8 bytes).
 */
final class QrCode {
    final int size;
    private final boolean[][] modules;
    private final boolean[][] isFunction;

    // Version 1..6 parameters for EC Level M: {totalCodewords, ecCodewordsPerBlock, numBlocks}
    private static final int[][] VER_M = {
        null,
        {26, 10, 1},  // V1: 21x21, 16 data bytes (14 payload)
        {44, 16, 1},  // V2: 25x25, 28 data bytes (26 payload)
        {70, 26, 1},  // V3: 29x29, 44 data bytes (42 payload)
        {100, 18, 2}, // V4: 33x33, 64 data bytes (62 payload)
        {134, 24, 2}, // V5: 37x37, 86 data bytes (84 payload)
        {172, 16, 4}, // V6: 41x41, 108 data bytes (106 payload)
    };
    private static final int[][] ALIGN_POS = {
        null, {}, {6, 18}, {6, 22}, {6, 26}, {6, 30}, {6, 34}
    };

    private QrCode(int version, byte[] allCodewords) {
        this.size = version * 4 + 17;
        this.modules = new boolean[size][size];
        this.isFunction = new boolean[size][size];

        drawFunctionPatterns(version);
        drawCodewords(allCodewords);

        int bestMask = 0;
        int bestPenalty = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            applyMask(mask);
            drawFormatBits(mask);
            int p = penalty();
            if (p < bestPenalty) {
                bestPenalty = p;
                bestMask = mask;
            }
            applyMask(mask); // undo
        }
        applyMask(bestMask);
        drawFormatBits(bestMask);
    }

    boolean get(int x, int y) {
        return modules[y][x];
    }

    /** Encodes a short URL/text (<= 106 UTF-8 bytes) into a scannable QR matrix. */
    static QrCode encode(String text) {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        int ver = -1;
        for (int v = 1; v < VER_M.length; v++) {
            int dataCap = VER_M[v][0] - VER_M[v][1] * VER_M[v][2];
            if (data.length + 2 <= dataCap) { ver = v; break; } // 4-bit mode + 8-bit len + data + 4-bit term <= dataCap*8
        }
        if (ver < 0) throw new IllegalArgumentException("QR payload too long: " + data.length);

        int totalCw = VER_M[ver][0];
        int ecPerBlock = VER_M[ver][1];
        int numBlocks = VER_M[ver][2];
        int dataCap = totalCw - ecPerBlock * numBlocks;

        // Build bit stream: Mode=0100 (Byte), Count (8 bits for V1..V9), payload, terminator, pad bytes
        byte[] dataCw = new byte[dataCap];
        int bitPos = 0;
        bitPos = appendBits(dataCw, bitPos, 0x4, 4);
        bitPos = appendBits(dataCw, bitPos, data.length, 8);
        for (byte b : data) bitPos = appendBits(dataCw, bitPos, b & 0xff, 8);
        int remBits = dataCap * 8 - bitPos;
        bitPos = appendBits(dataCw, bitPos, 0, Math.min(4, remBits));
        if ((bitPos & 7) != 0) bitPos += 8 - (bitPos & 7);
        int bytePos = bitPos / 8;
        int padIdx = 0;
        while (bytePos < dataCap) {
            dataCw[bytePos++] = (byte) ((padIdx++ & 1) == 0 ? 0xEC : 0x11);
        }

        // Split into RS blocks & interleave
        int shortBlocks = numBlocks - (dataCap % numBlocks);
        int shortDataLen = dataCap / numBlocks;
        byte[][] blocksData = new byte[numBlocks][];
        byte[][] blocksEc = new byte[numBlocks][];
        byte[] gen = rsGenerator(ecPerBlock);
        int off = 0;
        for (int i = 0; i < numBlocks; i++) {
            int len = shortDataLen + (i < shortBlocks ? 0 : 1);
            blocksData[i] = new byte[len];
            System.arraycopy(dataCw, off, blocksData[i], 0, len);
            off += len;
            blocksEc[i] = rsRemainder(blocksData[i], gen);
        }

        byte[] interleaved = new byte[totalCw];
        int out = 0;
        int maxData = shortDataLen + (shortBlocks < numBlocks ? 1 : 0);
        for (int col = 0; col < maxData; col++) {
            for (int b = 0; b < numBlocks; b++) {
                if (col < blocksData[b].length) interleaved[out++] = blocksData[b][col];
            }
        }
        for (int col = 0; col < ecPerBlock; col++) {
            for (int b = 0; b < numBlocks; b++) {
                interleaved[out++] = blocksEc[b][col];
            }
        }
        return new QrCode(ver, interleaved);
    }

    /** Renders the QR matrix to a crisp ARGB_8888 Bitmap with a 4-module white quiet zone. */
    Bitmap toBitmap(int targetPx) {
        int quiet = 4;
        int totalMods = size + quiet * 2;
        int scale = Math.max(2, targetPx / totalMods);
        int dim = totalMods * scale;
        int[] pixels = new int[dim * dim];
        java.util.Arrays.fill(pixels, 0xFFFFFFFF);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (!modules[y][x]) continue;
                int x0 = (x + quiet) * scale;
                int y0 = (y + quiet) * scale;
                for (int dy = 0; dy < scale; dy++) {
                    int row = (y0 + dy) * dim + x0;
                    for (int dx = 0; dx < scale; dx++) pixels[row + dx] = 0xFF111113;
                }
            }
        }
        Bitmap bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888);
        bmp.setPixels(pixels, 0, dim, 0, 0, dim, dim);
        return bmp;
    }

    private static int appendBits(byte[] buf, int bitPos, int val, int nBits) {
        for (int i = nBits - 1; i >= 0; i--) {
            if (((val >>> i) & 1) != 0) {
                buf[bitPos >>> 3] |= (byte) (1 << (7 - (bitPos & 7)));
            }
            bitPos++;
        }
        return bitPos;
    }

    // ------------------------------------------------------------------ Reed-Solomon GF(256), poly 0x11d

    private static int gfMul(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11d);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }

    private static byte[] rsGenerator(int degree) {
        byte[] g = new byte[degree];
        g[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < degree; j++) {
                g[j] = (byte) gfMul(g[j] & 0xff, root);
                if (j + 1 < degree) g[j] ^= g[j + 1];
            }
            root = gfMul(root, 0x02);
        }
        return g;
    }

    private static byte[] rsRemainder(byte[] data, byte[] gen) {
        byte[] rem = new byte[gen.length];
        for (byte b : data) {
            int factor = (b ^ rem[0]) & 0xff;
            System.arraycopy(rem, 1, rem, 0, rem.length - 1);
            rem[rem.length - 1] = 0;
            for (int i = 0; i < gen.length; i++) {
                rem[i] ^= (byte) gfMul(gen[i] & 0xff, factor);
            }
        }
        return rem;
    }

    // ------------------------------------------------------------------ Matrix layout

    private void setFn(int x, int y, boolean dark) {
        modules[y][x] = dark;
        isFunction[y][x] = true;
    }

    private void drawFinder(int cx, int cy) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int x = cx + dx, y = cy + dy;
                if (x < 0 || x >= size || y < 0 || y >= size) continue;
                int dist = Math.max(Math.abs(dx), Math.abs(dy));
                setFn(x, y, dist != 2 && dist != 4);
            }
        }
    }

    private void drawAlignment(int cx, int cy) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                setFn(cx + dx, cy + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
            }
        }
    }

    private void drawFunctionPatterns(int version) {
        for (int i = 0; i < size; i++) {
            setFn(6, i, (i & 1) == 0);
            setFn(i, 6, (i & 1) == 0);
        }
        drawFinder(3, 3);
        drawFinder(size - 4, 3);
        drawFinder(3, size - 4);
        int[] pos = ALIGN_POS[version];
        for (int i = 0; i < pos.length; i++) {
            for (int j = 0; j < pos.length; j++) {
                if ((i == 0 && j == 0) || (i == 0 && j == pos.length - 1) || (i == pos.length - 1 && j == 0)) continue;
                drawAlignment(pos[i], pos[j]);
            }
        }
        drawFormatBits(0); // reserves format modules before placing data
    }

    private void drawFormatBits(int mask) {
        // EC Level M = 00 (binary) -> format data = (0 << 3) | mask
        int data = mask & 7;
        int rem = data;
        for (int i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        int bits = ((data << 10) | rem) ^ 0x5412;

        for (int i = 0; i <= 5; i++) setFn(8, i, ((bits >>> i) & 1) != 0);
        setFn(8, 7, ((bits >>> 6) & 1) != 0);
        setFn(8, 8, ((bits >>> 7) & 1) != 0);
        setFn(7, 8, ((bits >>> 8) & 1) != 0);
        for (int i = 9; i < 15; i++) setFn(14 - i, 8, ((bits >>> i) & 1) != 0);

        for (int i = 0; i < 8; i++) setFn(size - 1 - i, 8, ((bits >>> i) & 1) != 0);
        for (int i = 8; i < 15; i++) setFn(8, size - 15 + i, ((bits >>> i) & 1) != 0);
        setFn(8, size - 8, true); // dark module
    }

    private void drawCodewords(byte[] data) {
        int bitIdx = 0;
        int totalBits = data.length * 8;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (!isFunction[y][x] && bitIdx < totalBits) {
                        modules[y][x] = (((data[bitIdx >>> 3] & 0xff) >>> (7 - (bitIdx & 7))) & 1) != 0;
                        bitIdx++;
                    }
                }
            }
        }
    }

    private void applyMask(int mask) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (isFunction[y][x]) continue;
                boolean inv;
                switch (mask) {
                    case 0: inv = (x + y) % 2 == 0; break;
                    case 1: inv = y % 2 == 0; break;
                    case 2: inv = x % 3 == 0; break;
                    case 3: inv = (x + y) % 3 == 0; break;
                    case 4: inv = (x / 3 + y / 2) % 2 == 0; break;
                    case 5: inv = (x * y) % 2 + (x * y) % 3 == 0; break;
                    case 6: inv = ((x * y) % 2 + (x * y) % 3) % 2 == 0; break;
                    default: inv = ((x + y) % 2 + (x * y) % 3) % 2 == 0; break;
                }
                if (inv) modules[y][x] = !modules[y][x];
            }
        }
    }

    private int penalty() {
        int score = 0;
        // Horizontal & vertical runs
        for (int y = 0; y < size; y++) {
            int run = 1;
            for (int x = 1; x < size; x++) {
                if (modules[y][x] == modules[y][x - 1]) {
                    run++;
                    if (run == 5) score += 3;
                    else if (run > 5) score += 1;
                } else run = 1;
            }
        }
        for (int x = 0; x < size; x++) {
            int run = 1;
            for (int y = 1; y < size; y++) {
                if (modules[y][x] == modules[y - 1][x]) {
                    run++;
                    if (run == 5) score += 3;
                    else if (run > 5) score += 1;
                } else run = 1;
            }
        }
        // 2x2 blocks
        for (int y = 0; y < size - 1; y++) {
            for (int x = 0; x < size - 1; x++) {
                boolean c = modules[y][x];
                if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) score += 3;
            }
        }
        return score;
    }
}
