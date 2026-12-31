package com.firehome.manager;

/** Horizontal shortcuts apply only to the focused navigation strip. */
final class TabNavigation {
    private TabNavigation() { }

    // A horizontal move must stay in the current visual row. A diagonal
    // candidate above or below must never become a substitute at a boundary.
    static long horizontalScore(int l, int t, int r, int b,
                                int cl, int ct, int cr, int cb, int direction) {
        if ((direction != -1 && direction != 1) || r <= l || b <= t || cr <= cl || cb <= ct) return Long.MAX_VALUE;
        long overlap = Math.min(b, cb) - (long)Math.max(t, ct);
        long minHeight = Math.min(b - (long)t, cb - (long)ct);
        if (overlap <= 0 || overlap * 2 < minHeight) return Long.MAX_VALUE;
        long distance = direction < 0 ? l - (long)cr : cl - (long)r;
        if (distance < 0) return Long.MAX_VALUE;
        long centerDistance = Math.abs((long)t + b - ct - cb);
        return distance * 65536L + Math.min(65535L, centerDistance);
    }
    static boolean returnToActive(boolean inContent, boolean atTop, boolean hasAbove) {
        return inContent && atTop && !hasAbove;
    }
    static int next(int current, int count, int direction) {
        if (count <= 0 || current < 0 || current >= count || (direction != -1 && direction != 1)) return -1;
        return Math.max(0, Math.min(count - 1, current + direction));
    }
}
