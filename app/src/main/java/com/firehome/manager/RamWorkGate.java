package com.firehome.manager;

/** One cleanup at a time across both workers. Locks never cover Binder or Android calls. */
final class RamWorkGate {
    private long generation;
    private long running = -1L;
    private long verifyUntil;
    private boolean navigating;
    private boolean scheduled;
    private int cancelled, busy, duringHome;

    synchronized void navigationChanged(boolean active) {
        navigating = active;
        invalidate();
    }

    synchronized void invalidate() {
        if (scheduled || running == generation) cancelled++;
        generation++;
        scheduled = false;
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
