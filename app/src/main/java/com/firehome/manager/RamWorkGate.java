package com.firehome.manager;

/** One cleanup at a time across both workers. Locks never cover Binder or Android calls. */
final class RamWorkGate {
    private long generation;
    private long running = -1L;
    private long verifyUntil;
    private boolean navigating;
    private boolean scheduled;
    private boolean deferred;
    private int cancelled, busy, duringHome;

    synchronized void navigationChanged(boolean active) {
        navigating = active;
        invalidate();
    }

    synchronized void invalidate() {
        if (scheduled || running == generation) cancelled++;
        generation++;
        scheduled = false;
        deferred = false;
    }

    synchronized long reserve(long now) {
        if (navigating) {
            duringHome++;
            return -1L;
        }
        if (scheduled || running >= 0 || now < verifyUntil) {
            busy++;
            return -1L;
        }
        scheduled = true;
        return generation;
    }

    // One deferred evaluation may follow an active worker or its verification.
    // Invalidation drops it, so it cannot survive a real app switch.
    synchronized long deferDelay(long ticket, long now) {
        if (!current(ticket) || scheduled || deferred || (running < 0 && now >= verifyUntil)) return -1L;
        deferred = true;
        return Math.max(500L, verifyUntil - now + 50L);
    }

    synchronized boolean consumeDeferred(long ticket) {
        if (!deferred || !current(ticket)) return false;
        deferred = false;
        return true;
    }

    synchronized boolean beginAuto(long ticket) {
        if (!scheduled || !current(ticket) || running >= 0) return false;
        scheduled = false;
        running = ticket;
        return true;
    }

    // A confirmed manual request can supersede a queued evaluation, never an active worker.
    synchronized long beginManual(long snapshot, long now) {
        if (!current(snapshot) || running >= 0 || now < verifyUntil) return -1L;
        invalidate();
        running = generation;
        return running;
    }

    synchronized void sent(long ticket, long until) {
        if (ticket == running && ticket >= 0) verifyUntil = Math.max(verifyUntil, until);
    }

    synchronized void release(long ticket) {
        if (ticket == running) running = -1L;
    }

    synchronized long snapshot() { return navigating ? -1L : generation; }

    synchronized boolean current(long ticket) {
        return !navigating && generation == ticket;
    }

    synchronized String summary() {
        return "Durante HOME " + duringHome + " · ocupadas " + busy + " · invalidadas " + cancelled;
    }
}
