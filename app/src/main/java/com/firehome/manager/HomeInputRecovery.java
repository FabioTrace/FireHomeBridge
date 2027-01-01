package com.firehome.manager;

/** Distinct timestamped HOME input may recover a stalled dispatch; never a delayed duplicate. */
final class HomeInputRecovery {
    private HomeInputRecovery() { }

    // START is not a physical key. Only the exact, recent Fire OS HOME route
    // can override cached launcher visibility. Keep all other signals passive.
    static boolean systemHome(int sdk, int caller, String component, long emitted,
                              long wall, long lastTargetWall) {
        if (sdk != 28 || caller != 1000 || emitted <= 0 || emitted <= lastTargetWall
                || wall < emitted || wall - emitted > HomeRetryEvidence.CONFIRM_MS) return false;
        return "com.amazon.tv.launcher/.ui.HomeActivity_vNext".equals(component)
                || "com.amazon.tv.launcher/.ui.HomeActivity".equals(component);
    }

    static boolean replace(boolean stamped, boolean physical, boolean amazon,
                           boolean launcherConfirmed, boolean stalled, boolean freshInput) {
        return stamped && freshInput && !launcherConfirmed && (amazon || physical && stalled);
    }
}
