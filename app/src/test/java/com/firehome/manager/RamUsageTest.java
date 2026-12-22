package com.firehome.manager;

import java.util.Arrays;
import java.util.Collections;
import static com.firehome.manager.RamUsage.Event.*;

public final class RamUsageTest {
    public static void main(String[] args) {
        RamUsage usage = new RamUsage();
        usage.record("video", "Player", 1, RESUME);
        usage.record("video", "Player", 2, PAUSE);
        usage.record("video", "Menu", 3, STOP);
        usage.record("music", "Home", 4, STOP);
        usage.record("music", "Audio", 5, SERVICE_START);
        usage.record("music", "Other", 6, SERVICE_STOP);
        assert usage.idleBefore(20).isEmpty();
        usage.record("video", "Player", 10, STOP);
        usage.record("music", "Audio", 11, SERVICE_STOP);
        assert usage.idleBefore(10).isEmpty();
        assert usage.idleBefore(11).equals(Collections.singletonList("video"));
        assert usage.idleBefore(12).equals(Arrays.asList("video", "music"));
        usage.record("video", "Details", 22, RESUME);
        usage.record("video", "Menu", 23, STOP);
        usage.record("music", "Audio", 24, SERVICE_START);
        assert usage.idleBefore(40).isEmpty();

        RamUsage partial = new RamUsage();
        partial.record("missing", null, 1, RESUME);
        partial.record("missing", "Menu", 2, STOP);
        partial.record("tie", "Player", 3, RESUME);
        partial.record("tie", "Player", 3, STOP);
        partial.record("clock", "Main", 5, RESUME);
        partial.record("clock", "Main", 4, STOP);
        partial.record("service", "Worker", 6, SERVICE_STOP);
        partial.record("pause", "Screen", 8, PAUSE);
        assert partial.idleBefore(50).isEmpty();
        partial.record("z", "Home", 10, STOP);
        partial.record("a", "Home", 10, STOP);
        assert partial.idleBefore(50).equals(Arrays.asList("a", "z"));
        RamScanHistory scans = new RamScanHistory();
        scans.begin(1200L);
        scans.add("music", 24000);
        scans.add("video", 0);
        assert scans.priorKb("music", 11200L) == 24000;
        assert scans.elapsedSeconds(11200L) == 10;
        assert scans.priorKb("music", 900L) == 0;
        assert scans.priorKb("video", 11200L) == 0;
        scans.begin(11200L);
        for (int i = 0; i < 100; i++) scans.add("app" + i, 5000);
        assert scans.priorKb("music", 12200L) == 0;
        assert scans.priorKb("app47", 12200L) == 5000;
        assert scans.priorKb("app48", 12200L) == 0;
        System.out.println("RamUsageTest: OK");
    }
}
