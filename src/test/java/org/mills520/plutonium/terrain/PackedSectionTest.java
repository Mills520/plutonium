package org.mills520.plutonium.terrain;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class PackedSectionTest {
    @Test
    void matchesVanillaOrderAcrossDensitiesAndPaletteIndices() {
        Random random = new Random(872341991);
        for (int air = 0; air < 16; air++) {
            for (int density : new int[]{0, 1, 10, 50, 99, 100}) {
                long[] words = new long[256];
                int[][][] states = new int[16][16][16];
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            int state = random.nextInt(100) < density ? (air + 1 + random.nextInt(15)) % 16 : air;
                            words[16 * y + z] |= (long) state << (4 * x);
                            states[x][y][z] = state;
                        }
                    }
                }
                long[] snapshot = words.clone();
                PackedSection packed = new PackedSection(words, air);
                for (int z = 0; z < 16; z++) {
                    for (int y = 0; y < 16; y++) {
                        for (int x = 0; x < 16; x++) {
                            if (states[x][y][z] != air) {
                                assertEquals(256 * z + 16 * y + x, packed.nextPosition());
                            }
                        }
                    }
                }
                assertEquals(-1, packed.nextPosition());
                assertEquals(-1, packed.nextPosition());
                assertArrayEquals(snapshot, words);
            }
        }
    }

    @Test
    void rejectsUnexpectedStorage() {
        assertThrows(IllegalArgumentException.class, () -> new PackedSection(new long[255], 0));
        assertThrows(IllegalArgumentException.class, () -> new PackedSection(new long[256], 16));
        assertThrows(IllegalArgumentException.class, () -> new PackedSection(new long[256], -1));
    }
}
