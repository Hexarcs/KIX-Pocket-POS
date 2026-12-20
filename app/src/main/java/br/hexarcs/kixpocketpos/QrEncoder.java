package br.hexarcs.kixpocketpos;

import java.util.ArrayList;
import java.util.List;

/**
 * Encoder QR compacto em Java puro (sem dependencias).
 * Modo alfanumerico (ideal pra BOLT11 em maiusculas), nivel L,
 * versoes 1..15, mascara fixa 0. Retorna matriz de modulos [y][x].
 */
public final class QrEncoder {

    private static final String ALNUM = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:";
    // Nivel L: {totalCodewords, ecPorBloco, blocosGrupo1, dadosPorBloco1, blocosGrupo2, dadosPorBloco2}
    private static final int[][] TABLE_L = {
        {26, 7, 1, 19, 0, 0},
        {44, 10, 1, 34, 0, 0},
        {70, 15, 1, 55, 0, 0},
        {100, 20, 1, 80, 0, 0},
        {134, 26, 1, 108, 0, 0},
        {172, 18, 2, 68, 0, 0},
        {196, 20, 2, 78, 0, 0},
        {242, 24, 2, 97, 0, 0},
        {292, 30, 2, 116, 0, 0},
        {346, 18, 2, 68, 2, 69},
        {404, 20, 4, 81, 0, 0},
        {466, 24, 2, 92, 2, 93},
        {532, 26, 4, 107, 0, 0},
        {581, 30, 3, 115, 1, 116},
        {655, 22, 5, 87, 1, 88},
    };
    private static final int[][] ALIGN = {
        {}, {6, 18}, {6, 22}, {6, 26}, {6, 30},
        {6, 34}, {6, 22, 38}, {6, 24, 42}, {6, 26, 46}, {6, 28, 50},
        {6, 30, 54}, {6, 32, 58}, {6, 34, 62}, {6, 26, 46, 66}, {6, 26, 48, 70},
    };
    private static final int[] REMAINDER = {0, 7, 7, 7, 7, 7, 0, 0, 0, 0, 4, 4, 4, 4, 4};

    private QrEncoder() {}

    public static boolean[][] encode(String text) {
        String upper = text.toUpperCase();
        for (int i = 0; i < upper.length(); i++) {
            if (ALNUM.indexOf(upper.charAt(i)) < 0) throw new IllegalArgumentException("char fora do alfanumerico QR");
        }
        int version = -1;
        int dataCw = 0;
        for (int v = 1; v <= 15; v++) {
            int[] t = TABLE_L[v - 1];
            int dc = t[2] * t[3] + t[4] * t[5];
            int countBits = v <= 9 ? 9 : 11;
            int bits = 4 + countBits + (upper.length() / 2) * 11 + (upper.length() % 2) * 6;
            if (bits <= dc * 8) { version = v; dataCw = dc; break; }
        }
        if (version < 0) throw new IllegalArgumentException("texto longo demais pro QR");
        int[] t = TABLE_L[version - 1];

        // Bitstream de dados
        List<Boolean> bits = new ArrayList<>();
        appendBits(bits, 0b0010, 4); // modo alfanumerico
        appendBits(bits, upper.length(), version <= 9 ? 9 : 11);
        for (int i = 0; i + 1 < upper.length(); i += 2) {
            appendBits(bits, ALNUM.indexOf(upper.charAt(i)) * 45 + ALNUM.indexOf(upper.charAt(i + 1)), 11);
        }
        if (upper.length() % 2 == 1) appendBits(bits, ALNUM.indexOf(upper.charAt(upper.length() - 1)), 6);
        int capacity = dataCw * 8;
        appendBits(bits, 0, Math.min(4, capacity - bits.size()));
        while (bits.size() % 8 != 0) bits.add(false);
        int[] pads = {0xEC, 0x11};
        for (int i = 0; bits.size() < capacity; i++) appendBits(bits, pads[i % 2], 8);

        int[] data = new int[dataCw];
        for (int i = 0; i < dataCw; i++) {
            int b = 0;
            for (int j = 0; j < 8; j++) b = (b << 1) | (bits.get(i * 8 + j) ? 1 : 0);
            data[i] = b;
        }

        // Blocos + Reed-Solomon + interleave
        List<int[]> blocksData = new ArrayList<>();
        List<int[]> blocksEc = new ArrayList<>();
        int pos = 0;
        int[][] groups = {{t[2], t[3]}, {t[4], t[5]}};
        for (int[] g : groups) {
            for (int b = 0; b < g[0]; b++) {
                int[] block = new int[g[1]];
                System.arraycopy(data, pos, block, 0, g[1]);
                pos += g[1];
                blocksData.add(block);
                blocksEc.add(rsEc(block, t[1]));
            }
        }
        List<Boolean> finalBits = new ArrayList<>();
        int maxData = Math.max(t[3], t[5]);
        for (int i = 0; i < maxData; i++)
            for (int[] block : blocksData)
                if (i < block.length) appendBits(finalBits, block[i], 8);
        for (int i = 0; i < t[1]; i++)
            for (int[] block : blocksEc) appendBits(finalBits, block[i], 8);
        appendBits(finalBits, 0, REMAINDER[version - 1]);

        return draw(version, finalBits);
    }

