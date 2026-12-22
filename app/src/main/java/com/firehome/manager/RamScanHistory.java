package com.firehome.manager;

import java.util.HashMap;
import java.util.Map;

/** The preceding successful scan only. Never an input to cleanup decisions. */
final class RamScanHistory {
    private static final int LIMIT = 48;
    private final Map<String, Long> previous = new HashMap<>();
    private long lastAt = -1L;

    long priorKb(String pkg, long now) {
        if (lastAt < 0L || now <= lastAt) return 0L;
        Long previousKb = previous.get(pkg);
        return previousKb == null ? 0L : previousKb;
    }

    long elapsedSeconds(long now) { return Math.max(0L, now - lastAt) / 1000L; }

    void begin(long now) {
        previous.clear();
        lastAt = now;
    }

    void add(String pkg, long pssKb) {
        if (pssKb > 0L && previous.size() < LIMIT) previous.put(pkg, pssKb);
    }
}
