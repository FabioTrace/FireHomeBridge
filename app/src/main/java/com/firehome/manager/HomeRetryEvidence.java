package com.firehome.manager;

/**
 * A recovery needs recent evidence of Amazon foreground, not just a missing
 * callback. The initial launch stays immediate; retries wait for a short
 * confirmation interval. Usage and window evidence share a consumed boundary.
 */
final class HomeRetryEvidence {
    static final long CONFIRM_MS = 350L;
    static final long WINDOW_VALID_MS = 1000L;
    static final long FOREGROUND_VALID_MS = 1500L;
    private long attemptAt = -1L, attemptWall = -1L;
    private long consumedWall = -1L, windowWall = -1L, windowSeenAt = -1L;

    void attempted(long now, long wall) {
        attemptAt = now;
        attemptWall = wall;
        windowWall = windowSeenAt = -1L;
    }

    long remaining(long now) {
        if (attemptAt < 0L || now < attemptAt) return 0L;
        return Math.max(0L, CONFIRM_MS - (now - attemptAt));
    }

    // A new user signal is distinct from a retry of the preceding dispatch.
    // Check the event time, not just when a delayed broadcast was received.
    boolean newInput(long signalWall, long now, long wall) {
        return attemptAt >= 0L && remaining(now) == 0L && now >= attemptAt
                && Math.abs((wall - attemptWall) - (now - attemptAt)) < 1000L
                && signalWall >= attemptWall + CONFIRM_MS
                && signalWall <= wall && wall - signalWall <= 3000L;
    }

    void window(long eventWall, long now) {
        if (eventWall > consumedWall && eventWall > windowWall && now >= 0L) {
            windowWall = eventWall;
            windowSeenAt = now;
        }
    }

    private boolean freshWindow(long now) {
        return windowWall >= 0L && now >= windowSeenAt
                && now - windowSeenAt <= WINDOW_VALID_MS;
    }

    boolean newerWindow(long foregroundWall, long now) {
        return freshWindow(now) && windowWall > foregroundWall;
    }

    boolean canRepeat(HomeTransaction.Top top, long foregroundWall, long now, long wall) {
        if (top == HomeTransaction.Top.LAUNCHER || top == HomeTransaction.Top.OTHER) {
            windowWall = windowSeenAt = -1L;
            return false;
        }
        if (attemptAt < 0L || remaining(now) > 0L || now < attemptAt) return false;
        // Wall-clock changes must not turn stale UsageEvents into a new press.
        if (Math.abs((wall - attemptWall) - (now - attemptAt)) >= 1000L) return false;
        long candidate = -1L;
        if (top == HomeTransaction.Top.AMAZON_HOME && recent(foregroundWall, wall))
            candidate = foregroundWall;
        if (freshWindow(now) && recent(windowWall, wall))
            candidate = Math.max(candidate, windowWall);
        if (candidate < 0L || candidate <= consumedWall) return false;
        // One rescue may use recent Amazon foreground from before the first
        // dispatch. Later retries require evidence after the preceding dispatch.
        if (consumedWall >= 0L && candidate <= attemptWall) return false;
        consumedWall = candidate;
        windowWall = windowSeenAt = -1L;
        return true;
    }

    private static boolean recent(long eventWall, long wall) {
        return eventWall >= 0L && eventWall <= wall && wall - eventWall <= FOREGROUND_VALID_MS;
    }

    void clear() {
        attemptAt = attemptWall = consumedWall = windowWall = windowSeenAt = -1L;
    }
}
