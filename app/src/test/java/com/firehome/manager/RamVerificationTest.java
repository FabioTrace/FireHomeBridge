package com.firehome.manager;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import static com.firehome.manager.RamVerification.Result.*;

public final class RamVerificationTest {
    public static void main(String[] args) {
        List<String> apps = Arrays.asList("video", "music", "other");
        Set<Integer> old = Collections.singleton(52);
        RamVerification sample = new RamVerification(apps);
        assert sample.compare("video", old) == UNKNOWN;
        assert sample.eligiblePids("video").isEmpty();
        sample.observe(10, false, new String[]{"launcher"});
        assert sample.compare("video", old) == ABSENT;
        assert sample.compare("video", null) == UNKNOWN;
        assert sample.compare("missing", old) == UNKNOWN;
        sample.observe(60, true, new String[]{"video"});
        assert sample.compare("video", old) == NEW_PID;
        assert sample.eligiblePids("video").contains(60);
        RamVerification.Report report = sample.report(apps, Collections.singletonMap("video", old));
        assert report.restarted.equals(Collections.singleton("video"));
        assert report.summary().contains("inconclusivo: 2");
        sample.observe(52, true, new String[]{"video"});
        assert sample.compare("video", old) == SAME_PID;
        sample.observe(53, false, new String[]{"video"});
        assert sample.compare("video", old) == ACTIVE;
        assert sample.eligiblePids("video").isEmpty();
        sample.observe(65, true, new String[]{"music", "other"});
        assert sample.compare("music", old) == UNKNOWN;
        assert sample.eligiblePids("other").isEmpty();
        RamVerification partial = new RamVerification(apps);
        partial.observe(10, false, new String[]{"launcher"});
        partial.observe(52, true, null);
        assert partial.compare("video", old) == UNKNOWN;
        partial.observe(56, true, new String[]{"video"});
        assert partial.compare("video", old) == UNKNOWN;
        partial.observe(-1, true, new String[]{"other"});
        assert partial.compare("other", old) == UNKNOWN;
        System.out.println("RamVerificationTest: OK");
    }
}
