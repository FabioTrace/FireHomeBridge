package com.firehome.manager;

import java.util.Collections;
import static com.firehome.manager.RamCleanupPolicy.*;

public final class RamWorkGateTest {
    public static void main(String[] args) {
        RamWorkGate work = new RamWorkGate();
        long manual = work.snapshot();
        long old = work.reserve();
        assert work.current(old) && work.reserve() == -1;
        work.navigationChanged(true);
        work.invalidate(); // preferences cannot unlock an active HOME transaction
        assert !work.current(old) && !work.current(manual);
        assert work.reserve() == -1 && work.snapshot() == -1;
        work.navigationChanged(false);
        long fresh = work.reserve();
        work.release(old);
        assert work.current(fresh) && work.reserve() == -1;
        work.release(fresh);
        assert work.reserve() >= 0;
        work.navigationChanged(false); // user left launcher while a delayed task was queued
        assert !work.current(fresh) && work.reserve() >= 0;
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
        System.out.println("RamWorkGateTest: OK");
    }
}
