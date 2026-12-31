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
        assert h.check(LAUNCHER, 3550) == AGAIN;
        assert h.check(LAUNCHER, 4650) == COMPLETE;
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
        e.attempted(1000, 50000);
        assert e.remaining(1100) == 250;
        assert !e.canRepeat(AMAZON_HOME, 50050, 1120, 50120);
        assert !e.canRepeat(UNKNOWN, -1, 1350, 50350);
        assert e.canRepeat(AMAZON_HOME, 50050, 1350, 50350);
        e.attempted(1350, 50350);
        assert !e.canRepeat(AMAZON_HOME, 50050, 1700, 50700);
        e.window(50060, 1600); // same transition, delayed across sources
        assert !e.canRepeat(UNKNOWN, -1, 1700, 50700);
        e.window(50600, 1650);
        assert e.newerWindow(50500, 1700);
        assert e.canRepeat(UNKNOWN, -1, 1700, 50700);
        e.attempted(1700, 50700);
        assert !e.canRepeat(AMAZON_HOME, 50600, 2050, 51050);
        e.window(50900, 2000);
        assert !e.canRepeat(LAUNCHER, 51000, 2050, 51050);
        assert !e.canRepeat(UNKNOWN, -1, 2100, 51100);
        e.window(51200, 2300);
        assert !e.canRepeat(OTHER, 51300, 2400, 51400);
        assert !e.canRepeat(UNKNOWN, -1, 2500, 51500);
        e.window(51600, 2600);
        assert !e.canRepeat(UNKNOWN, -1, 3601, 52601);
        assert !e.canRepeat(AMAZON_HOME, 60000, 3650, 60050); // clock changed
        assert e.canRepeat(AMAZON_HOME, 52500, 3700, 52700);
        e.clear();
        assert !e.canRepeat(UNKNOWN, -1, 3800, 52800);
        System.out.println("HomeRegressionTest: OK");
    }
}
