package com.firehome.manager;

import android.accessibilityservice.AccessibilityService;
import android.app.ActivityOptions;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.provider.Settings;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Bundle;
import android.os.ResultReceiver;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import java.util.Locale;

/**
 * HOME redirection engine for Android-based Fire OS (API 25–36).
 * Combines early ActivityManager logcat observation, system-dialog signals, optional
 * window-change diagnostics and Accessibility recovery. API 28 can use min_futurity=0;
 * API 29+ prefers direct launch. No synthetic overlay or screenshot is inserted.
 */
public final class Guard extends AccessibilityService {
    static final String AMAZON = "com.amazon.tv.launcher";
    private static final String AMAZON_HOME = "com.amazon.tv.launcher.ui.HomeActivity_vNext";
    private static final String AMAZON_HOME_LEGACY = "com.amazon.tv.launcher.ui.HomeActivity";
    private static final String FIRE_HOME_STARTER = "com.amazon.firehomestarter";
    private static final String AMAZON_FALLBACK_HOME = "com.amazon.tv.settings.v2.system.FallbackHome";

    static final String ACTION_TARGET_CHANGED = "com.firehome.manager.action.TARGET_LAUNCHER_CHANGED";
    private static final String PERF_PREFS = "home_performance";
    private static final long TIMING_MAX_MS = 15000L;
    private static final long SETTLE_CHECK_MS = 450L;
    private static final long SETTLE_RECHECK_MS = 1100L;
    private static final long KEY_VERIFY_MS = 350L;
    private static final long AVAILABILITY_TTL_MS = 5000L;

    private static volatile boolean paused;
    private static volatile Guard running;
    private final HomeTransaction home = new HomeTransaction();
    private final HomeForegroundMemo foreground = new HomeForegroundMemo();
    private long firstQueryMs = -1L;
    private long maxQueryMs;
    private long timingStart;
    private enum Outcome {
        IDLE("Aguardando HOME nesta sessão"),
        WAITING("Aguardando confirmação"),
        UNCERTAIN("Inconclusivo · aguardando janela do launcher"),
        OTHER("Outro app em primeiro plano"),
        PRIMARY("Launcher principal observado"),
        FALLBACK("Launcher de recuperação observado"),
        EXPIRED("Inconclusivo · sem confirmação"),
        INTERRUPTED("Inconclusivo · solicitação interrompida");

        final String label;
        Outcome(String label) { this.label = label; }
    }
    private Outcome lastOutcome = Outcome.IDLE;
    private boolean observingAlarm;
    private boolean windowsObserved;

    static volatile long wokeAt;
    // State fields must precede Runnable field initializers that read them.
    private HomeLaunchPolicy launchPolicy;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ContentObserver alarmObserver = new ContentObserver(handler) {
        @Override public void onChange(boolean selfChange) {
            if (running == Guard.this && observingAlarm) updateAlarmPolicy(false);
        }
    };
    private final Runnable retry = this::retryHome;
    private final Runnable settleCheck = this::verifySettled;
    private final Runnable keyVerify = this::verifyKeyLaunch;
    private final Runnable expire = this::expireRequest;
    private final Runnable amazonCheck = this::verifyAmazonCandidate;
    private final HomeRetryEvidence retryEvidence = new HomeRetryEvidence();
    private PendingIntent launchPendingIntent;
    private String cachedPendingKey;
    private boolean keyHomeHandled;
    private boolean retriesEnabled;
    private boolean homeWatchReceiverRegistered;
    private boolean closeDialogsReceiverRegistered;
    private boolean packageReceiverRegistered;
    private static final String CONTROL = "com.firehome.manager.action.ADB_HOME_SESSION";
    private boolean controlRegistered;
    private volatile IBinder control;
    private IBinder.DeathRecipient controlDeath;
    private ResultReceiver controlReply;

