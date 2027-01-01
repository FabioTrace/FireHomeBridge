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
    private long navigationAt = -1L;
    private long choiceAt = -1L;
    private long sinceWall;
    private long requestWall = -1L;
    private int coalesced, passive, navigationStops, beforeChoice;
    private long choiceWall = -1L;
    private int late, invalid, expired, replaced, left, interrupted, unavailable;
    private int completed, unknown, cancelled, recoveries, recovered, limited;
    private boolean recovery;
    private boolean confirmed;

    // Count queue time only for a concrete HOME during passive observation.
    // Keep the full usage-history grace for package-only signals and retries.
    long candidateDelay(long age, boolean requiresUsage) {
        if (requiresUsage || pending || !checking() || confirmed || age < 0L) return 120L;
        return Math.max(0L, 120L - age);
    }

    boolean confirmed() { return confirmed; }
    boolean pending() { return pending; }
    boolean checking() { return checks > 0; }
    boolean busy() { return pending || checking(); }
    long sinceWall() { return sinceWall; }
    // A late window acknowledgement advances sinceWall, but must not
    // erase an ordered system resume from this same request.
    long resumeFloor() { return checking() && confirmed ? requestWall : -1L; }

    // readAt is elapsedRealtime from the reader, never an estimate of physical key time.
    boolean currentReading(long readAt) {
        if (readAt > choiceAt) return true;
        late++;
        return false;
    }

    // A buffered log can be read AFTER an app was selected. Only compare wall clocks
    // while the time since the selection is consistent with the monotonic clock.
    boolean currentLog(long readAt, long emitted, long now, long wall) {
        if (!currentReading(readAt)) return false;
        if (pending && emitted > 0 && emitted <= sinceWall
                && Math.abs((wall - sinceWall) - (now - acceptedAt)) < 1000L) {
            coalesced++;
            return false;
        }
        if (choiceWall > 0 && emitted > 0 && emitted <= choiceWall
                && Math.abs((wall - choiceWall) - (now - choiceAt)) < 1000L) {
            beforeChoice++;
            late++;
            return false;
        }
        return true;
    }

    void invalidSignal() { invalid++; }
    void noTarget() { unavailable++; }

    // One in-flight destination has one budget, regardless of how many HOME
    // signals arrive. The caller can explicitly interrupt an exhausted request
    // for a new physical press. A visible launcher is observed, not relaunched.
    boolean request(long now, long wall, SignalKind kind, boolean visible, boolean physical) {
        if (kind != SignalKind.RECOVERY) {
            if (pending) {
                coalesced++;
                return false;
            }
            if (visible && kind == SignalKind.EARLY) {
                if (checking()) {
                    coalesced++;
                    return false;
                }
                // Do not advance the early debounce clock during a passive check.
                // A subsequent independently confirmed Amazon window is recoverable.
                passive++;
                boolean accepted = begin(now, wall, kind, true);
                checks = 2; // tolerate one late/inconclusive usage observation
                return accepted;
            }
        }
        return start(now, wall, kind, false);
    }

    boolean trailingWindow(long now) { return gate.trailingWindow(now); }

    boolean start(long now, long wall, SignalKind kind, boolean quiet) {
        if (!gate.allow(now, pending, kind)) {
            if (kind == SignalKind.RECOVERY) limited++;
            return false;
        }
        return begin(now, wall, kind, quiet);
    }

    private boolean begin(long now, long wall, SignalKind kind, boolean quiet) {
        if (pending) replaced++;
        if (checking()) cancelled++;
        confirmed = false;
        pending = !quiet;
        checks = quiet ? 1 : 0;
        recovery = kind == SignalKind.RECOVERY;
        if (recovery) recoveries++;
        navigationAt = -1L;
        acceptedAt = now;
        requestWall = wall;
        sinceWall = wall;
        return true;
    }

    // Compare emission times, not delivery times. A prior resume cannot
    // acknowledge the next HOME, even when the main thread is busy.
    boolean acceptsResume(long emitted, long wall) {
        return pending && emitted > sinceWall && emitted <= wall && wall - emitted <= 1000L;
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
        return check(top, now, -1L, -1L);
    }

    Check check(Top top, long now, long wall, long foregroundWall) {
        if (!checking()) return Check.IGNORE;
        if (top == Top.OTHER) {
            // UsageEvents may report the choice seconds later. Anchor both clocks
            // to the event so a newer HOME during the query remains eligible.
            long age = wall - foregroundWall;
            if (foregroundWall > 0L && age >= 0L && age <= now) {
                leave(now - age, foregroundWall);
            } else {
                leave(now);
            }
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

    void leave(long now) { leave(now, -1L); }

    void leave(long now, long wall) {
        navigationAt = -1L;
        choiceAt = now;
        choiceWall = wall;
        if (pending) left++;
        stop();
    }

    boolean navigating(long now, long wall) {
        if (!busy()) return false;
        navigationStops++;
        leave(now, wall);
        navigationAt = now;
        return true;
    }

    // A late accessibility window alone must not undo confirmed navigation.
    // A new accepted input clears this fence in begin().
    // A delayed Amazon accessibility callback can follow an already confirmed
    // arrival even before the first DPAD event. Require independent evidence
    // during the same early HOME, but never after a new passive request.
    boolean requireAmazonEvidence(long now) {
        return protectNavigation(now) || (confirmed && checking() && trailingWindow(now));
    }

    boolean protectNavigation(long now) {
        return navigationAt >= 0L && now >= navigationAt
                && now - navigationAt < HomeRequestGate.EARLY_WINDOW_TRAILING_SUPPRESSION_MS;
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
        navigationAt = choiceAt = choiceWall = -1L;
    }

    String signals() {
        return gate.summary() + " · atrasados " + late
                + " (log anterior ou simultâneo à escolha " + beforeChoice + ") · inválidos " + invalid
                + " · sem destino " + unavailable + " · agrupados " + coalesced
                + " · apenas observação " + passive + " · navegação " + navigationStops;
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