    private static void appendBits(List<Boolean> bits, int value, int length) {
        for (int i = length - 1; i >= 0; i--) bits.add(((value >>> i) & 1) != 0);
    }

    // --- Reed-Solomon sobre GF(256), polinomio primitivo 0x11D ---
    private static final int[] EXP = new int[512];
    private static final int[] LOG = new int[256];
    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            EXP[i] = x; LOG[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) x ^= 0x11D;
        }
        for (int i = 255; i < 512; i++) EXP[i] = EXP[i - 255];
    }
    private static int gfMul(int a, int b) {
        return (a == 0 || b == 0) ? 0 : EXP[LOG[a] + LOG[b]];
    }
    private static int[] rsEc(int[] data, int ecLen) {
        int[] gen = {1};
        for (int i = 0; i < ecLen; i++) {
            int[] next = new int[gen.length + 1];
            for (int j = 0; j < gen.length; j++) {
                next[j] ^= gfMul(gen[j], EXP[i]);
                next[j + 1] ^= gen[j];
            }
            gen = next;
        }
        int[] rem = new int[ecLen];
        for (int b : data) {
            int factor = b ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, ecLen - 1);
            rem[ecLen - 1] = 0;
            for (int i = 0; i < ecLen; i++) rem[i] ^= gfMul(gen[ecLen - 1 - i], factor);
        }
        return rem;
    }

    // --- Desenho da matriz ---
    private static boolean[][] draw(int version, List<Boolean> bits) {
        int size = version * 4 + 17;
        boolean[][] mod = new boolean[size][size];
        boolean[][] fn = new boolean[size][size];

        // Timing
        for (int i = 0; i < size; i++) {
            setFn(mod, fn, i, 6, i % 2 == 0);
            setFn(mod, fn, 6, i, i % 2 == 0);
        }
        // Finders + separadores
        drawFinder(mod, fn, 3, 3);
        drawFinder(mod, fn, size - 4, 3);
        drawFinder(mod, fn, 3, size - 4);
        // Alinhamento
        int[] align = ALIGN[version - 1];
        for (int ay : align) for (int ax : align) {
            if ((ax == align[0] && ay == align[0]) || (ax == align[0] && ay == align[align.length - 1])
                    || (ax == align[align.length - 1] && ay == align[0])) continue;
            for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) {
                setFn(mod, fn, ax + dx, ay + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
            }
        }
        // Reserva format info + modulo escuro
        for (int i = 0; i <= 5; i++) { reserve(fn, 8, i); reserve(fn, i, 8); }
        reserve(fn, 8, 7); reserve(fn, 8, 8); reserve(fn, 7, 8);
        for (int i = 0; i < 8; i++) { reserve(fn, size - 1 - i, 8); reserve(fn, 8, size - 1 - i); }
        setFn(mod, fn, 8, size - 8, true); // dark module
        // Version info
        if (version >= 7) {
            int rem = version;
            for (int i = 0; i < 12; i++) rem = (rem << 1) ^ ((rem >>> 11) * 0x1F25);
            int vbits = version << 12 | rem;
            for (int i = 0; i < 18; i++) {
                boolean bit = ((vbits >>> i) & 1) != 0;
                setFn(mod, fn, size - 11 + i % 3, i / 3, bit);
                setFn(mod, fn, i / 3, size - 11 + i % 3, bit);
            }
        }
        // Dados em zigzag, mascara 0: (x + y) % 2 == 0 inverte
        int idx = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (!fn[y][x]) {
                        boolean bit = idx < bits.size() && bits.get(idx++);
                        if ((x + y) % 2 == 0) bit = !bit;
                        mod[y][x] = bit;
                    }
                }
            }
        }
        // Format info: nivel L = 01, mascara 0
        int fdata = (0b01 << 3) | 0;
        int rem = fdata;
        for (int i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        int fbits = ((fdata << 10) | rem) ^ 0x5412;
        for (int i = 0; i <= 5; i++) mod[i][8] = getBit(fbits, i);
        mod[7][8] = getBit(fbits, 6);
        mod[8][8] = getBit(fbits, 7);
        mod[8][7] = getBit(fbits, 8);
        for (int i = 9; i < 15; i++) mod[8][14 - i] = getBit(fbits, i);
        for (int i = 0; i < 8; i++) mod[8][size - 1 - i] = getBit(fbits, i);
        for (int i = 8; i < 15; i++) mod[size - 15 + i][8] = getBit(fbits, i);
        mod[size - 8][8] = true;
        return mod;
    }

    private static boolean getBit(int value, int i) { return ((value >>> i) & 1) != 0; }
    private static void reserve(boolean[][] fn, int x, int y) { fn[y][x] = true; }
    private static void setFn(boolean[][] mod, boolean[][] fn, int x, int y, boolean dark) {
        if (x >= 0 && x < mod.length && y >= 0 && y < mod.length) {
            mod[y][x] = dark; fn[y][x] = true;
        }
    }
    private static void drawFinder(boolean[][] mod, boolean[][] fn, int cx, int cy) {
        for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
            int dist = Math.max(Math.abs(dx), Math.abs(dy));
            setFn(mod, fn, cx + dx, cy + dy, dist != 2 && dist != 4);
        }
    }
}
