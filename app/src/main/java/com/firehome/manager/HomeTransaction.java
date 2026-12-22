package com.firehome.manager;

import com.firehome.manager.HomeRequestGate.SignalKind;

/** Main-thread HOME state. Only a gate-approved signal can replace an active transaction. */
final class HomeTransaction {
    static final long EXPIRY_MS = 9000L;
    private static final long USER_GRACE_MS = 350L;
    private static final long AMAZON_GRACE_MS = 1200L;

    enum Top { LAUNCHER, AMAZON_HOME, OTHER, UNKNOWN }
    enum Check { IGNORE, AGAIN, COMPLETE, RECOVER, LEAVE }

    private final HomeRequestGate gate = new HomeRequestGate();
    private boolean pending;
    private int checks;
    private long acceptedAt;
    private long choiceAt = -1L;
    private long sinceWall;
    private int late, invalid, expired, replaced, left, interrupted, unavailable;
    private int completed, unknown, cancelled, recoveries, recovered, limited;
    private boolean recovery;
    private boolean confirmed;

    boolean confirmed() { return confirmed; }
    boolean pending() { return pending; }
    boolean checking() { return checks > 0; }
    boolean busy() { return pending || checking(); }
    long sinceWall() { return sinceWall; }

    // readAt is elapsedRealtime from the reader, never an estimate of physical key time.
    boolean currentReading(long readAt) {
        if (readAt > choiceAt) return true;
        late++;
        return false;
    }

    void invalidSignal() { invalid++; }
    void noTarget() { unavailable++; }

    boolean start(long now, long wall, SignalKind kind, boolean quiet) {
        if (!gate.allow(now, pending, kind)) {
            if (kind == SignalKind.RECOVERY) limited++;
            return false;
        }
        if (pending) replaced++;
        if (checking()) cancelled++;
        confirmed = false;
        pending = !quiet;
        checks = quiet ? 1 : 0;
        recovery = kind == SignalKind.RECOVERY;
        if (recovery) recoveries++;
        acceptedAt = now;
        sinceWall = wall;
        return true;
    }

    boolean overdue(long now) {
        return pending && now - acceptedAt >= EXPIRY_MS;
    }

    boolean ignoreWindow(long now, boolean transientWindow, boolean amazon) {
        if (transientWindow) return true;
        return pending && now - acceptedAt < (amazon ? AMAZON_GRACE_MS : USER_GRACE_MS);
    }

    // A second launcher callback is not another completed request. Do not extend the checks.
    boolean arrived(long wall) {
        if (busy()) confirmed = true;
        if (!pending) return false;
        pending = false;
        if (recovery) recovered++;
        checks = 2;
        // Exclude Amazon events that preceded the observed launcher.
        sinceWall = wall;
        return true;
    }

    Check check(Top top, long now) {
        if (!checking()) return Check.IGNORE;
        if (top == Top.OTHER) {
            leave(now);
            return Check.LEAVE;
        }
        if (top == Top.AMAZON_HOME) {
            checks = 0;
            return Check.RECOVER;
        }
        if (top == Top.LAUNCHER) confirmed = true;
        if (--checks > 0) return Check.AGAIN;
        if (top == Top.LAUNCHER) completed++;
        else unknown++;
        return Check.COMPLETE;
    }

    void leave(long now) {
        choiceAt = now;
        if (pending) left++;
        stop();
    }

    void expire() {
        if (pending) expired++;
        stop();
    }

    void interrupt() {
        if (pending) interrupted++;
        stop();
    }

    private void stop() {
        if (checking()) cancelled++;
        checks = 0;
        confirmed = false;
        pending = false;
    }

    void reset() {
        interrupt();
        gate.reset();
    }

    String signals() {
        return gate.summary() + " · atrasados " + late + " · inválidos " + invalid
                + " · sem destino " + unavailable;
    }

    String results() {
        return "Expiradas " + expired + " · substituídas " + replaced
                + " · outro app " + left + " · interrompidas " + interrupted;
    }

    String checks() {
        return "Launcher " + completed + " · inconclusivas " + unknown + " · canceladas " + cancelled
                + " · recuperações " + recoveries + " (chegadas " + recovered + ") · bloqueadas " + limited;
    }
}
