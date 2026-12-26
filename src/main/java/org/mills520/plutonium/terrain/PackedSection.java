package org.mills520.plutonium.terrain;

public final class PackedSection {
    private final long[] words;
    private final long air;
    private int row;
    private long remaining;

    public PackedSection(long[] words, int airIndex) {
        if (words.length != 256 || airIndex < 0 || airIndex > 15) {
            throw new IllegalArgumentException();
        }
        this.words = words;
        air = airIndex * 0x1111111111111111L;
    }

    public int nextPosition() {
        while (remaining == 0) {
            if (row == 256) {
                return -1;
            }
            int storageRow = ((row & 15) << 4) | (row >>> 4);
            remaining = words[storageRow] ^ air;
            row++;
        }
        int x = Long.numberOfTrailingZeros(remaining) >>> 2;
        remaining &= ~(15L << (x * 4));
        return ((row - 1) << 4) | x;
    }
}
