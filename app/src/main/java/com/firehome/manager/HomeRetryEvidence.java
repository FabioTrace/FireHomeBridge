package com.firehome.manager;

/** A retry needs new Amazon evidence, never just absence of a window callback. */
final class HomeRetryEvidence {
    static final long WINDOW_VALID_MS = 650L;
    private long consumedUsageWall = -1L;
    private long verifiedWindow = -1L;

    void window(long now) {
        if (now >= 0L) verifiedWindow = now;
    }

    boolean canRepeat(HomeTransaction.Top top, long foregroundWall, long now) {
        if (top == HomeTransaction.Top.LAUNCHER || top == HomeTransaction.Top.OTHER) {
            verifiedWindow = -1L;
            return false;
        }
        if (top == HomeTransaction.Top.AMAZON_HOME && foregroundWall >= 0L
                && foregroundWall > consumedUsageWall) {
            consumedUsageWall = foregroundWall;
            verifiedWindow = -1L;
            return true;
        }
        boolean fresh = verifiedWindow >= 0L && now >= verifiedWindow
                && now - verifiedWindow <= WINDOW_VALID_MS;
        verifiedWindow = -1L;
        return fresh;
    }

    void clear() {
        consumedUsageWall = -1L;
        verifiedWindow = -1L;
    }
}
