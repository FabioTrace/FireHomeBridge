package com.firehome.manager;

/** In-memory reader state. Old readers and queued intents cannot affect a new session. */
final class ReaderSession {
    private static final long MAX_AGE_MS = 3000L;
    private volatile long active;
    private long last;
    private volatile String status = "Ainda não iniciado";

    synchronized long start(long nowNanos) {
        last = Math.max(last + 1, nowNanos);
        active = last;
        status = "Iniciando leitor";
        return active;
    }

    synchronized void stop(String message) {
        active = 0L;
        status = message;
    }

    synchronized void update(long token, String message) {
        if (current(token)) status = message;
    }

    boolean current(long token) { return token > 0L && active == token; }
    boolean running() { return active != 0L; }
    String status() { return status; }

    boolean accepts(long token, long readAt, long now) {
        return current(token) && readAt > 0L && now >= readAt && now - readAt <= MAX_AGE_MS;
    }

    // logcat -T 1 can replay the last line when the reader starts.
    static boolean timely(double epochSeconds, long nowWall, long firstLineFloor) {
        if (!(epochSeconds > 0) || Double.isInfinite(epochSeconds)) return false;
        long emitted = Math.round(epochSeconds * 1000.0);
        return emitted >= firstLineFloor && emitted <= nowWall && nowWall - emitted <= MAX_AGE_MS;
    }
}
