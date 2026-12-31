package com.firehome.manager;

/** Last ordered foreground evidence, independent of automatic HOME retry budget. */
final class HomeForegroundMemo {
    private HomeTransaction.Top top = HomeTransaction.Top.UNKNOWN;
    private long wall = -1L;
    private long clockOffset = Long.MIN_VALUE;

    boolean record(HomeTransaction.Top value, long eventWall) {
        if (value == null || value == HomeTransaction.Top.UNKNOWN || eventWall < 0L
                || eventWall < wall || (eventWall == wall && value != top)) return false;
        top = value;
        wall = eventWall;
        return true;
    }

    // UsageEvents use wall time. A clock adjustment must not make the cached
    // foreground permanently newer than actual subsequent observations.
    boolean checkClock(long nowWall, long elapsed) {
        long offset = nowWall - elapsed;
        boolean changed = clockOffset != Long.MIN_VALUE && Math.abs(offset - clockOffset) >= 1000L;
        clockOffset = offset;
        if (changed) {
            top = HomeTransaction.Top.UNKNOWN;
            wall = -1L;
        }
        return changed;
    }

    boolean launcherSince(long since) {
        return top == HomeTransaction.Top.LAUNCHER && wall >= since;
    }

    HomeTransaction.Top top() { return top; }
    long wall() { return wall; }
    boolean amazon() { return top == HomeTransaction.Top.AMAZON_HOME; }

    void reset() {
        top = HomeTransaction.Top.UNKNOWN;
        wall = -1L;
        clockOffset = Long.MIN_VALUE;
    }
}