    // A diagnostic controller may take over HOME only for its own lifetime.
    // No persisted switch. Keep accessibility and the RAM preferences intact.
    private final BroadcastReceiver sessionReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (running != Guard.this || intent == null || !CONTROL.equals(intent.getAction())
                    || !getPackageName().equals(intent.getPackage()) || paused || !masterEnabled()) return;
            LauncherCatalog.Target target = resolveTarget();
            if (target == null || !LauncherCatalog.DEFAULT_PACKAGE.equals(target.packageName)
                    || !LauncherCatalog.DEFAULT_ACTIVITY.equals(target.activityClass)) return;
            try {
                Bundle extras = intent.getExtras();
                if (extras == null) return;
                IBinder token = extras.getBinder("session");
                ResultReceiver reply = extras.getParcelable("reply");
                if (token == null || reply == null) return;
                IBinder.DeathRecipient died = () -> handler.post(() -> {
                    if (running == Guard.this && control == token) releaseControl(true);
                });
                token.linkToDeath(died, 0);
                control = token;
                controlDeath = died;
                controlReply = reply;
                resetHomeMechanism();
                HomeLogcatWatcher.stop();
                Bundle result = new Bundle();
                result.putBinder("guard", new android.os.Binder());
                reply.send(1, result);
                log("HOME por controlador ADB conectado");
            } catch (android.os.RemoteException | RuntimeException failure) {
                releaseControl(true);
            }
        }
    };

    static boolean controllerActive() {
        Guard current = running;
        return current != null && current.control != null;
    }

    private void releaseControl(boolean resume) {
        IBinder old = control;
        if (old == null) return;
        control = null;
        try { old.unlinkToDeath(controlDeath, 0); } catch (RuntimeException ignored) { }
        try { controlReply.send(0, null); } catch (RuntimeException ignored) { }
        controlReply = null;
        controlDeath = null;
        log("controlador ADB desconectado");
        if (resume) reconcileHome("retorno do controlador");
    }

    private final BroadcastReceiver packageChangeReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getData() == null) return;
            String pkg = intent.getData().getSchemeSpecificPart();
            if (Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction())
                    && !intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) {
                RamGuardian.forgetForegroundApp(context, pkg);
            }
            if (!isLauncher(destination(pkg))) return;
            resetHomeMechanism();
            invalidateTargetCache();
        }
    };

    private final BroadcastReceiver closeDialogsReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!masterEnabled() || intent == null) return;
            String reason = intent.getStringExtra("reason");
            if ("homekey".equals(reason) && getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE).getBoolean("close_dialogs_enabled", true)) {
                requestHome("close-system-dialogs", false);
            }
        }
    };

    // The reader runs in this process. Use the same validation on the main
    // thread without waiting in the system broadcast queue.
    static boolean postReaderSignal(Intent signal) {
        Guard service = running;
        return service != null && service.handler.post(() -> {
            if (running == service && service.homeWatchReceiverRegistered && !paused)
                service.homeWatchReceiver.onReceive(service, signal);
        });
    }

    static void postProjectivyResume(long token, long emitted) {
        Guard service = running;
        if (service == null) return;
        service.handler.post(() -> {
            if (running != service || paused || !HomeLogcatWatcher.currentReader(token)
                    || !service.home.acceptsResume(emitted, System.currentTimeMillis())
                    || !service.masterEnabled()) return;
            LauncherCatalog.Target target = service.resolveTarget();
            if (target == null || !LauncherCatalog.DEFAULT_PACKAGE.equals(target.packageName)
                    || !LauncherCatalog.DEFAULT_ACTIVITY.equals(target.activityClass)) return;
            HomeEvidence.Destination observed = service.destination(target.packageName);
            if (isLauncher(observed) && service.foreground.record(HomeTransaction.Top.LAUNCHER, emitted))
                service.onTargetLauncherVisible("activity-resume", observed);
        });
    }

    private final BroadcastReceiver homeWatchReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (ACTION_TARGET_CHANGED.equals(action)) {
                releaseControl(true);
                resetHomeMechanism();
                invalidateTargetCache();
                if (masterEnabled() && !paused) warmupLaunchPendingIntent();
                log("target launcher updated; cache refreshed");
            } else if ("com.firehome.manager.action.RESTART_GUARD".equals(action)) {
                releaseControl(false);
                if (!masterEnabled()) {
                    paused = true;
                    HomeLogcatWatcher.stop();
                    AlarmTuning.release(Guard.this);
                    applyAlarmTuningState();
                    resetHomeMechanism();
                    return;
                }
                paused = false;
                if (Build.VERSION.SDK_INT == 28) AlarmTuning.engage(Guard.this);
                else AlarmTuning.release(Guard.this);
                resetHomeMechanism();
                applyAlarmTuningState();
                invalidateTargetCache();
                warmupLaunchPendingIntent();
                startHomeWatcher(true);
            } else if ("com.firehome.manager.action.PAUSE_GUARD".equals(action)) {
                releaseControl(false);
                paused = true;
                resetHomeMechanism();
                HomeLogcatWatcher.stop();
                AlarmTuning.release(Guard.this);
                applyAlarmTuningState();
                log("mecanismo pausado pelo gerenciador");
            } else if ("com.firehome.manager.action.RESUME_GUARD".equals(action)) {
                releaseControl(false);
                if (!masterEnabled()) {
                    paused = true;
                    resetHomeMechanism();
                    AlarmTuning.release(Guard.this);
                    applyAlarmTuningState();
                    return;
                }
                paused = false;
                if (Build.VERSION.SDK_INT == 28) AlarmTuning.engage(Guard.this);
                else AlarmTuning.release(Guard.this);
                resetHomeMechanism();
                applyAlarmTuningState();
                invalidateTargetCache();
                warmupLaunchPendingIntent();
                startHomeWatcher(true);
            } else if (HomeLogcatWatcher.ACTION_START.equals(action)) {
                if (masterEnabled()) startHomeWatcher(true);
            } else if (HomeLogcatWatcher.ACTION_STOP.equals(action)) {
                HomeLogcatWatcher.stop();
            } else if (HomeLogcatWatcher.ACTION_HOME_SIGNAL.equals(action) && masterEnabled()) {
                int writerUid = intent.getIntExtra("writer_uid", -1);
                int callerUid = intent.getIntExtra("caller_uid", -1);
                String component = intent.getStringExtra("component");
                long signalElapsed = intent.getLongExtra("elapsed", 0L);
                long now = SystemClock.elapsedRealtime();
                boolean fresh = HomeLogcatWatcher.accepts(intent, signalElapsed, now);
                boolean amazonComponent = component != null && (component.startsWith("com.amazon.tv.launcher/")
                        || component.startsWith("com.amazon.firehomestarter/"));
                if (writerUid != HomeLogParser.SYSTEM_UID || callerUid < 0 || !amazonComponent || !fresh) {
                    home.invalidSignal();
                    log("rejected invalid/stale internal logcat signal");
                    return;
                }
                HomeLogcatWatcher.delivered(intent, signalElapsed, now);
                long emitted = Math.round(intent.getDoubleExtra("log_epoch", 0.0) * 1000.0);
                if (!home.currentLog(signalElapsed, emitted, now, System.currentTimeMillis())) {
                    log("logcat signal rejected by transaction age/choice");
                    return;
                }
                log("received early logcat signal; delivery=" + (now - signalElapsed) + "ms");
                boolean systemHome = HomeInputRecovery.systemHome(Build.VERSION.SDK_INT, callerUid,
                        component, emitted, System.currentTimeMillis(), lastTargetWall);
                requestHome("logcat", false, emitted, systemHome);
            }
        }
    };

    private void invalidateTargetCache() {
        availabilityCheckedAt = 0L;
        resolvedTargetCache = null;
        cachedPendingKey = null;
        launchPendingIntent = null;
    }

    private void warmupLaunchPendingIntent() {
        LauncherCatalog.Target target = resolveTarget();
        if (target != null) {
            obtainLaunchPendingIntent(target);
        }
    }

    private void resetHomeMechanism() {
        home.reset();
        foreground.reset();
        cancelLaunchWork();
        handler.removeCallbacks(settleCheck);
        RamGuardian.navigationChanged(false);
        homeRamBusy = false;
        keyHomeHandled = false;
        targetFront = false;
        lastTargetWall = 0L;
        lastAmazonWindowUptime = 0L;
        clearPendingHomeTiming();
        log("mecanismo HOME reiniciado");
    }

    private boolean masterEnabled() {
        return control == null && BridgeState.homeEnabled(this);
    }

    private String lastAccess;

    static String accessStatus(Context context) {
        StringBuilder missing = new StringBuilder();
        if (context.getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE)
                .getBoolean(HomeLogcatWatcher.KEY_WATCH_ENABLED, true)
                && !HomeLogcatWatcher.canRead(context)) missing.append("READ_LOGS");
        if (Build.VERSION.SDK_INT == 28 && context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            if (missing.length() != 0) missing.append(" · ");
            missing.append("WRITE_SECURE_SETTINGS");
        }
        if (!RamGuardian.hasUsageAccess(context)) {
            if (missing.length() != 0) missing.append(" · ");
            missing.append("acesso ao uso");
        }
        return missing.length() == 0 ? "Concedidos" : "Faltando · " + missing;
    }

    private void reconcileHome(String event) {
        if (running != this || paused || !BridgeState.homeEnabled(this)) return;
        String status = accessStatus(this);
        if (!status.equals(lastAccess)) {
            lastAccess = status;
            log("acessos HOME em " + event + " · " + status);
        }
        if (control != null) return;
        // Re-read the actual alarm state. Never rewrite an external change on wake.
        updateAlarmPolicy(false);
        startHomeWatcher(false);
    }

    static void managerResumed() {
        Guard current = running;
        if (current != null) current.reconcileHome("abertura do gerenciador");
    }

    private void startHomeWatcher(boolean restart) {
        // Fire OS 6/API 25–27 uses Keeper/UsageStats as the legacy fallback. Avoid
        // spawning logcat there: those ROMs do not consistently support the UID/epoch
        // format consumed by HomeLogParser, so this would only add a child process and retries.
        if (Build.VERSION.SDK_INT < 28) {
            HomeLogcatWatcher.stop();
            return;
        }
        if (!masterEnabled() || !getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE)
                .getBoolean(HomeLogcatWatcher.KEY_WATCH_ENABLED, true)) {
            HomeLogcatWatcher.stop();
            return;
        }
        // The watcher is a worker hosted by this system-bound AccessibilityService. It does
        // not start a foreground service, avoiding Android 12+ FGS start restrictions and
        // Android 14+ special-use FGS policy while removing an extra app process/notification.
        if (homeWatchReceiverRegistered) HomeLogcatWatcher.start(this, restart);
        else HomeLogcatWatcher.stop();
    }

    private boolean targetFront;
    private boolean homeRamBusy;
    private long lastTargetWall;
    private long lastForegroundEvidenceWall = -1L;
    private long candidateAmazonUptime;
    private long candidateAmazonWall;
    private long lastAmazonWindowUptime;
    private boolean amazonCandidatePending;
    private boolean candidateRequiresUsage;
    private long latestActivityUptime;
    private long requestedUptime;
    private boolean keyPath;
    private long availabilityCheckedAt;
    private LauncherCatalog.Target resolvedTargetCache;

    private final BroadcastReceiver screenOn = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null || !Intent.ACTION_SCREEN_ON.equals(intent.getAction())) return;
            reconcileHome("despertar");
            if (!masterEnabled() || paused) return;
            wokeAt = SystemClock.elapsedRealtime();
            log("screen on");
            // A wakeup is not another press. Resume only a due retry within the original budget.
            if (home.pending() && !paused && masterEnabled()) {
                if (home.overdue(wokeAt)) expireRequest();
                else if (!keyPath) pump(wokeAt);
            }
        }
    };

    static boolean hasCompetingAccessibilityOverride(Context context) {
        if (context == null || Build.VERSION.SDK_INT < 28) return false;
        LauncherCatalog.Target active = LauncherController.getActiveTarget(context);
        return LauncherController.hasCompetingLauncherAccessibility(context,
                active != null ? active.packageName : LauncherCatalog.DEFAULT_PACKAGE);
    }

    // Called on the application's main thread after the persistent setting changes.
    // The accessibility binding remains intact, so no ADB grant is lost.
    static void syncMasterState(Context context) {
        boolean enabled = BridgeState.homeEnabled(context);
        Guard current = running;
        if (Build.VERSION.SDK_INT < 28) {
            if (enabled && RamGuardian.hasUsageAccess(context)) Keeper.start(context);
            else Keeper.stop(context);
            return;
        }
        if (current == null) {
            if (!enabled) {
                HomeLogcatWatcher.stop();
                cancelPendingLaunch(context);
                AlarmTuning.release(context);
            }
            return;
        }
        paused = !enabled;
        current.releaseControl(false);
        current.resetHomeMechanism();
        if (!enabled) {
            HomeLogcatWatcher.stop();
            if (current.launchPendingIntent != null) current.launchPendingIntent.cancel();
            current.invalidateTargetCache();
            AlarmTuning.release(context);
        } else {
            if (Build.VERSION.SDK_INT == 28) AlarmTuning.engage(context);
            current.invalidateTargetCache();
            current.warmupLaunchPendingIntent();
            current.startHomeWatcher(true);
        }
        current.applyAlarmTuningState();
    }

    static void pause() {
        paused = true;
        Guard current = running;
        if (current != null) current.releaseControl(false);
        if (current != null) current.resetHomeMechanism();
        Keeper.pause();
    }

    static void amazon(Context context) {
        pause();
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setPackage(AMAZON).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            paused = false;
        }
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        running = this;
        if (Build.VERSION.SDK_INT == 28 && !observingAlarm) {
            try {
                getContentResolver().registerContentObserver(
                        Settings.Global.getUriFor(AlarmTuning.ALARM_KEY), false, alarmObserver);
                observingAlarm = true;
            } catch (RuntimeException unavailable) {
                Log.w(ProductIdentity.LOG_TAG, "Não foi possível observar mudanças do alarme");
            }
        }
        boolean enabled = masterEnabled();
        paused = !enabled;
        if (Build.VERSION.SDK_INT == 28 && enabled) {
            AlarmTuning.engage(this);
        } else {
            AlarmTuning.release(this);
        }
        retriesEnabled = Build.VERSION.SDK_INT >= 29 || AlarmTuning.isOptimized(this);
        launchPolicy = new HomeLaunchPolicy(retriesEnabled);
        RamGuardian.syncPause(this);
        if (enabled) warmupLaunchPendingIntent();
        try {
            IntentFilter homeFilter = new IntentFilter(HomeLogcatWatcher.ACTION_HOME_SIGNAL);
            homeFilter.addAction(ACTION_TARGET_CHANGED);
            homeFilter.addAction("com.firehome.manager.action.RESTART_GUARD");
            homeFilter.addAction("com.firehome.manager.action.PAUSE_GUARD");
            homeFilter.addAction("com.firehome.manager.action.RESUME_GUARD");
            homeFilter.addAction(HomeLogcatWatcher.ACTION_START);
            homeFilter.addAction(HomeLogcatWatcher.ACTION_STOP);
            registerReceiverCompat(homeWatchReceiver, homeFilter, HomeLogcatWatcher.INTERNAL_PERMISSION, false);
            homeWatchReceiverRegistered = true;
        } catch (Exception unavailable) {
            Log.w(ProductIdentity.LOG_TAG, "Receptor interno indisponível", unavailable);
        }
        try {
            registerReceiverCompat(closeDialogsReceiver,
                    new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS), null, true);
            closeDialogsReceiverRegistered = true;
        } catch (Exception unavailable) {
            Log.w(ProductIdentity.LOG_TAG, "Receptor de diálogos indisponível", unavailable);
        }
        try {
            IntentFilter pkgFilter = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
            pkgFilter.addAction(Intent.ACTION_PACKAGE_REMOVED);
            pkgFilter.addAction(Intent.ACTION_PACKAGE_CHANGED);
            pkgFilter.addDataScheme("package");
            registerReceiverCompat(packageChangeReceiver, pkgFilter, null, true);
            packageReceiverRegistered = true;
        } catch (Exception unavailable) {
            Log.w(ProductIdentity.LOG_TAG, "Receptor de pacotes indisponível", unavailable);
        }
        reconcileHome("conexão do Guard");
        if (Build.VERSION.SDK_INT == 28 && "AFTSSS".equals(Build.MODEL) && !controlRegistered) {
            try {
                registerReceiverCompat(sessionReceiver, new IntentFilter(CONTROL),
                        android.Manifest.permission.DUMP, true);
                controlRegistered = true;
            } catch (Exception unavailable) {
                Log.w(ProductIdentity.LOG_TAG, "Sessão ADB indisponível");
            }
        }
        try {
            registerReceiverCompat(screenOn, new IntentFilter(Intent.ACTION_SCREEN_ON), null, true);
        } catch (Throwable t) {
            Log.w(ProductIdentity.LOG_TAG, "guard: screen-on receiver unavailable", t);
        }
        LauncherCatalog.Target active = resolveTarget();
        log("service connected; target=" + (active != null ? active.packageName : "none")
                + " direct=" + (Build.VERSION.SDK_INT >= 29)
                + " retries=" + retriesEnabled + " alarm=" + AlarmTuning.describe(this));
    }

    static boolean isConnected() {
        return running != null;
    }

    static void refreshAlarmTuning() {
        Guard guard = running;
        if (guard != null) guard.applyAlarmTuningState();
    }

    static String lastHomeOutcome() {
        Guard current = running;
        return current == null ? "Guard desconectado" : current.lastOutcome.label;
    }

    static String homeDiagnostics() {
        Guard current = running;
        if (current == null) return "Guard desconectado";
        String query = current.firstQueryMs < 0L ? "sem consulta"
                : "primeira " + current.firstQueryMs + " ms · maior " + current.maxQueryMs + " ms";
        return HomeLogcatWatcher.diagnostics() + "\n" + current.home.signals() + "\n" + current.home.results() + "\n" + current.home.checks()
                + "\nConsulta de uso · " + query;
    }

    static boolean readerAvailable() {
        Guard current = running;
        return current != null && current.homeWatchReceiverRegistered;
    }

    static boolean observedWindowChange() {
        Guard current = running;
        return current != null && current.windowsObserved;
    }

    static boolean observesAlarm() {
        Guard current = running;
        return current != null && current.observingAlarm;
    }

    private void applyAlarmTuningState() { updateAlarmPolicy(true); }

    // A settings notification must never initiate a launch or write the setting back.
    private void updateAlarmPolicy(boolean resumePending) {
        boolean nextRetries = Build.VERSION.SDK_INT >= 29 || AlarmTuning.isOptimized(this);
        if (retriesEnabled == nextRetries) return;
        retriesEnabled = nextRetries;
        if (launchPolicy != null) launchPolicy.setRetriesEnabled(retriesEnabled);
        if (!retriesEnabled) handler.removeCallbacks(retry);
        if (resumePending && home.pending() && !paused && masterEnabled() && !keyPath && launchPolicy != null) {
            long now = SystemClock.elapsedRealtime();
            if (launchPolicy.delay(now) == 0L) pump(now);
            else scheduleRetry(now);
        }
        log("alarm tuning changed; retries=" + retriesEnabled
                + " alarm=" + AlarmTuning.describe(this));
    }

    /** Android 13+ requires explicit export flags for context-registered non-system broadcasts. */
    private void registerReceiverCompat(BroadcastReceiver receiver, IntentFilter filter,
            String broadcastPermission, boolean exported) throws Exception {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                java.lang.reflect.Method method = Context.class.getMethod("registerReceiver",
                        BroadcastReceiver.class, IntentFilter.class, String.class,
                        Handler.class, Integer.TYPE);
                // Context.RECEIVER_EXPORTED=2; RECEIVER_NOT_EXPORTED=4.
                method.invoke(this, receiver, filter, broadcastPermission, null,
                        Integer.valueOf(exported ? 2 : 4));
                return;
            } catch (NoSuchMethodException missing) {
                throw new IllegalStateException("registerReceiver com flags indisponível em API 33+", missing);
            }
        }
        registerReceiver(receiver, filter, broadcastPermission, null);
    }

    @Override public void onDestroy() {
        if (controlRegistered) {
            try { unregisterReceiver(sessionReceiver); } catch (RuntimeException ignored) { }
            controlRegistered = false;
        }
        releaseControl(false);
        if (observingAlarm) {
            observingAlarm = false;
            try { getContentResolver().unregisterContentObserver(alarmObserver); }
            catch (RuntimeException ignored) { }
        }
        resetHomeMechanism();
        try { unregisterReceiver(screenOn); } catch (Throwable ignored) { }
        try { if (homeWatchReceiverRegistered) unregisterReceiver(homeWatchReceiver); } catch (Throwable ignored) { }
        try { if (closeDialogsReceiverRegistered) unregisterReceiver(closeDialogsReceiver); } catch (Throwable ignored) { }
        try { if (packageReceiverRegistered) unregisterReceiver(packageChangeReceiver); } catch (Throwable ignored) { }
        try { HomeLogcatWatcher.stop(); } catch (Throwable ignored) { }
        AlarmTuning.release(this);
        if (running == this) running = null;
        super.onDestroy();
    }

    @Override public boolean onKeyEvent(KeyEvent event) {
        if (event == null || paused) return false;
        int code = event.getKeyCode();
        if (code != KeyEvent.KEYCODE_HOME) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
                    && ((code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_CENTER)
                    || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_BACK)
                    && event.getEventTime() >= requestedUptime && targetFront
                    && !amazonCandidatePending) {
                // Only yield a confirmed launcher navigation. A direction key in the
                // source app during the initial transition must not abort HOME.
                latestActivityUptime = Math.max(latestActivityUptime, event.getEventTime());
                cancelAmazonCandidate();
                if (home.navigating(SystemClock.elapsedRealtime(), System.currentTimeMillis())) {
                    cancelLaunchWork();
                    handler.removeCallbacks(settleCheck);
                    clearPendingHomeTiming();
                    releaseHomeRam();
                    RamGuardian.scheduleAfterHome(this);
                    log("navigation cancelled pending HOME verification");
                }
            }
            return false;
        }
        if (!masterEnabled()) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            if (!targetAvailable()) {
                home.noTarget();
                keyHomeHandled = false;
                return false;
            }
            keyHomeHandled = true;
            requestHome("key", true, eventWall(event.getEventTime()));
        }
        if (event.getAction() == KeyEvent.ACTION_UP) {
            boolean handled = keyHomeHandled;
            keyHomeHandled = false;
            return handled;
        }
        return keyHomeHandled;
    }

    private static boolean isActiveWindowChange(AccessibilityEvent event) {
        if (event == null || Build.VERSION.SDK_INT < 28) return false;
        try {
            int activeMask = AccessibilityEvent.class.getField("WINDOWS_CHANGE_ACTIVE").getInt(null);
            Object value = AccessibilityEvent.class.getMethod("getWindowChanges").invoke(event);
            return value instanceof Integer && ((((Integer) value).intValue() & activeMask) != 0);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private HomeEvidence.Destination destination(String pkg) {
        LauncherCatalog.Target primary = LauncherController.getActiveTarget(this);
        LauncherCatalog.Target fallback = LauncherController.getFallbackTarget(this);
        return HomeEvidence.identify(pkg, primary == null ? null : primary.packageName,
                fallback == null ? null : fallback.packageName);
    }

    private static boolean isLauncher(HomeEvidence.Destination destination) {
        return destination == HomeEvidence.Destination.PRIMARY
                || destination == HomeEvidence.Destination.FALLBACK;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || paused || !masterEnabled()) return;
        int type = event.getEventType();
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            if (Build.VERSION.SDK_INT >= 28 && event.getPackageName() != null
                    && AMAZON.equals(event.getPackageName().toString())
                    && isActiveWindowChange(event)) {
                checkForegroundClock();
                windowsObserved = true;
                boolean enabled = getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE)
                        .getBoolean(HomeLogcatWatcher.KEY_WINDOWS_CHANGED_ENABLED, false);
                log("TYPE_WINDOWS_CHANGED active candidate; enabled=" + enabled);
                // Package-only events cannot distinguish Amazon HOME from settings.
                if (enabled) onAmazonHomeWindow(event.getEventTime(), true);
            }
            return;
        }
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        checkForegroundClock();
        CharSequence pkgValue = event.getPackageName();
        CharSequence clsValue = event.getClassName();
        if (pkgValue == null) return;
        String pkg = pkgValue.toString();
        String cls = clsValue == null ? null : clsValue.toString();

        // Discard events queued before a newer activity or remote selection. Event
        // timestamps use uptime, unlike the reader and the usage history.
        long eventAt = event.getEventTime();
        if (eventAt > 0L && eventAt < latestActivityUptime) return;
        if (!HomeLaunchPolicy.isTransientWindowClass(cls)
                && !"android".equals(pkg) && !"com.android.systemui".equals(pkg)) {
            latestActivityUptime = Math.max(latestActivityUptime, eventAt);
        }
        HomeEvidence.Destination observed = destination(pkg);
        if (observed == HomeEvidence.Destination.FALLBACK && !HomeLaunchPolicy.isTransientWindowClass(cls)) {
            LauncherCatalog.Target actual = resolveTarget();
            if (actual != null && !pkg.equals(actual.packageName)) {
                // Opening the backup manually is a user choice. HOME still targets the primary.
                if (foreground.record(HomeTransaction.Top.OTHER, eventWall(eventAt))) leaveHome(null);
                return;
            }
        }
        if (isLauncher(observed)) {
            if (HomeLaunchPolicy.isTransientWindowClass(cls)) {
                log("ignored launcher helper window " + cls + " during HOME");
                return;
            }
            if (foreground.record(HomeTransaction.Top.LAUNCHER, eventWall(eventAt))) {
                onTargetLauncherVisible("window", observed);
            }
            return;
        }
        if (isAmazonHomeEvent(pkg, cls)) {
            onAmazonHomeWindow(eventAt, false);
            return;
        }
        if (AMAZON.equals(pkg) || FIRE_HOME_STARTER.equals(pkg)) {
            onAmazonNonHome(cls, eventAt);
            return;
        }
        if ("com.android.systemui".equals(pkg) || "android".equals(pkg)) return;

        boolean own = getPackageName().equals(pkg);
        if (own && (cls == null || !cls.contains("ManagerActivity"))) return;
        onUserWindow(pkg, cls, eventAt);
    }

    private void checkForegroundClock() {
        if (foreground.checkClock(System.currentTimeMillis(), SystemClock.elapsedRealtime())) {
            lastTargetWall = 0L;
            log("wall clock changed; foreground evidence invalidated");
        }
    }

    private long eventWall(long eventUptime) {
        if (eventUptime <= 0L) return -1L;
        long age = SystemClock.uptimeMillis() - eventUptime;
        return age < 0L ? -1L : System.currentTimeMillis() - age;
    }

    private void onAmazonHomeWindow(long eventAt, boolean requiresUsage) {
        long now = SystemClock.elapsedRealtime();
        long age = SystemClock.uptimeMillis() - eventAt;
        if (eventAt <= 0L || age < 0L || age > 1500L
                || eventAt < latestActivityUptime || eventAt < lastAmazonWindowUptime) return;
        // A concrete HOME activity can strengthen a package-only event with
        // the same timestamp. Duplicate or weaker events cannot renew a launch.
        if (eventAt == lastAmazonWindowUptime
                && (!amazonCandidatePending || requiresUsage || !candidateRequiresUsage)) return;
        lastAmazonWindowUptime = eventAt;
        if (home.overdue(now)) expireRequest();
        if (!requiresUsage && !home.pending() && !targetFront && !home.checking()
                && !home.trailingWindow(now)) {
            if (!foreground.record(HomeTransaction.Top.AMAZON_HOME, eventWall(eventAt))) return;
            requestHome("window", false);
            return;
        }
        candidateAmazonUptime = eventAt;
        candidateAmazonWall = System.currentTimeMillis() - age;
        candidateRequiresUsage = requiresUsage || (targetFront && HomeLogcatWatcher.observing()
                && home.requireAmazonEvidence(now) && RamGuardian.hasUsageAccess(this));
        if (!amazonCandidatePending) {
            amazonCandidatePending = true;
            handler.postDelayed(amazonCheck, home.candidateDelay(age, candidateRequiresUsage));
        }
    }

    private void cancelAmazonCandidate() {
        handler.removeCallbacks(amazonCheck);
        amazonCandidatePending = false;
    }

    private void verifyAmazonCandidate() {
        amazonCandidatePending = false;
        if (paused || !masterEnabled() || launchPolicy == null
                || candidateAmazonUptime < latestActivityUptime) return;
        long age = SystemClock.uptimeMillis() - candidateAmazonUptime;
        if (candidateAmazonUptime <= 0L || age < 0L || age > 1500L) return;
        String[] foreground = topForeground(3000L, Math.max(0L, candidateAmazonWall - 150L));
        HomeTransaction.Top top = observeTop(foreground);
        // An event from the source activity BEFORE the Amazon window is not
        // contradictory evidence. A newer observed destination always wins.
        boolean newer = lastForegroundEvidenceWall >= candidateAmazonWall;
        if (newer && top == HomeTransaction.Top.LAUNCHER) {
            if (this.foreground.record(top, lastForegroundEvidenceWall))
                onTargetLauncherVisible("candidate-verify", destination(foreground[0]));
            return;
        }
        if (newer && top == HomeTransaction.Top.OTHER) {
            if (this.foreground.record(top, lastForegroundEvidenceWall)) leaveHome(foreground[0]);
            return;
        }
        if (candidateRequiresUsage && (top != HomeTransaction.Top.AMAZON_HOME || !newer)) return;
        // Without usage access a late Amazon window can arrive well after
        // Projectivy resumed. Only trust a positive resume from this request.
        // A new HOME start or any other resume invalidates that observation.
        if (Build.VERSION.SDK_INT == 28 && top == HomeTransaction.Top.UNKNOWN && targetFront
                && home.requireAmazonEvidence(SystemClock.elapsedRealtime())
                && HomeLogcatWatcher.projectivyAfter(home.resumeFloor(), System.currentTimeMillis())) {
            log("ignored trailing Amazon window after Projectivy resume");
            return;
        }
        long evidenceWall = top == HomeTransaction.Top.AMAZON_HOME && newer
                ? lastForegroundEvidenceWall : candidateAmazonWall;
        if (!this.foreground.record(HomeTransaction.Top.AMAZON_HOME, evidenceWall)) return;
        // Do not leave a stale "Projectivy visible" bit set after real Amazon
        // evidence. The memo survives the expiry of an automatic retry.
        targetFront = false;
        log("Amazon HOME confirmed; pending=" + home.pending());
        if (home.pending()) {
            long now = SystemClock.elapsedRealtime();
            retryEvidence.window(candidateAmazonWall, now);
            reconsiderPending(now);
            return;
        }
        requestHome("confirmed-window", false);
    }

    private void requestHome(String source, boolean availabilityChecked) {
        requestHome(source, availabilityChecked, System.currentTimeMillis());
    }

    private void requestHome(String source, boolean availabilityChecked, long signalWall) {
        requestHome(source, availabilityChecked, signalWall, false);
    }

    private void requestHome(String source, boolean availabilityChecked, long signalWall,
                             boolean systemHome) {
        if (paused || !masterEnabled() || launchPolicy == null) return;
        if (!availabilityChecked && !targetAvailable()) {
            home.noTarget();
            return;
        }
        checkForegroundClock();
        long now = SystemClock.elapsedRealtime();
        boolean physical = "key".equals(source);
        if (home.overdue(now)) expireRequest();
        // No UsageEvents query or focus event on the early dispatch path. A
        // confirmed Amazon foreground and a fresh, timestamped press may
        // replace a stalled transaction, independently of automatic retries.
        // Close-system-dialogs has no reliable original event timestamp.
        boolean stamped = physical || "logcat".equals(source);
        boolean stalled = lastOutcome == Outcome.UNCERTAIN
                || (!keyPath && launchPolicy.delay(now) < 0L);
        if (home.pending() && HomeInputRecovery.replace(stamped, physical,
                foreground.amazon() || systemHome, foreground.launcherSince(home.sinceWall()), stalled,
                retryEvidence.newInput(signalWall, now, System.currentTimeMillis()))) {
            interruptHome();
            log("fresh HOME replaced stalled transaction: " + source);
        }
        HomeRequestGate.SignalKind kind = "settle".equals(source) ? HomeRequestGate.SignalKind.RECOVERY
                : "confirmed-window".equals(source) ? HomeRequestGate.SignalKind.CONFIRMED_WINDOW
                : "window".equals(source) ? HomeRequestGate.SignalKind.WINDOW : HomeRequestGate.SignalKind.EARLY;
        if (!home.request(now, System.currentTimeMillis(), kind, targetFront && !systemHome, physical)) {
            // On Fire OS a real HOME may appear only in logcat/dialog events.
            // Reconsider a stalled request without restarting it from the signal alone.
            if (home.pending() && lastOutcome == Outcome.UNCERTAIN
                    && ("logcat".equals(source) || "close-system-dialogs".equals(source)))
                reconsiderPending(now);
            log("HOME merged/ignored: " + source);
            return;
        }

        // No state, timers or callbacks of the previous transaction change before acceptance.
        handler.removeCallbacks(settleCheck);
        handler.removeCallbacks(retry);
        handler.removeCallbacks(keyVerify);
        handler.removeCallbacks(expire);
        requestedUptime = SystemClock.uptimeMillis();
        if (!home.pending()) {
            // Observation alone must not cancel a queued RAM evaluation.
            log("HOME passive observation: " + source);
            handler.postDelayed(settleCheck, SETTLE_CHECK_MS);
            return;
        }
        cancelAmazonCandidate();
        retryEvidence.clear();
        RamGuardian.navigationChanged(true);
        homeRamBusy = true;
        targetFront = false;
        keyPath = physical;
        timingStart = now;
        lastOutcome = Outcome.WAITING;
        handler.postDelayed(expire, HomeTransaction.EXPIRY_MS);
        launchPolicy.request(now);
        log("HOME requested by " + source + (systemHome ? " (system HOME)" : ""));
        pump(now);
    }

    // Consult only the interval since this request and only before a repeat.
    // A missing window callback must not cause another onNewIntent on a visible app.
    private boolean stopRetryForForeground() {
        String[] top = topForeground(3000L, home.sinceWall());
        HomeTransaction.Top state = observeTop(top);
        long now = SystemClock.elapsedRealtime();
        if ((state == HomeTransaction.Top.LAUNCHER || state == HomeTransaction.Top.OTHER)
                && retryEvidence.newerWindow(lastForegroundEvidenceWall, now))
            state = HomeTransaction.Top.UNKNOWN;
        if (state != HomeTransaction.Top.UNKNOWN
                && !foreground.record(state, lastForegroundEvidenceWall))
            state = HomeTransaction.Top.UNKNOWN;
        if (state == HomeTransaction.Top.UNKNOWN || state == HomeTransaction.Top.AMAZON_HOME) {
            // No repeated onNewIntent from missing evidence or the same old Amazon event.
            if (retryEvidence.canRepeat(state, lastForegroundEvidenceWall, now,
                    System.currentTimeMillis())) return false;
            lastOutcome = Outcome.UNCERTAIN;
            log("retry deferred; awaiting fresh Amazon foreground evidence or a new HOME");
            return true;
        }
        if (state == HomeTransaction.Top.LAUNCHER) onTargetLauncherVisible("retry-verify", destination(top[0]));
        else leaveHome(top[0]);
        return true;
    }

    private void pump(long now) {
        if (!home.pending() || paused || !masterEnabled() || launchPolicy == null) return;
        if (home.overdue(SystemClock.elapsedRealtime())) {
            expireRequest();
            return;
        }
        if (launchPolicy.getAttempts() > 0 && launchPolicy.delay(now) == 0L) {
            if (retryEvidence.remaining(now) > 0L) {
                scheduleRetry(now);
                return;
            }
            if (stopRetryForForeground()) return;
            now = SystemClock.elapsedRealtime();
            if (home.overdue(now)) {
                expireRequest();
                return;
            }
        }
        if (!launchPolicy.take(now)) {
            scheduleRetry(now);
            return;
        }
        LauncherCatalog.Target target = resolveTarget();
        if (target == null) {
            log("no launchable target available; cancelling HOME request");
            interruptHome();
            return;
        }

        retryEvidence.attempted(SystemClock.elapsedRealtime(), System.currentTimeMillis());
        boolean launched;
        String path;
        if (Build.VERSION.SDK_INT >= 29 && tryDirectLaunch(target)) {
            cancelAlarm();
            launched = true;
            path = "direct";
        } else {
            launched = scheduleAlarmLaunch(target);
            path = "alarm";
        }
        log("launch attempt " + launchPolicy.getAttempts() + " target=" + target.packageName + " via " + path
                + "; accepted=" + launched);
        if (keyPath) {
            handler.removeCallbacks(retry);
            handler.removeCallbacks(keyVerify);
            handler.postDelayed(keyVerify, KEY_VERIFY_MS);
        } else {
            scheduleRetry(now);
        }
    }

    private void verifyKeyLaunch() {
        if (!home.pending() || paused || !masterEnabled() || launchPolicy == null) return;
        if (home.overdue(SystemClock.elapsedRealtime())) {
            expireRequest();
            return;
        }
        String[] top = topForeground(3000L, home.sinceWall());
        if (top == null || HomeLaunchPolicy.isTransientWindowClass(top[1])
                || "com.android.systemui".equals(top[0]) || "android".equals(top[0])) {
            lastOutcome = Outcome.UNCERTAIN;
            log("key launch unconfirmed; waiting for window or expiry");
            return;
        }
        HomeTransaction.Top actual = observeTop(top);
        if (!foreground.record(actual, lastForegroundEvidenceWall)) {
            lastOutcome = Outcome.UNCERTAIN;
            return;
        }
        HomeEvidence.Destination observed = destination(top[0]);
        if (isLauncher(observed)) {
            onTargetLauncherVisible("key-verify", observed);
            return;
        }
        if (!isAmazonHomeEvent(top[0], top[1])) {
            // A foreground transition after this key may be an intentional user choice.
            leaveHome(top[0]);
            return;
        }
        log("system home still in front after key; falling back to retries");
        keyPath = false;
        // The check just confirmed Amazon. Even if the normal retry budget is
        // unavailable, evaluate only fresh foreground evidence, under recovery limits.
        reconsiderPending(SystemClock.elapsedRealtime());
    }

    private void reconsiderPending(long now) {
        if (!home.pending() || launchPolicy == null) return;
        if (keyPath) {
            handler.removeCallbacks(keyVerify);
            keyPath = false;
        }
        handler.removeCallbacks(retry);
        handler.postDelayed(retry, Math.max(retryEvidence.remaining(now),
                Math.max(0L, launchPolicy.delay(now))));
    }

    private void retryHome() {
        if (!home.pending() || paused || !masterEnabled() || launchPolicy == null) return;
        long now = SystemClock.elapsedRealtime();
        if (home.overdue(now)) { expireRequest(); return; }
        if (launchPolicy.delay(now) < 0L) {
            if (retryEvidence.remaining(now) > 0L) { reconsiderPending(now); return; }
            if (stopRetryForForeground()) return;
            // Fresh evidence can recover an exhausted request, but only through
            // the existing bounded recovery gate, never by resetting its budget blindly.
            interruptHome();
            requestHome("settle", false);
            return;
        }
        pump(now);
    }

    private void scheduleRetry(long now) {
        handler.removeCallbacks(retry);
        if (launchPolicy == null) return;
        long delay = launchPolicy.delay(now);
        if (delay >= 0L) handler.postDelayed(retry, Math.max(delay, retryEvidence.remaining(now)));
        else if (home.pending()) lastOutcome = Outcome.UNCERTAIN;
    }

    private void cancelRetry() {
        handler.removeCallbacks(retry);
        handler.removeCallbacks(keyVerify);
        if (launchPolicy != null) launchPolicy.cancel();
    }

    private boolean tryDirectLaunch(LauncherCatalog.Target target) {
        if (target == null) return false;
        try {
            startActivity(LauncherController.buildHomeLaunchIntent(this, target),
                    ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle());
            return true;
        } catch (Throwable t) {
            log("direct launch failed: " + t.getClass().getSimpleName() + ": " + t.getMessage());
            invalidateTargetCache();
            return false;
        }
    }

    private boolean scheduleAlarmLaunch(LauncherCatalog.Target target) {
        if (target == null) return false;
        try {
            AlarmManager alarms = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (alarms == null) return tryDirectLaunch(target);
            PendingIntent pending = obtainLaunchPendingIntent(target);
            launchPendingIntent = pending;
            // Keep the proven immediate API 28 path. Only the current transaction
            // may schedule an alarm; secondary signals cannot renew its budget.
            alarms.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime(), pending);
            return true;
        } catch (Throwable t) {
            log("alarm launch failed: " + t.getClass().getSimpleName() + ": " + t.getMessage());
            launchPendingIntent = null;
            return tryDirectLaunch(target);
        }
    }

    private void cancelAlarm() {
        if (launchPendingIntent == null) return;
        try {
            AlarmManager alarms = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (alarms != null) alarms.cancel(launchPendingIntent);
        } catch (Throwable ignored) { }
    }

    private PendingIntent obtainLaunchPendingIntent(LauncherCatalog.Target target) {
        String key = target.packageName + "/" + target.activityClass;
        if (launchPendingIntent != null && key.equals(cachedPendingKey)) {
            return launchPendingIntent;
        }
        launchPendingIntent = launch(this, target);
        cachedPendingKey = key;
        return launchPendingIntent;
    }

    private static PendingIntent launch(Context context, LauncherCatalog.Target target) {
        Intent intent = LauncherController.buildHomeLaunchIntent(context, target);
        // Restore the 4.0.6 token contract. Cached alarm identity is stable.
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        ActivityOptions options = ActivityOptions.makeCustomAnimation(context, 0, 0);
        if (Build.VERSION.SDK_INT >= 35) {
            // Android 15+ no longer delegates the creator's BAL privilege to a PendingIntent
            // by default. This explicit token targets only the selected launcher and is created
            // solely for a user HOME transition; API 36 renamed mode 1 to ALLOW_ALWAYS (value 3).
            try {
                int mode = 1; // MODE_BACKGROUND_ACTIVITY_START_ALLOWED (API 34/35)
                if (Build.VERSION.SDK_INT >= 36) {
                    try {
                        mode = ActivityOptions.class.getField("MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS").getInt(null);
                    } catch (Throwable ignored) { mode = 3; }
                }
                ActivityOptions.class.getMethod("setPendingIntentCreatorBackgroundActivityStartMode", Integer.TYPE)
                        .invoke(options, Integer.valueOf(mode));
            } catch (Throwable failure) {
                Log.w(ProductIdentity.LOG_TAG, "PendingIntent creator BAL opt-in indisponível; launch poderá depender de permissão do sistema", failure);
            }
        }
        return PendingIntent.getActivity(context, 0, intent, flags, options.toBundle());
    }

    private static void cancelPendingLaunch(Context context) {
        try {
            AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            LauncherCatalog.Target target = LauncherController.resolveActiveOrFallback(context);
            if (target != null) {
                PendingIntent token = PendingIntent.getActivity(context, 0,
                        LauncherController.buildHomeLaunchIntent(context, target),
                        PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
                if (token != null) {
                    if (alarms != null) alarms.cancel(token);
                    token.cancel();
                }
            }
        } catch (Throwable ignored) { }
    }

    private LauncherCatalog.Target resolveTarget() {
        long now = SystemClock.elapsedRealtime();
        if (availabilityCheckedAt > 0L && now - availabilityCheckedAt < AVAILABILITY_TTL_MS
                && resolvedTargetCache != null) {
            return resolvedTargetCache;
        }
        LauncherCatalog.Target resolved = LauncherController.resolveActiveOrFallback(this);
        resolvedTargetCache = resolved;
        availabilityCheckedAt = now;
        return resolved;
    }

    private boolean targetAvailable() {
        return resolveTarget() != null;
    }

    private void onTargetLauncherVisible(String source, HomeEvidence.Destination observed) {
        if (home.overdue(SystemClock.elapsedRealtime())) expireRequest();
        boolean wasFront = targetFront;
        boolean hadRequest = home.arrived(System.currentTimeMillis());
        targetFront = true;
        lastTargetWall = foreground.top() == HomeTransaction.Top.LAUNCHER
                ? foreground.wall() : System.currentTimeMillis();
        cancelAmazonCandidate();
        retryEvidence.clear();
        if (hadRequest) {
            lastOutcome = observed == HomeEvidence.Destination.PRIMARY
                    ? Outcome.PRIMARY : Outcome.FALLBACK;
            if ("window".equals(source)) recordTargetArrival();
            else clearPendingHomeTiming();
            cancelLaunchWork();
            // The target is already observed. Release the RAM gate now; the
            // guardian's own delay and subsequent navigation still protect it.
            releaseHomeRam();
            RamGuardian.scheduleAfterHome(this);
            handler.postDelayed(settleCheck, SETTLE_CHECK_MS);
        } else if (home.checking()) {
            cancelAlarm();
        } else if (!wasFront) {
            RamGuardian.scheduleAfterHome(this);
        }
        log("Target launcher visible via " + source);
    }

    private void onUserWindow(String pkg, String cls, long eventAt) {
        if (HomeLaunchPolicy.isTransientWindowClass(cls)) return;
        if (eventAt <= requestedUptime && home.ignoreWindow(SystemClock.elapsedRealtime(), false, false)) return;
        if (foreground.record(HomeTransaction.Top.OTHER, eventWall(eventAt))) leaveHome(pkg);
    }

    private void onAmazonNonHome(String cls, long eventAt) {
        if (home.ignoreWindow(SystemClock.elapsedRealtime(),
                HomeLaunchPolicy.isTransientWindowClass(cls), true)) return;
        if (foreground.record(HomeTransaction.Top.OTHER, eventWall(eventAt))) leaveHome(null);
    }

    private void leaveHome(String pkg) {
        boolean changed = targetFront || home.busy();
        if (home.pending()) lastOutcome = Outcome.OTHER;
        home.leave(SystemClock.elapsedRealtime(), System.currentTimeMillis());
        if (changed) {
            endNavigation();
            log("left HOME for " + (pkg == null ? "other system activity" : pkg));
        }
        if (pkg != null && !getPackageName().equals(pkg)) RamGuardian.recordForegroundApp(this, pkg);
    }

    private void cancelLaunchWork() {
        cancelRetry();
        cancelAlarm();
        handler.removeCallbacks(expire);
        cancelAmazonCandidate();
        retryEvidence.clear();
        keyPath = false;
    }

    private void releaseHomeRam() {
        if (!homeRamBusy) return;
        homeRamBusy = false;
        RamGuardian.navigationChanged(false);
    }

    private void endNavigation() {
        targetFront = false;
        lastTargetWall = 0L;
        cancelLaunchWork();
        handler.removeCallbacks(settleCheck);
        clearPendingHomeTiming();
        homeRamBusy = false;
        RamGuardian.navigationChanged(false);
    }

    private void interruptHome() {
        home.interrupt();
        endNavigation();
    }

    private void expireRequest() {
        if (!home.pending()) return;
        lastOutcome = Outcome.EXPIRED;
        home.expire();
        endNavigation();
        log("HOME request expired without confirmation");
    }

    private HomeTransaction.Top observeTop(String[] top) {
        if (top == null || HomeLaunchPolicy.isTransientWindowClass(top[1])
                || "com.android.systemui".equals(top[0]) || "android".equals(top[0])) {
            return HomeTransaction.Top.UNKNOWN;
        }
        if (isAmazonHomeEvent(top[0], top[1])) return HomeTransaction.Top.AMAZON_HOME;
        if (isLauncher(destination(top[0]))) return HomeTransaction.Top.LAUNCHER;
        return HomeTransaction.Top.OTHER;
    }

    private void verifySettled() {
        if (!home.checking()) return;
        if (paused || !masterEnabled() || launchPolicy == null || !targetAvailable()) {
            interruptHome();
            return;
        }
        long since = home.sinceWall();
        // A passive check on a previously visible launcher may need evidence
        // from just before this key, if the cached visibility was stale.
        if (targetFront && !home.confirmed() && lastTargetWall > 0L) {
            since = Math.min(since, lastTargetWall);
        }
        String[] observed = topForeground(3000L, since);
        HomeTransaction.Top top = observeTop(observed);
        if (top != HomeTransaction.Top.UNKNOWN && !foreground.record(top, lastForegroundEvidenceWall))
            top = HomeTransaction.Top.UNKNOWN;
        // Accessibility can report Projectivy immediately before a later
        // Amazon resume. Only fill a missing usage result, never override a
        // known app. Retain the normal bounded settle recovery budget.
        if (top == HomeTransaction.Top.UNKNOWN && home.confirmed()
                && HomeLogcatWatcher.amazonAfter(home.resumeFloor(), System.currentTimeMillis())) {
            top = HomeTransaction.Top.AMAZON_HOME;
            log("settle recovered Amazon from activity-resume");
        }
        log("settle foreground=" + top);
        switch (home.check(top, SystemClock.elapsedRealtime(),
                System.currentTimeMillis(), lastForegroundEvidenceWall)) {
            case AGAIN:
                handler.postDelayed(settleCheck, SETTLE_RECHECK_MS);
                break;
            case RECOVER:
                targetFront = false;
                requestHome("settle", true);
                if (!home.pending()) endNavigation();
                break;
            case COMPLETE:
                releaseHomeRam();
                if (targetFront && home.confirmed()) RamGuardian.scheduleAfterHome(this);
                break;
            case LEAVE:
                if (observed != null) RamGuardian.recordForegroundApp(this, observed[0]);
                endNavigation();
                break;
            case IGNORE:
                break;
        }
    }

    private String[] topForeground(long windowMs, long since) {
        lastForegroundEvidenceWall = -1L;
        long started = -1L;
        try {
            if (!RamGuardian.hasUsageAccess(this)) return null;
            UsageStatsManager usage = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            if (usage == null) return null;
            long now = System.currentTimeMillis();
            long start = Math.max(now - windowMs, since);
            if (start >= now) return null;
            started = SystemClock.elapsedRealtime();
            UsageEvents events = usage.queryEvents(start, now);
            if (events == null) return null;
            UsageEvents.Event event = new UsageEvents.Event();
            HomeEvidence evidence = new HomeEvidence(start);
            while (events.hasNextEvent() && events.getNextEvent(event)) {
                int type = event.getEventType();
                if (type == UsageEvents.Event.MOVE_TO_FOREGROUND || type == UsageEvents.Event.MOVE_TO_BACKGROUND) {
                    evidence.record(event.getTimeStamp(), event.getPackageName(), event.getClassName(),
                            type == UsageEvents.Event.MOVE_TO_FOREGROUND);
                }
            }
            lastForegroundEvidenceWall = evidence.foregroundTime();
            return evidence.top();
        } catch (RuntimeException ignored) {
            return null;
        } finally {
            if (started >= 0L) {
                long duration = SystemClock.elapsedRealtime() - started;
                if (firstQueryMs < 0L) firstQueryMs = duration;
                maxQueryMs = Math.max(maxQueryMs, duration);
            }
        }
    }

    private static boolean isAmazonHomeEvent(String pkg, String cls) {
        if (cls == null) return false;
        if (AMAZON.equals(pkg) && (AMAZON_HOME.equals(cls) || AMAZON_HOME_LEGACY.equals(cls))) return true;
        if (AMAZON_FALLBACK_HOME.equals(cls) && "com.amazon.tv.settings.v2".equals(pkg)) return true;
        if (FIRE_HOME_STARTER.equals(pkg)) {
            String lower = cls.toLowerCase(Locale.US);
            return lower.contains("homestarter") || lower.contains("homeactivity");
        }
        if (AMAZON.equals(pkg)) {
            String lower = cls.toLowerCase(Locale.US);
            return lower.contains("homeactivity") || lower.contains("homestarter");
        }
        return false;
    }

    private void recordTargetArrival() {
        long started = timingStart;
        timingStart = 0L;
        SharedPreferences prefs = getSharedPreferences(PERF_PREFS, MODE_PRIVATE);
        long now = SystemClock.elapsedRealtime();
        if (started > 0L && now >= started && now - started <= TIMING_MAX_MS) {
            long duration = now - started;
            int samples = prefs.getInt("samples", 0);
            long average = prefs.getLong("average_ms", duration);
            long nextAverage = samples <= 0 ? duration
                    : Math.round(((double) average * samples + duration) / (samples + 1));
            prefs.edit().putLong("last_ms", duration)
                    .putLong("last_wall_ms", System.currentTimeMillis())
                    .putLong("average_ms", nextAverage)
                    .putInt("samples", samples + 1)
                    .remove("pending_elapsed").remove("pending_wall")
                    .remove("pending_source").apply();
        } else {
            clearPendingHomeTiming();
        }
    }

    private void clearPendingHomeTiming() {
        if (lastOutcome == Outcome.WAITING || lastOutcome == Outcome.UNCERTAIN) {
            lastOutcome = Outcome.INTERRUPTED;
        }
        timingStart = 0L;
    }

    private void log(String message) {
        String detail = message + " (checking=" + home.checking()
                + " requested=" + home.pending() + " target=" + targetFront
                + " foreground=" + foreground.top() + " paused=" + paused + ")";
        Log.i(ProductIdentity.LOG_TAG, "guard: " + detail);
        DiagnosticJournal.record(System.currentTimeMillis(), SystemClock.elapsedRealtime(), "HOME", detail);
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        RamGuardian.onSystemTrimMemory(this, level);
    }

    @Override public void onInterrupt() { }
}
