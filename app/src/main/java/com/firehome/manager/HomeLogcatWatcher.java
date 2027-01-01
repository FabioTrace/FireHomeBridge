package com.firehome.manager;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import android.util.Log;
import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * Lightweight in-process HOME observer hosted by the system-bound AccessibilityService.
 * It intentionally is not an Android Service/foreground service: this avoids Android 12+
 * background-FGS start restrictions, Android 14 special-use FGS policy and the
 * persistent service notification. A logcat utility child process is still used while
 * observation is enabled. The observer exists only while Guard is connected and READ_LOGS is granted.
 */
final class HomeLogcatWatcher {
    static final String ACTION_HOME_SIGNAL = "com.firehome.manager.action.EARLY_HOME_SIGNAL";
    static final String ACTION_RESTART = "com.firehome.manager.action.RESTART_HOME_WATCH";
    static final String ACTION_START = "com.firehome.manager.action.START_HOME_WATCH";
    static final String ACTION_STOP = "com.firehome.manager.action.STOP_HOME_WATCH";
    // Persisted preference file name from earlier releases; do not change the value.
    static final String LEGACY_PREFS = "bridge_controls";
    static final String KEY_WATCH_ENABLED = "logcat_watch_enabled";
    static final String KEY_WINDOWS_CHANGED_ENABLED = "windows_changed_enabled";
    static final String INTERNAL_PERMISSION = "com.firehome.manager.permission.INTERNAL";
    private static final String TAG = ProductIdentity.LOG_TAG;
    private static final long MIN_SIGNAL_INTERVAL_MS = HomeRequestGate.EARLY_DEBOUNCE_MS;
    private static final ReaderSession SESSION = new ReaderSession();
    private static volatile Process process;
    private static volatile Thread reader;
    private static volatile HomeLogParser.ResumeHint resumeHint;

    static boolean amazonAfter(long since, long wall) {
        HomeLogParser.ResumeHint hint = resumeHint;
        return hint != null && SESSION.running() && hint.amazonAfter(since, wall);
    }

    static boolean projectivyAfter(long since, long wall) {
        HomeLogParser.ResumeHint hint = resumeHint;
        return hint != null && SESSION.running() && hint.projectivyAfter(since, wall);
    }

    private HomeLogcatWatcher() { }

    static boolean canRead(Context context) {
        return context.checkSelfPermission("android.permission.READ_LOGS") == PackageManager.PERMISSION_GRANTED;
    }

    static void start(Context context, boolean restart) {
        if (context == null || !BridgeState.homeEnabled(context)) return;
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        synchronized (SESSION) {
            if (!canRead(app)) {
                stopReaderLocked();
                SESSION.stop("Aguardando permissão READ_LOGS");
                Log.w(TAG, "homewatch: READ_LOGS não concedida; fallback de Acessibilidade permanece ativo");
                return;
            }
            if (SESSION.running() && !restart) return;
            stopReaderLocked();
            final long token = SESSION.start(SystemClock.elapsedRealtimeNanos());
            Log.i(TAG, "homewatch: leitor em processo Guard ativo; READ_LOGS concedida");
            Thread thread = new Thread(() -> readLoop(app, token), "PB-HomeLogcat-" + token);
            thread.setDaemon(true);
            reader = thread;
            thread.start();
        }
    }

    static void stop() {
        synchronized (SESSION) { stopReaderLocked(); }
    }

    static boolean currentReader(long token) { return SESSION.current(token); }

    static boolean observing() { return SESSION.running(); }

    static String diagnostics() { return SESSION.summary(); }

    static void delivered(Intent intent, long readAt, long now) {
        SESSION.delivered(intent.getLongExtra("reader_session", 0L), readAt, now);
    }

    static String status() { return SESSION.status(); }

    static boolean accepts(Intent intent, long readAt, long now) {
        return SESSION.accepts(intent.getLongExtra("reader_session", 0L), readAt, now);
    }

    private static void stopReaderLocked() {
        SESSION.stop("Desativado");
        resumeHint = null;
        Process currentProcess = process;
        process = null;
        try { if (currentProcess != null) currentProcess.destroy(); } catch (Throwable ignored) { }
        Thread currentReader = reader;
        reader = null;
        if (currentReader != null && currentReader != Thread.currentThread()) currentReader.interrupt();
    }

