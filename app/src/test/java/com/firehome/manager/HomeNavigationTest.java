package com.firehome.manager;

import static com.firehome.manager.HomeRequestGate.SignalKind.*;
import static com.firehome.manager.HomeTransaction.Top.*;
import static com.firehome.manager.HomeTransaction.Check.*;

public final class HomeNavigationTest {
    public static void main(String[] args) {
        HomeTransaction h = new HomeTransaction();
        assert h.request(1000, 50000, EARLY, false, false);
        assert !h.request(1150, 50150, EARLY, false, false);
        assert !h.request(1210, 50210, WINDOW, false, false);
        assert h.pending() && h.sinceWall() == 50000;
        assert !h.currentLog(1210, 49999, 1220, 50220);
        assert h.arrived(50250);
        for (int delta : new int[]{100, 200, 300}) {
            assert !h.request(1250 + delta, 50250 + delta, EARLY, true, false);
            assert !h.request(1250 + delta, 50250 + delta, EARLY, true, true);
            assert h.checking() && !h.pending() && h.sinceWall() == 50250;
        }
        assert h.check(LAUNCHER, 1700) == AGAIN;
        assert h.navigating(1750, 50750);
        assert !h.busy() && !h.navigating(1800, 50800);
        assert !h.currentLog(1749, 50748, 1810, 50810);
        assert !h.currentLog(1755, 50744, 1810, 50810);
        assert h.currentLog(1800, 50790, 1810, 50810);
        assert h.currentLog(1800, 100, 1810, 105); // changed clock
        assert h.check(AMAZON_HOME, 2800) == IGNORE;
        assert h.request(3000, 52000, EARLY, true, true) && h.checking();
        assert !h.request(3100, 52100, EARLY, true, false);
        assert !h.pending() && h.checking();
        assert h.check(UNKNOWN, 3550) == AGAIN;
        assert h.check(UNKNOWN, 4650) == COMPLETE && !h.busy();
        assert h.request(4700, 53700, EARLY, true, false);
        assert h.request(4800, 53800, WINDOW, true, false); // real window without usage
        assert h.pending() && h.navigating(4810, 53810);
        assert !h.pending() && !h.checking();
        assert h.request(4900, 53900, EARLY, false, true);
        assert !h.request(5030, 54030, EARLY, false, true); // same destination, one in-flight budget
        assert h.arrived(54200);
        assert h.check(AMAZON_HOME, 5650) == RECOVER;
        assert h.request(5650, 54650, RECOVERY, false, false);
        assert h.pending();
        HomeEvidence log = new HomeEvidence(0);
        log.record(110, "home", "main", true);
        log.record(120, "old", "old", false);
        assert log.foregroundTime() == 110;
        log.record(130, "home", "main", false);
        assert log.foregroundTime() < 0 && log.top() == null;
        System.out.println("HomeNavigationTest: OK");
    }
}
