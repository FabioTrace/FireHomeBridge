package com.firehome.manager;

/** Distinct timestamped HOME input may recover a stalled dispatch; never a delayed duplicate. */
final class HomeInputRecovery {
    private HomeInputRecovery() { }

    static boolean replace(boolean stamped, boolean physical, boolean amazon,
                           boolean launcherConfirmed, boolean stalled, boolean freshInput) {
        return stamped && freshInput && !launcherConfirmed && (amazon || physical && stalled);
    }
}