    private static void readLoop(Context app, long token) {
        long lastSignal = 0L;
        int consecutiveFailures = 0;
        while (SESSION.current(token)) {
            Process child = null;
            try {
                ProcessBuilder pb = new ProcessBuilder("logcat", "-b", "system", "-v", "threadtime",
                        "-v", "epoch", "-v", "uid", "-T", "1",
                        "ActivityManager:I", "ActivityTaskManager:I", "*:S");
                if (android.os.Build.VERSION.SDK_INT == 28) {
                    pb.command().addAll(3, java.util.Arrays.asList("-b", "events"));
                    pb.command().add(pb.command().size() - 1, "am_resume_activity:I");
                }
                long firstLineFloor = System.currentTimeMillis();
                HomeLogParser.ResumeHint hint = new HomeLogParser.ResumeHint();
                child = pb.redirectErrorStream(true).start();
                synchronized (SESSION) {
                    if (!SESSION.current(token)) break;
                    process = child;
                    resumeHint = hint;
                    SESSION.update(token, "Leitor iniciado · aguardando sinal HOME");
                }
                BufferedReader in = new BufferedReader(new InputStreamReader(child.getInputStream(), "UTF-8"));
                String line;
                while (SESSION.current(token) && (line = in.readLine()) != null) {
                    if (!SESSION.current(token)) break;
                    HomeLogParser.Entry entry = HomeLogParser.parse(line);
                    long floor = firstLineFloor;
                    firstLineFloor = 0L;
                    boolean resume = entry != null && "am_resume_activity".equals(entry.tag);
                    if (!resume && !HomeLogParser.isAmazonHomeStart(entry)) continue;
                    // Fire OS may keep an existing logcat stream open after revocation.
                    if (!canRead(app)) {
                        stopAfterFailure(token, "READ_LOGS revogada; usando acessibilidade");
                        Log.w(TAG, "homewatch: READ_LOGS revogada; usando acessibilidade");
                        return;
                    }
                    if (resume) {
                        if (!hint.observe(entry)) continue;
                        if (ReaderSession.timely(entry.epochSeconds, System.currentTimeMillis(), floor))
                            Guard.postProjectivyResume(token, Math.round(entry.epochSeconds * 1000.0));
                        continue;
                    }
                    hint.homeStarted();
                    if (isSettingsOnlyCaller(app, entry.callerUid)) continue;
                    if (!ReaderSession.timely(entry.epochSeconds, System.currentTimeMillis(), floor)) {
                        SESSION.dropped(token, false);
                        continue;
                    }
                    if (!SESSION.current(token)) break;
                    long now = SystemClock.elapsedRealtime();
                    if (now - lastSignal < MIN_SIGNAL_INTERVAL_MS) {
                        SESSION.dropped(token, true);
                        continue;
                    }
                    lastSignal = now;
                    Intent signal = new Intent(ACTION_HOME_SIGNAL).setPackage(app.getPackageName());
                    signal.putExtra("source", "activity-manager-log");
                    signal.putExtra("reader_session", token);
                    signal.putExtra("elapsed", now);
                    signal.putExtra("log_epoch", entry.epochSeconds);
                    signal.putExtra("writer_uid", entry.writerUid);
                    signal.putExtra("caller_uid", entry.callerUid);
                    signal.putExtra("component", entry.component);
                    if (!SESSION.current(token)) break;
                    if (!Guard.postReaderSignal(signal)) app.sendBroadcast(signal, INTERNAL_PERMISSION);
                    SESSION.update(token, "HOME antecipado detectado");
                    Log.i(TAG, "homewatch: HOME antecipado validado; writerUid=" + entry.writerUid
                            + " callerUid=" + entry.callerUid + " component=" + entry.component);
                }
                if (!SESSION.current(token)) break;
                int exitCode = child.waitFor();
                if (!SESSION.current(token)) break;
                consecutiveFailures++;
                String detail = "logcat encerrou com código " + exitCode;
                Log.w(TAG, "homewatch: " + detail + "; tentativa " + consecutiveFailures + "/3");
                if (consecutiveFailures >= 3) {
                    stopAfterFailure(token, detail + "; fallback de Acessibilidade ativo");
                    break;
                }
                SESSION.update(token, detail + "; tentando reiniciar o leitor");
            } catch (InterruptedException interrupted) {
                if (SESSION.current(token)) {
                    Thread.currentThread().interrupt();
                    stopAfterFailure(token, "leitor interrompido; fallback de Acessibilidade ativo");
                }
                break;
            } catch (Exception failure) {
                if (!SESSION.current(token)) break;
                consecutiveFailures++;
                Log.w(TAG, "homewatch: falha " + consecutiveFailures + "/3 ao iniciar/ler logcat", failure);
                if (consecutiveFailures >= 3) {
                    stopAfterFailure(token, "falha repetida no logcat; fallback de Acessibilidade ativo");
                    break;
                }
                SESSION.update(token, "falha no logcat; tentando novamente (" + consecutiveFailures + "/3)");
            } finally {
                if (child != null) {
                    try { child.destroy(); } catch (Throwable ignored) { }
                    synchronized (SESSION) { if (process == child) process = null; }
                }
            }
            if (SESSION.current(token)) {
                try { Thread.sleep(650L); }
                catch (InterruptedException interrupted) {
                    if (SESSION.current(token)) {
                        Thread.currentThread().interrupt();
                        stopAfterFailure(token, "leitor interrompido; fallback de Acessibilidade ativo");
                    }
                    break;
                }
            }
        }
    }

    private static void stopAfterFailure(long token, String message) {
        synchronized (SESSION) {
            if (SESSION.current(token)) SESSION.stop(message);
        }
    }

    private static boolean isSettingsOnlyCaller(Context app, int uid) {
        if (uid <= HomeLogParser.SYSTEM_UID) return false;
        try {
            return HomeLogParser.isSettingsOnlyCaller(uid, app.getPackageManager().getPackagesForUid(uid));
        } catch (Throwable lookupFailure) {
            Log.w(TAG, "homewatch: não foi possível mapear UID chamador " + uid + "; mantendo o sinal", lookupFailure);
            return false;
        }
    }
}
