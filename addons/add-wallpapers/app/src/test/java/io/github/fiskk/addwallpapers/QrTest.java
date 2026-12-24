package io.github.fiskk.addwallpapers;

import static org.junit.Assert.assertEquals;

import java.nio.charset.StandardCharsets;

import org.junit.Test;

/** Reads the codes back the way a camera's software does, sharing nothing with the class that draws them. */
public class QrTest {
    @Test
    public void addressesReadBack() {
        for (String address : new String[] {"http://192.168.1.50:8765/abc234", "http://10.0.0.7:8765/zzz999",
                "http://192.168.100.200:54321/k7qp2x", "http://1.1.1.1:1/a"}) {
            assertEquals(address, read(Qr.encode(address)));
        }
    }

    /** Versions 2 and 3 at level M: one block, one alignment pattern. */
    private static String read(boolean[][] dark) {
        int size = dark.length, version = (size - 17) / 4;
        assertEquals("a version this test reads", true, version == 2 || version == 3);
        int format = 0;
        int[][] around = {{8, 0}, {8, 1}, {8, 2}, {8, 3}, {8, 4}, {8, 5}, {8, 7}, {8, 8}, {7, 8}, {5, 8}, {4, 8}, {3, 8}, {2, 8}, {1, 8}, {0, 8}};
        for (int[] at : around) format = format << 1 | (dark[at[0]][at[1]] ? 1 : 0);
        format ^= 0x5412;
        assertEquals("level M", 0, format >> 13);
        int mask = format >> 10 & 7;

        int data = version == 2 ? 28 : 44, check = version == 2 ? 16 : 26;
        int[] words = new int[data + check];
        int bit = 0;
        boolean up = true;
        for (int right = size - 1; right > 0; right -= 2, up = !up) {
            if (right == 6) right--;
            for (int i = 0; i < size; i++) {
                int y = up ? size - 1 - i : i;
                for (int x = right; x > right - 2; x--) {
                    if (reserved(x, y, size) || bit >= words.length * 8) continue;
                    if (dark[y][x] != masked(mask, x, y)) words[bit / 8] |= 0x80 >> bit % 8;
                    bit++;
                }
            }
        }
        for (int i = 0; i < check; i++) {
            int sum = 0;
            for (int word : words) sum = times(sum, power(i)) ^ word;
            assertEquals("check word " + i, 0, sum);
        }
        assertEquals("bytes", 4, words[0] >> 4);
        byte[] text = new byte[(words[0] & 15) << 4 | words[1] >> 4];
        for (int i = 0; i < text.length; i++) text[i] = (byte) ((words[i + 1] & 15) << 4 | words[i + 2] >> 4);
        return new String(text, StandardCharsets.UTF_8);
    }

    private static boolean reserved(int x, int y, int size) {
        boolean corner = x < 9 && y < 9 || x >= size - 8 && y < 9 || x < 9 && y >= size - 8;
        return corner || x == 6 || y == 6 || Math.abs(x - (size - 7)) <= 2 && Math.abs(y - (size - 7)) <= 2;
    }

    private static boolean masked(int mask, int x, int y) {
        switch (mask) {
            case 0: return (y + x) % 2 == 0;
            case 1: return y % 2 == 0;
            case 2: return x % 3 == 0;
            case 3: return (y + x) % 3 == 0;
            case 4: return (y / 2 + x / 3) % 2 == 0;
            case 5: return y * x % 2 + y * x % 3 == 0;
            case 6: return (y * x % 2 + y * x % 3) % 2 == 0;
            default: return ((y + x) % 2 + y * x % 3) % 2 == 0;
        }
    }

    private static int times(int a, int b) {
        int product = 0;
        for (; b > 0; b >>= 1) {
            if ((b & 1) != 0) product ^= a;
            a = a << 1 ^ (a > 127 ? 0x11D : 0);
        }
        return product;
    }

    private static int power(int n) {
        int value = 1;
        while (n-- > 0) value = times(value, 2);
        return value;
    }
}
