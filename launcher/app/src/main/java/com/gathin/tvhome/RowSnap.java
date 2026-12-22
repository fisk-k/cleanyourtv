package com.gathin.tvhome;

/**
 * cool_glass: which row the grid rests on when focus is below the dock. The row above the focused one sits whole at the
 * top, so no row is left sliced under the clock. Heights and results in pixels, from the top of the first row's tiles.
 */
final class RowSnap {
    private final int itemHeight;
    /** Extra space under the dock's row. */
    private final int dockGap;
    private final int total;

    /** @param rows app rows, the dock's included. @param footer height of the app library's row, 0 without it. */
    RowSnap(int rows, int itemHeight, int dockGap, int footer) {
        this.itemHeight = itemHeight;
        this.dockGap = dockGap;
        this.total = top(rows) + footer;
    }

    int top(int row) {
        return row <= 0 ? 0 : dockGap + row * itemHeight;
    }

    /** The first row from which everything to the end fits in {@code room}: scrolling further would only show emptiness. */
    int lastStop(int room) {
        int row = 0;
        while (total - top(row) > room) row++;
        return row;
    }

    /** The row at the top of the grid while {@code row} has focus. */
    int firstRow(int row, int room) {
        return Math.max(0, Math.min(row - 1, lastStop(room)));
    }

    /** The space needed under the last row for the grid to be able to rest on {@link #lastStop}. */
    int bottomPadding(int room, int least) {
        return Math.max(least, room - (total - top(lastStop(room))));
    }
}
