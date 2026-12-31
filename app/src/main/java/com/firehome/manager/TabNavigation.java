package com.firehome.manager;

/** Horizontal shortcuts apply only to the focused navigation strip. */
final class TabNavigation {
    private TabNavigation() { }
    static boolean returnToActive(boolean inContent, boolean atTop, boolean hasAbove) {
        return inContent && atTop && !hasAbove;
    }
    static int next(int current, int count, int direction) {
        if (count <= 0 || current < 0 || current >= count || (direction != -1 && direction != 1)) return -1;
        return (current + direction + count) % count;
    }
}
