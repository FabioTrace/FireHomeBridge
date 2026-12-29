package com.firehome.manager;

import java.util.Arrays;

public final class RecentAppsTest {
    public static void main(String[] args) {
        RecentApps old = new RecentApps("a", null, "");
        assert old.opened("a") == old && old.opened(null) == old;
        RecentApps list = old.opened("b").opened("c").opened("a");
        assert list.packages.equals(Arrays.asList("a", "c", "b"));
        assert old.packages.size() == 1;
        assert list.protects("a") && list.protects("b") && list.protects("c");
        assert !list.protects("fourth") && !list.protects(null);
        RecentApps next = list.opened("d");
        assert next.packages.equals(Arrays.asList("d", "a", "c"));
        assert !next.protects("b") && next.removed("e") == next;
        assert next.removed("d").packages.equals(Arrays.asList("a","c"));
        assert next.removed("a").packages.equals(Arrays.asList("d","c"));
        assert new RecentApps("d", "d", "c").slot(1).equals("c");
        assert new RecentApps(next.slot(0),next.slot(1),next.slot(2)).packages.equals(next.packages);
        RamWorkGate gate = new RamWorkGate();
        long ticket = gate.reserve(1000);
        assert gate.beginAuto(ticket);
        gate.invalidate();
        assert !gate.current(ticket);
        System.out.println("RecentAppsTest: OK");
    }
}
