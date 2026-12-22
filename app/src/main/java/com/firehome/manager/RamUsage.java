package com.firehome.manager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Conservative activity and foreground service history when process data is hidden. */
final class RamUsage {
    enum Event { RESUME, PAUSE, STOP, SERVICE_START, SERVICE_STOP }
    private static final class State {
        final Set<String> activities = new HashSet<>();
        final Set<String> services = new HashSet<>();
        long last, background;
        boolean uncertain;
    }
    private final Map<String, State> history = new HashMap<>();

    void record(String pkg, String component, long when, Event event) {
        if (pkg == null || pkg.isEmpty()) return;
        State s = history.computeIfAbsent(pkg, key -> new State());
        if (component == null || component.isEmpty() || when <= 0 || when < s.last) {
            s.uncertain = true;
            return;
        }
        boolean sameTime = when == s.last;
        s.last = when;
        switch (event) {
            case RESUME:
                s.activities.add(component);
                break;
            case PAUSE:
                // A paused activity can still be visible in split screen or picture-in-picture.
                s.activities.add(component);
                break;
            case STOP:
                if (sameTime && s.activities.contains(component)) s.uncertain = true;
                s.activities.remove(component);
                s.background = when;
                break;
            case SERVICE_START:
                s.services.add(component);
                break;
            case SERVICE_STOP:
                if (sameTime && s.services.contains(component)) s.uncertain = true;
                s.services.remove(component);
                break;
        }
    }

    List<String> idleBefore(long cutoff) {
        List<String> idle = new ArrayList<>();
        for (Map.Entry<String, State> entry : history.entrySet()) {
            State s = entry.getValue();
            if (!s.uncertain && s.background > 0 && s.last < cutoff
                    && s.activities.isEmpty() && s.services.isEmpty()) idle.add(entry.getKey());
        }
        idle.sort((a, b) -> {
            int age = Long.compare(history.get(a).last, history.get(b).last);
            return age != 0 ? age : a.compareTo(b);
        });
        return idle;
    }
}
