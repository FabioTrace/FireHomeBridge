package com.firehome.manager;

import android.content.Context;
import android.content.SharedPreferences;

/** A persistent master pause masks automation without rewriting feature preferences. */
final class BridgeState {
    static final String GLOBAL_PAUSED = "global_paused";
    private BridgeState() { }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, Context.MODE_PRIVATE);
    }

    static boolean isPaused(Context context) {
        return context != null && prefs(context).getBoolean(GLOBAL_PAUSED, false);
    }

    static boolean homeConfigured(Context context) {
        return context != null && prefs(context).getBoolean("master_enabled", true);
    }

    static boolean homeEnabled(Context context) {
        return homeConfigured(context) && !isPaused(context);
    }

    static boolean setPaused(Context context, boolean paused) {
        return prefs(context).edit().putBoolean(GLOBAL_PAUSED, paused).commit();
    }
}
