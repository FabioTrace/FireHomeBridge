package com.firehome.manager;

import static com.firehome.manager.HomeRequestGate.SignalKind.*;
import static com.firehome.manager.HomeTransaction.Check.*;
import static com.firehome.manager.HomeTransaction.Top.*;

/** Synthetic event orderings. No assumption that a window identifies a physical press. */
public final class HomeTransactionTest {
    public static void main(String[] args) {
        HomeTransaction passive = new HomeTransaction();
        assert passive.candidateDelay(150, false) == 120;
        assert passive.request(1000, 50000, EARLY, true, false);
        assert passive.candidateDelay(50, false) == 70;
        assert passive.candidateDelay(150, false) == 0;
        assert passive.candidateDelay(150, true) == 120;
        assert arrived().candidateDelay(150, false) == 120;

        HomeTransaction selected = arrived();
        assert selected.check(OTHER, 3200, 52200, 50200) == LEAVE;
        assert !selected.currentLog(3300, 50199, 3300, 52300);
        assert !selected.currentLog(3300, 50200, 3300, 52300);
        assert selected.currentLog(1500, 50201, 3300, 52300);
        assert selected.currentLog(3300, 50199, 3300, 55300); // clock changed
        assert selected.signals().contains("escolha 2)");
        selected.reset();
        assert selected.currentLog(3300, 50199, 3300, 52300);
        // A trailing window, then either a new press or independent foreground evidence.
        HomeTransaction first = arrived();
        assert !first.start(1200, 50200, WINDOW, false);
        assert first.checking() && !first.pending() && first.sinceWall() == 50100;
        assert first.start(1370, 50370, EARLY, false);
        assert first.check(AMAZON_HOME, 1550) == IGNORE;
        assert first.pending() && first.sinceWall() == 50370;

        HomeTransaction second = arrived();
        assert !second.start(1300, 50300, WINDOW, false);
        assert second.check(AMAZON_HOME, 1550) == RECOVER;
        assert second.start(1550, 50550, RECOVERY, false);
        assert !second.start(1551, 50551, RECOVERY, false);
        assert second.arrived(50600);
        assert second.check(UNKNOWN, 2050) == AGAIN;
        assert second.check(LAUNCHER, 3150) == COMPLETE;
        assert !second.busy() && second.confirmed();

        // Controls without another press. A discarded window alone never reopens HOME.
        for (long delta : new long[]{150, 380, 810, 1499}) {
            HomeTransaction h = arrived();
            if (delta >= 550) assert h.check(LAUNCHER, 1550) == AGAIN;
            assert !h.start(1000 + delta, 50000 + delta, WINDOW, false);
            assert !h.arrived(51900);
            if (delta < 550) assert h.check(LAUNCHER, 1550) == AGAIN;
            assert h.check(UNKNOWN, 2650) == COMPLETE;
            assert !h.busy() && h.check(AMAZON_HOME, 2700) == IGNORE;
        }

        HomeTransaction h = new HomeTransaction();
        assert h.start(1000, 50000, EARLY, false);
        assert !h.start(1074, 50074, EARLY, false);
        assert !h.start(1340, 50340, WINDOW, false);
        assert h.ignoreWindow(1349, false, false) && !h.ignoreWindow(1350, false, false);
        assert h.ignoreWindow(2199, false, true) && !h.ignoreWindow(2200, false, true);
        assert !h.overdue(9999) && h.overdue(10000);
        h.expire();
        assert !h.arrived(59001) && !h.pending();
        assert h.results().contains("Expiradas 1");

        h = arrived();
        assert h.ignoreWindow(1210, true, false);
        assert !h.ignoreWindow(1210, false, false);
        h.leave(1210);
        assert !h.currentReading(1209) && h.currentReading(1211);
        assert h.check(AMAZON_HOME, 1550) == IGNORE;
        assert !h.start(1250, 50250, WINDOW, false);
        assert !h.busy() && h.start(1280, 50280, EARLY, false);
        h.reset(); // pause
        assert !h.busy() && !h.arrived(50300);
        assert h.start(1281, 50281, EARLY, true);
        assert h.check(OTHER, 1731) == LEAVE;
        assert !h.busy() && !h.currentReading(1700);

        h = new HomeTransaction();
        assert h.start(1000, 50000, EARLY, true);
        assert h.check(UNKNOWN, 1450) == COMPLETE;
        assert !h.confirmed();
        assert h.start(2500, 51500, WINDOW, false);
        assert h.arrived(51600);
        assert h.confirmed();
        h.reset();
        assert h.check(AMAZON_HOME, 1550) == IGNORE;
        assert h.start(2000, 51000, WINDOW, false);
        assert !h.start(2074, 51074, WINDOW, false);
        assert h.start(2075, 51075, WINDOW, false);
        assert h.arrived(51100);
        for (long now = 2600; now <= 3600; now += 500) {
            assert h.check(AMAZON_HOME, now) == RECOVER;
            assert h.start(now, 49000 + now, RECOVERY, false);
            assert h.arrived(49040 + now);
        }
        assert h.check(AMAZON_HOME, 4100) == RECOVER;
        assert !h.start(4100, 53100, RECOVERY, false);
        assert !h.busy() && h.start(4101, 53101, EARLY, false);
        assert h.checks().contains("bloqueadas 1");
        System.out.println("HomeTransactionTest: OK");
    }

    private static HomeTransaction arrived() {
        HomeTransaction h = new HomeTransaction();
        assert h.start(1000, 50000, EARLY, false);
        assert h.arrived(50100);
        HomeEvidence events = new HomeEvidence(h.sinceWall());
        events.record(50099, "system", "Home", true);
        assert events.top() == null;
        return h;
    }
}
