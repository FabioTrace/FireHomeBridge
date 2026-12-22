package com.firehome.manager;

/** In-memory reader state. Old readers and queued intents cannot affect a new session. */
final class ReaderSession {
    private static final long MAX_AGE_MS = 3000L;
    private volatile long active;
    private long last;
    private int repeated, stale, deliveries;
    private long maxDelivery;

    private volatile String status = "Ainda não iniciado";

    synchronized long start(long nowNanos) {
        last = Math.max(last + 1, nowNanos);
        repeated = stale = deliveries = 0;
        maxDelivery = 0L;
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

    synchronized void dropped(long token, boolean duplicate) {
        if (!current(token)) return;
        if (duplicate) repeated++;
        else stale++;
    }

    synchronized void delivered(long token, long readAt, long now) {
        if (!accepts(token, readAt, now)) return;
        deliveries++;
        maxDelivery = Math.max(maxDelivery, now - readAt);
    }

    synchronized String summary() {
        return "Leitor · repetidos " + repeated + " · fora de prazo " + stale
                + " · entregas " + deliveries
                + (deliveries == 0 ? "" : " · maior atraso " + maxDelivery + " ms");
    }

    // logcat -T 1 can replay the last line when the reader starts.
    static boolean timely(double epochSeconds, long nowWall, long firstLineFloor) {
        if (!(epochSeconds > 0) || Double.isInfinite(epochSeconds)) return false;
        long emitted = Math.round(epochSeconds * 1000.0);
        return emitted >= firstLineFloor && emitted <= nowWall && nowWall - emitted <= MAX_AGE_MS;
    }
}
