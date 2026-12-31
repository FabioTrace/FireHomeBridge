package com.firehome.manager;

import java.util.Collections;
import static com.firehome.manager.RamCleanupPolicy.*;

public final class RamWorkGateTest {
    public static void main(String[] args) {
        RamWorkGate work = new RamWorkGate();
        long manual = work.snapshot();
        long old = work.reserve(100);
        assert work.current(old) && work.reserve(100) == -1;
        work.navigationChanged(true);
        work.invalidate(); // preferences cannot unlock an active HOME transaction
        assert !work.current(old) && !work.current(manual);
        assert work.reserve(100) == -1 && work.snapshot() == -1;
        work.navigationChanged(false);
        long fresh = work.reserve(100);
        work.release(old);
        assert work.current(fresh) && work.reserve(100) == -1;
        assert work.beginAuto(fresh);
        assert !work.beginAuto(fresh);
        assert work.beginManual(work.snapshot(), 101) == -1;
        work.release(fresh);
        assert work.reserve(100) >= 0;
        work.navigationChanged(false); // user left launcher while a delayed task was queued
        assert !work.current(fresh) && work.reserve(100) >= 0;
        // Manual action supersedes only queued work, including stale callbacks.
        long queued = work.snapshot();
        long selected = work.beginManual(queued, 110);
        assert selected >= 0 && !work.beginAuto(queued);
        assert work.reserve(115) == -1;
        work.release(queued);
        assert work.beginManual(work.snapshot(), 119) == -1;
        work.sent(selected, 4120);
        work.navigationChanged(true);
        work.navigationChanged(false);
        assert !work.current(selected);
        assert work.reserve(4200) == -1; // invalidation does not unlock a running IPC
        work.release(selected);
        assert work.reserve(4119) == -1;
        assert work.beginManual(work.snapshot(), 4119) == -1;
        long next = work.reserve(4120);
        assert next >= 0 && work.beginAuto(next);
        work.sent(next, 8120);
        work.release(next);
        assert work.beginManual(work.snapshot(), 8119) == -1;
        assert work.beginManual(work.snapshot(), 8120) >= 0;

        RamWorkGate deferred = new RamWorkGate();
        long running = deferred.reserve(100);
        assert deferred.beginAuto(running);
        assert deferred.reserve(101) < 0;
        long snapshot = deferred.snapshot();
        assert deferred.deferDelay(snapshot, 101) == RamWorkGate.WAIT_FOR_RELEASE;
        assert deferred.deferDelay(snapshot, 102) == -1;
        assert !deferred.consumeDeferred(snapshot); // worker still running after arbitrary delay
        assert deferred.deferredDelay(snapshot, 8000) == -1;
        assert deferred.release(running) == snapshot;
        assert deferred.deferredDelay(snapshot, 8100) == 0;
        assert deferred.consumeDeferred(snapshot);
        assert !deferred.consumeDeferred(snapshot);
        long reserved = deferred.reserve(8200);
        assert deferred.beginAuto(reserved);
        deferred.sent(reserved, 12200);
        assert deferred.release(reserved) == -1;
        snapshot = deferred.snapshot();
        assert deferred.deferDelay(snapshot, 8300) == 3950;
        deferred.navigationChanged(true);
        deferred.navigationChanged(false);
        assert !deferred.consumeDeferred(snapshot);
        long newSnapshot = deferred.snapshot();
        assert deferred.deferDelay(newSnapshot, 8400) == 3850;
        assert deferred.reserve(12250) == newSnapshot; // newer evaluation supersedes old deferral
        assert !deferred.consumeDeferred(newSnapshot);

        RamDecisions decisions = new RamDecisions();
        decisions.record("HOME", RamDecisions.Reason.NORMAL);
        decisions.record("HOME", RamDecisions.Reason.NORMAL);
        decisions.record("Sistema", RamDecisions.Reason.RELIEVED);
        assert decisions.summary().contains("sem pressão 2");
        assert decisions.summary().contains("pressão cessou 1");
        assert underPressure(false, 220, 220) && !underPressure(false, 221, 220);
        assert underPressure(true, 221, 220);
        assert stillEligible(400, TIER_CACHED, false);
        assert !stillEligible(300, TIER_CACHED, false);
        assert !stillEligible(400, TIER_CACHED, true);
        assert !stillEligible(100, TIER_SERVICE, false);
        assert RamVerification.unchanged(Collections.singleton(31), Collections.singleton(31));
        assert !RamVerification.unchanged(Collections.singleton(31), Collections.singleton(32));
        assert !RamVerification.unchanged(Collections.emptySet(), Collections.emptySet());
        assert !RamVerification.unchanged(Collections.singleton(31), Collections.emptySet());
        RamWorkGate pause = new RamWorkGate();
        long pausedQueued = pause.reserve(100);
        assert pausedQueued >= 0;
        pause.setPaused(true);
        assert !pause.current(pausedQueued) && !pause.beginAuto(pausedQueued);
        assert pause.reserve(500) < 0 && pause.snapshot() < 0;
        assert pause.beginManual(pausedQueued, 500) < 0;
        pause.navigationChanged(false);
        assert pause.reserve(600) < 0;
        pause.setPaused(false);
        long resumedTicket = pause.reserve(700);
        assert resumedTicket >= 0 && resumedTicket != pausedQueued && pause.beginAuto(resumedTicket);
        pause.setPaused(true);
        assert !pause.current(resumedTicket) && pause.release(resumedTicket) == -1;
        pause.setPaused(false);
        assert pause.reserve(800) >= 0;
        System.out.println("RamWorkGateTest: OK");
    }
}
