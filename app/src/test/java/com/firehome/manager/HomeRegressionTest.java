package com.firehome.manager;

import static com.firehome.manager.HomeRequestGate.SignalKind.*;
import static com.firehome.manager.HomeTransaction.Top.*;
import static com.firehome.manager.HomeTransaction.Check.*;

/** Deterministic reproductions of the HOME/rollback failure paths. */
public final class HomeRegressionTest {
    public static void main(String[] args) {
        HomeTransaction h = new HomeTransaction();
        assert h.request(1000, 50000, EARLY, false, true);
        for (long delta : new long[]{80, 349, 350, 600, 1100, 1501, 2000}) {
            assert !h.request(1000 + delta, 50000 + delta, EARLY, false, false);
            assert !h.request(1000 + delta, 50000 + delta, WINDOW, false, false);
            assert !h.request(1000 + delta, 50000 + delta, EARLY, false, true);
            assert h.pending() && h.sinceWall() == 50000;
        }
        assert h.arrived(52020);
        assert h.navigating(3050, 52050);
        assert !h.busy() && !h.currentLog(3051, 52000, 3070, 52070);
        assert h.request(3100, 52100, EARLY, true, true);
        assert h.checking() && !h.pending();
        assert !h.request(3300, 52300, EARLY, true, true);
        assert h.check(LAUNCHER, 3550) == COMPLETE;
        assert !h.busy();

        // A genuine Amazon window inside the previous early suppression window.
        h = new HomeTransaction();
        assert h.request(1000, 50000, EARLY, false, true);
        assert h.arrived(50100);
        assert h.trailingWindow(1200);
        assert !h.request(1200, 50200, WINDOW, true, false);
        assert h.request(1201, 50201, CONFIRMED_WINDOW, true, false);
        assert h.pending() && !h.request(1500, 50500, CONFIRMED_WINDOW, false, false);
        assert h.arrived(50600);
        assert h.navigating(1650, 50650);
        assert h.check(AMAZON_HOME, 2000) == IGNORE;
        assert h.request(2050, 51050, EARLY, false, true);

        // Unknown is not permission to re-open; each new Amazon observation
        // authorizes one attempt, and user/launcher evidence wins.
        HomeRetryEvidence e = new HomeRetryEvidence();
        assert !e.canRepeat(UNKNOWN, -1, 1000);
        assert e.canRepeat(AMAZON_HOME, 50100, 1100);
        assert !e.canRepeat(AMAZON_HOME, 50100, 1220);
        e.window(1300);
        assert e.canRepeat(UNKNOWN, -1, 1420);
        assert !e.canRepeat(UNKNOWN, -1, 1500);
        e.window(1600);
        assert !e.canRepeat(LAUNCHER, 50600, 1700);
        assert !e.canRepeat(UNKNOWN, -1, 1800);
        e.window(1900);
        assert !e.canRepeat(OTHER, 50700, 2000);
        assert !e.canRepeat(UNKNOWN, -1, 2100);
        e.window(2200);
        assert !e.canRepeat(UNKNOWN, -1, 2851);
        assert e.canRepeat(AMAZON_HOME, 50800, 3000);
        e.clear();
        assert !e.canRepeat(UNKNOWN, -1, 3100);
        System.out.println("HomeRegressionTest: OK");
    }
}
