package local.tab4.themes;

import java.util.Arrays;

/** Small, recyclable native text rows with offsets in the original chapter text. */
final class Section {
    private static final int BLOCK = 1400;
    final String text;
    private final int[] starts;

    Section(String text) {
        this.text = text;
        int[] offsets = new int[16];
        int size = 0;
        for (int start = 0; start < text.length();) {
            if (size == offsets.length) offsets = Arrays.copyOf(offsets, size * 2);
            offsets[size++] = start;
            if (text.length() - start <= BLOCK) break;
            int end = start + BLOCK;
            int boundary = text.lastIndexOf('\n', end - 1);
            if (boundary < start + BLOCK / 2) boundary = text.lastIndexOf(' ', end - 1);
            if (boundary >= start + BLOCK / 2) end = boundary + 1;
            if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
            start = end;
        }
        starts = Arrays.copyOf(offsets, size);
    }

    int size() { return starts.length; }
    int start(int row) { return starts[row]; }
    String passage(int row) {
        int end = row + 1 == starts.length ? text.length() : starts[row+1];
        // The row boundary already supplies one line break.
        if (text.charAt(end - 1) == '\n') end--;
        return text.substring(starts[row], end);
    }

    int rowAt(int offset) {
        int match = Arrays.binarySearch(starts, Math.max(0,offset));
        return match >= 0 ? match : Math.max(0, -match - 2);
    }
}
