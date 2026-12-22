package com.firehome.manager;

/** Shared between the main thread, legacy Keeper and cleanup workers. Never holds a lock over IPC. */
final class RamWorkGate {
    private long generation;
    private boolean navigating;
    private boolean scheduled;

    synchronized void navigationChanged(boolean busy) {
        navigating = busy;
        invalidate();
    }

    synchronized void invalidate() {
        generation++;
        scheduled = false;
    }

    synchronized long reserve() {
        if (navigating || scheduled) return -1L;
        scheduled = true;
        return generation;
    }

    synchronized void release(long ticket) {
        if (generation == ticket) scheduled = false;
    }

    synchronized long snapshot() {
        return navigating ? -1L : generation;
    }

    synchronized boolean current(long ticket) {
        return !navigating && generation == ticket;
    }
}
