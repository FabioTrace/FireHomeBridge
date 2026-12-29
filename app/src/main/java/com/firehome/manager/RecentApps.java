package com.firehome.manager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable most-recent-first snapshot. The first slot is also the legacy preference. */
final class RecentApps {
    final List<String> packages;

    RecentApps(String... slots) {
        List<String> ordered = new ArrayList<>(3);
        for (String pkg : slots) {
            if (pkg != null && !pkg.trim().isEmpty() && !ordered.contains(pkg)) ordered.add(pkg);
            if (ordered.size() == 3) break;
        }
        packages = Collections.unmodifiableList(ordered);
    }

    String slot(int index) { return index < packages.size() ? packages.get(index) : null; }

    RecentApps opened(String pkg) {
        if (pkg == null || pkg.trim().isEmpty() || pkg.equals(slot(0))) return this;
        return new RecentApps(pkg, slot(0), slot(1), slot(2));
    }

    RecentApps removed(String pkg) {
        if (pkg == null || !packages.contains(pkg)) return this;
        return new RecentApps(pkg.equals(slot(0)) ? null : slot(0),
                pkg.equals(slot(1)) ? null : slot(1), pkg.equals(slot(2)) ? null : slot(2));
    }

    boolean protects(String pkg) {
        return pkg != null && (pkg.equals(slot(0)) || packages.contains(pkg));
    }
}
