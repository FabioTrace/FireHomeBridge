package com.firehome.manager;

import static com.firehome.manager.HomeEvidence.Destination.*;

public final class HomeEvidenceTest {
    public static void main(String[] args) {
        String a = "tv.launcher", b = "tv.backup";
        assert HomeEvidence.identify(null, a, b) == UNKNOWN;
        assert HomeEvidence.identify("", a, b) == UNKNOWN;
        assert HomeEvidence.identify(a, a, b) == PRIMARY;
        assert HomeEvidence.identify(a, a, a) == PRIMARY;
        assert HomeEvidence.identify(b, a, b) == FALLBACK;
        assert HomeEvidence.identify(a + ".helper", a, b) == OTHER;
        HomeEvidence events = new HomeEvidence(100L);
        events.record(99L, a, "Home", true);
        assert events.top() == null;
        events.record(105L, a, "Home", true);
        events.record(104L, b, "Home", true);
        events.record(106L, b, "Player", false);
        assert events.top()[0].equals(a);
        events.record(107L, a, "Home", false);
        assert events.top() == null;
        events.record(108L, a, "Home", true);
        events.record(109L, a, "Second", true);
        events.record(110L, a, "Home", false);
        assert events.top()[1].equals("Second");
        events.record(112L, b, "BackupHome", true);
        assert HomeEvidence.identify(events.top()[0], a, b) == FALLBACK;
        System.out.println("HomeEvidenceTest: OK");
    }
}
