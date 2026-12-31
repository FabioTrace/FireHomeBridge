package com.firehome.manager;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import java.util.Objects;

/** Optional API 28 alarm adjustment. Keep the 4.0.0 preference format across updates. */
final class AlarmTuning {
    static final String ALARM_KEY = "alarm_manager_constants";
    private static final String PREFS = "home_alarm_tuning";
    private static final String KEY_ORIGINAL = "original";
    private static final String KEY_MODIFIED = "modified";
    private static final String KEY_HAD_ORIGINAL = "had_original";
    private static final String KEY_CHANGED = "changed";

    private AlarmTuning() { }

    static synchronized boolean isOptimized(Context context) {
        if (context == null || Build.VERSION.SDK_INT != 28) return false;
        try {
            return AlarmRecovery.optimized(new Store(context).read());
        } catch (RuntimeException failure) {
            Log.w(ProductIdentity.LOG_TAG, "Consulta do alarme indisponível");
            return false;
        }
    }

    static synchronized boolean engage(Context context) {
        if (context == null || Build.VERSION.SDK_INT != 28 || !BridgeState.homeEnabled(context)) return false;
        try {
            if (!Guard.isConnected()) return false;
            if (context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) return isOptimized(context);
            if (AlarmRecovery.engage(new Store(context))) return true;
        } catch (RuntimeException failure) {
            Log.w(ProductIdentity.LOG_TAG, "Ajuste do alarme indisponível");
        }
        return false;
    }

    static synchronized void release(Context context) {
        if (context == null) return;
        try {
            if (AlarmRecovery.restore(new Store(context))) return;
        } catch (RuntimeException failure) {
            Log.w(ProductIdentity.LOG_TAG, "Erro ao verificar o alarme");
        }
        Log.w(ProductIdentity.LOG_TAG, "Restauração do alarme pendente. Preserve os dados do aplicativo.");
    }

    static synchronized String describe(Context context) {
        if (context == null) return "Indisponível";
        try {
            Store store = new Store(context);
            AlarmRecovery.Entry pending = store.load();
            if (pending == null) {
                if (Build.VERSION.SDK_INT >= 29) return "Direto (sem alarme neste perfil)";
                if (Build.VERSION.SDK_INT < 28) return "Não aplicável (Keeper no Fire OS 6)";
            }
            String raw = store.read();
            if (pending != null) {
                if (pending.modified.equals(raw)) {
                    return Guard.isConnected() && store.enabled() && Build.VERSION.SDK_INT == 28
                            ? "Otimizado pelo Fire Home Bridge (min_futurity=0)"
                            : "Restauração pendente. Verifique a permissão e preserve os dados.";
                }
                return Objects.equals(pending.original, raw) ? "Original confirmado. Registro pendente."
                        : "Alteração externa detectada. Registro de recuperação preservado.";
            }
            if (AlarmRecovery.optimized(raw)) return "min_futurity=0 externo, sem registro local";
            String value = AlarmConfig.minFuturity(raw);
            return value == null ? "Padrão do sistema" : "min_futurity=" + value;
        } catch (RuntimeException failure) {
            return "Alarme não verificado. Preserve os dados do aplicativo.";
        }
    }

    private static final class Store implements AlarmRecovery.Store {
        private final Context app;
        private final ContentResolver resolver;
        private final SharedPreferences prefs;

        Store(Context context) {
            app = context.getApplicationContext();
            resolver = app.getContentResolver();
            prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        }

        boolean enabled() {
            return app.getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, Context.MODE_PRIVATE)
                    .getBoolean("master_enabled", true);
        }

        @Override public String read() {
            String current = Settings.Global.getString(resolver, ALARM_KEY);
            if (current != null) return current;
            // A failed provider lookup can also return null. Verify absence before accepting it.
            try (Cursor rows = resolver.query(Settings.Global.CONTENT_URI, new String[] {"value"},
                    "name=?", new String[] {ALARM_KEY}, null)) {
                if (rows == null) throw new IllegalStateException("Alarm provider unavailable");
                return rows.moveToFirst() ? rows.getString(0) : null;
            }
        }

        @Override public boolean write(String value) {
            return Settings.Global.putString(resolver, ALARM_KEY, value);
        }

        @Override public AlarmRecovery.Entry load() {
            if (!prefs.getBoolean(KEY_CHANGED, false)) return null;
            if (!prefs.contains(KEY_HAD_ORIGINAL) || !prefs.contains(KEY_ORIGINAL)) {
                throw new IllegalStateException("Incomplete alarm recovery record");
            }
            String raw = prefs.getString(KEY_ORIGINAL, null);
            if (raw == null) throw new IllegalStateException("Missing alarm baseline");
            return new AlarmRecovery.Entry(prefs.getBoolean(KEY_HAD_ORIGINAL, false) ? raw : null,
                    prefs.getString(KEY_MODIFIED, null));
        }

        @Override public boolean save(AlarmRecovery.Entry entry) {
            return prefs.edit()
                    .putString(KEY_ORIGINAL, entry.original == null ? "" : entry.original)
                    .putBoolean(KEY_HAD_ORIGINAL, entry.original != null)
                    .putString(KEY_MODIFIED, entry.modified)
                    .putBoolean(KEY_CHANGED, true).commit();
        }

        @Override public boolean clear() {
            return prefs.edit().remove(KEY_CHANGED).remove(KEY_ORIGINAL)
                    .remove(KEY_MODIFIED).remove(KEY_HAD_ORIGINAL).commit();
        }
    }
}
