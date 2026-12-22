package com.firehome.manager;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One process list for a whole verification pass. Absence is only an observation. */
final class RamVerification {
    enum Result { ABSENT, SAME_PID, NEW_PID, ACTIVE, UNKNOWN }

    private final Map<String, Set<Integer>> pids = new HashMap<>();
    private final Set<String> active = new HashSet<>();
    private final Set<String> ambiguous = new HashSet<>();
    private final Set<Integer> unidentified = new HashSet<>();
    private boolean visible;
    private boolean incomplete;

    RamVerification(List<String> targets) {
        for (String pkg : targets) pids.put(pkg, new HashSet<Integer>());
    }

    // The caller excludes our own UID. An empty or self-only list cannot establish absence.
    void observe(int pid, boolean background, String[] packages) {
        if (packages == null || packages.length == 0) {
            if (pid > 0) unidentified.add(pid);
            else incomplete = true;
            return;
        }
        for (String pkg : packages) {
            if (pkg == null || pkg.isEmpty()) {
                if (pid > 0) unidentified.add(pid);
                else incomplete = true;
                continue;
            }
            if (pid > 0) visible = true;
            Set<Integer> group = pids.get(pkg);
            if (group == null) continue;
            if (pid <= 0 || packages.length != 1) ambiguous.add(pkg);
            else if (!background) active.add(pkg);
            else group.add(pid);
        }
    }

    static boolean unchanged(Set<Integer> measured, Set<Integer> current) {
        return measured != null && !measured.isEmpty() && measured.equals(current);
    }

    Set<Integer> eligiblePids(String pkg) {
        Set<Integer> group = pids.get(pkg);
        if (group == null || active.contains(pkg) || ambiguous.contains(pkg)
                || incomplete || !Collections.disjoint(group, unidentified)) return Collections.emptySet();
        return Collections.unmodifiableSet(group);
    }

    Result compare(String pkg, Set<Integer> before) {
        Set<Integer> after = pids.get(pkg);
        if (after == null || before == null || before.isEmpty() || !visible
                || ambiguous.contains(pkg)) return Result.UNKNOWN;
        if (active.contains(pkg)) return Result.ACTIVE;
        if (!Collections.disjoint(before, after)) return Result.SAME_PID;
        if (incomplete || !Collections.disjoint(before, unidentified)) return Result.UNKNOWN;
        return after.isEmpty() ? Result.ABSENT : Result.NEW_PID;
    }

    static final class Report {
        private int absent, same, active, unknown;
        final Set<String> restarted = new HashSet<>();

        void add(String pkg, Result result) {
            switch (result) {
                case ABSENT: absent++; break;
                case SAME_PID: same++; break;
                case NEW_PID: restarted.add(pkg); break;
                case ACTIVE: active++; break;
                case UNKNOWN: unknown++; break;
            }
        }

        String summary() {
            int sent = absent + same + active + unknown + restarted.size();
            return "Apps com solicitação enviada: " + sent
                    + (absent > 0 ? " · sem processo visível: " + absent : "")
                    + (same > 0 ? " · com PID mantido: " + same : "")
                    + (!restarted.isEmpty() ? " · com novo PID: " + restarted.size() : "")
                    + (active > 0 ? " · com prioridade elevada: " + active : "")
                    + (unknown > 0 ? " · inconclusivo: " + unknown : "");
        }
    }

    Report report(List<String> sent, Map<String, Set<Integer>> before) {
        Report result = new Report();
        for (String pkg : sent) result.add(pkg, compare(pkg, before.get(pkg)));
        return result;
    }
}
