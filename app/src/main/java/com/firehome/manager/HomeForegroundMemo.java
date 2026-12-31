package com.firehome.manager;

/** Last ordered foreground evidence, independent of automatic HOME retry budget. */
final class HomeForegroundMemo {
    static final long RESCUE_INTERVAL_MS = 450L;
    private HomeTransaction.Top top = HomeTransaction.Top.UNKNOWN;
    private long wall = -1L;
    private long lastRescue = -1L;

    boolean record(HomeTransaction.Top value, long eventWall) {
        if (value == null || value == HomeTransaction.Top.UNKNOWN || eventWall < 0L
                || eventWall < wall || (eventWall == wall && value != top)) return false;
        top = value;
        wall = eventWall;
        return true;
    }

    HomeTransaction.Top top() { return top; }
    long wall() { return wall; }
    boolean amazon() { return top == HomeTransaction.Top.AMAZON_HOME; }

    boolean allowRescue(long now) {
        return amazon() && (lastRescue < 0L || now < lastRescue
                || now - lastRescue >= RESCUE_INTERVAL_MS);
    }

    void rescue(long now) { lastRescue = now; }

    void reset() {
        top = HomeTransaction.Top.UNKNOWN;
        wall = lastRescue = -1L;
    }
}
