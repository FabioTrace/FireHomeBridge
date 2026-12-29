package com.firehome.manager;

/** Foreground observations from one usage query, delimited by the request's wall clock. */
final class HomeEvidence {
    enum Destination { PRIMARY, FALLBACK, OTHER, UNKNOWN }

    static Destination identify(String pkg, String primary, String fallback) {
        if (pkg == null || pkg.isEmpty()) return Destination.UNKNOWN;
        if (pkg.equals(primary)) return Destination.PRIMARY;
        if (pkg.equals(fallback)) return Destination.FALLBACK;
        return Destination.OTHER;
    }

    private String pkg;
    private String activity;
    private long latest;
    private long foregroundTime;
    long foregroundTime() { return pkg == null ? -1L : foregroundTime; }

    HomeEvidence(long start) { latest = start; }

    void record(long when, String name, String cls, boolean foreground) {
        if (when < latest) return;
        latest = when;
        if (foreground) {
            foregroundTime = when;
            pkg = name;
            activity = cls;
        } else if (pkg != null && pkg.equals(name) && (cls == null || cls.equals(activity))) {
            pkg = null;
            activity = null;
        }
    }

    String[] top() {
        return pkg == null || pkg.isEmpty() ? null : new String[] {pkg, activity};
    }
}
