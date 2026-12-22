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
    private static final long TAKEOVER_GRACE_MS = 350L;
    private static final long AMAZON_TRANSITION_GRACE_MS = 1200L;
    private static final long SETTLE_CHECK_MS = 450L;
    private static final long SETTLE_RECHECK_MS = 1100L;
    private static final long KEY_VERIFY_MS = 350L;
    private static final long REQUEST_EXPIRY_MS = 9000L;
    private static final long AVAILABILITY_TTL_MS = 5000L;
    private static final int SETTLE_MAX_RELAUNCHES = 3;
    private static final long SETTLE_RELAUNCH_WINDOW_MS = 10000L;

    private static volatile boolean paused;
    private static volatile Guard running;
    private long requestWall;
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
    private boolean homeRequested;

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
    private PendingIntent launchPendingIntent;
    private String cachedPendingKey;
    private boolean keyHomeHandled;
    private boolean retriesEnabled;
    private final HomeRequestGate homeGate = new HomeRequestGate();
    private boolean homeWatchReceiverRegistered;
    private boolean closeDialogsReceiverRegistered;
    private boolean packageReceiverRegistered;

    private final BroadcastReceiver packageChangeReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            invalidateTargetCache();
        }
    };

    private final BroadcastReceiver closeDialogsReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!masterEnabled() || intent == null) return;
            String reason = intent.getStringExtra("reason");
            if ("homekey".equals(reason) && getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE).getBoolean("close_dialogs_enabled", true)) {
                if (targetFront && !homeRequested) {
                    if (homeGate.allow(SystemClock.elapsedRealtime(), false, HomeRequestGate.SignalKind.EARLY)) launchQuiet();
                    else log("homekey repetido absorvido com launcher em primeiro plano");
                } else {
                    requestHome("close-system-dialogs", false);
                }
            }
        }
    };

    private final BroadcastReceiver homeWatchReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (ACTION_TARGET_CHANGED.equals(action)) {
                invalidateTargetCache();
                warmupLaunchPendingIntent();
                log("target launcher updated; cache refreshed");
            } else if ("com.firehome.manager.action.RESTART_GUARD".equals(action)) {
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
                applyAlarmTuningState();
                invalidateTargetCache();
                resetHomeMechanism();
                warmupLaunchPendingIntent();
                startHomeWatcher(true);
            } else if ("com.firehome.manager.action.PAUSE_GUARD".equals(action)) {
                paused = true;
                cancelRetry(); cancelAlarm(); cancelSettle();
                handler.removeCallbacks(expire);
                homeRequested = false; onAmazonHome = false; keyHomeHandled = false;
                clearPendingHomeTiming();
                HomeLogcatWatcher.stop();
                AlarmTuning.release(Guard.this);
                applyAlarmTuningState();
                log("mecanismo pausado pelo gerenciador");
            } else if ("com.firehome.manager.action.RESUME_GUARD".equals(action)) {
                if (!masterEnabled()) {
                    paused = true;
                    AlarmTuning.release(Guard.this);
                    applyAlarmTuningState();
                    return;
                }
                paused = false;
                if (Build.VERSION.SDK_INT == 28) AlarmTuning.engage(Guard.this);
                else AlarmTuning.release(Guard.this);
                applyAlarmTuningState();
                invalidateTargetCache();
                resetHomeMechanism();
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
                    log("rejected invalid/stale internal logcat signal");
                    return;
                }
                log("accepted early logcat signal; delivery=" + (now - signalElapsed) + "ms");
                requestHome("logcat", false);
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
        cancelRetry(); cancelAlarm(); cancelSettle();
        handler.removeCallbacks(expire);
        homeRequested = false; onAmazonHome = false; keyHomeHandled = false;
        targetFront = false; homeGate.reset(); clearPendingHomeTiming();
        log("mecanismo HOME reiniciado");
    }

    private boolean masterEnabled() {
        return getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE).getBoolean("master_enabled", true);
    }

    private void startHomeWatcher() { startHomeWatcher(false); }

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

    private boolean onAmazonHome;
    private boolean targetFront;
    private boolean keyPath;
    private int settleChecksLeft;
    private long lastHomeSignalAt;
    private long settleWindowStart;
    private int settleRelaunches;
    private long availabilityCheckedAt;
    private LauncherCatalog.Target resolvedTargetCache;

    private final BroadcastReceiver screenOn = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            wokeAt = SystemClock.elapsedRealtime();
            log("screen on");
            if (!paused && (onAmazonHome || homeRequested)) {
                requestHome("screen-on", false);
            }
        }
    };

    static boolean hasCompetingAccessibilityOverride(Context context) {
        if (context == null || Build.VERSION.SDK_INT < 28) return false;
        LauncherCatalog.Target active = LauncherController.getActiveTarget(context);
        return LauncherController.hasCompetingLauncherAccessibility(context,
                active != null ? active.packageName : LauncherCatalog.DEFAULT_PACKAGE);
    }

    static void pause() {
        paused = true;
        if (running != null) {
            running.cancelRetry();
            running.cancelAlarm();
            running.homeRequested = false;
            running.onAmazonHome = false;
            running.keyHomeHandled = false;
            running.clearPendingHomeTiming();
            running.cancelSettle();
            running.targetFront = false;
        }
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
        warmupLaunchPendingIntent();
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
        startHomeWatcher();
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
        if (resumePending && homeRequested && !keyPath && launchPolicy != null) {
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
        if (observingAlarm) {
            observingAlarm = false;
            try { getContentResolver().unregisterContentObserver(alarmObserver); }
            catch (RuntimeException ignored) { }
        }
        cancelRetry();
        cancelAlarm();
        cancelSettle();
        handler.removeCallbacks(expire);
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
        if (!masterEnabled() || event == null || event.getKeyCode() != KeyEvent.KEYCODE_HOME || paused) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            if (!targetAvailable()) {
                keyHomeHandled = false;
                return false;
            }
            keyHomeHandled = true;
            if (targetFront && retriesEnabled && !homeRequested) {
                long now = SystemClock.elapsedRealtime();
                if (!homeGate.allow(now, false, HomeRequestGate.SignalKind.EARLY)) {
                    log("HOME repetido absorvido enquanto launcher já está em primeiro plano");
                    return true;
                }
                launchQuiet();
            } else {
                requestHome("key", true);
            }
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
        if (!masterEnabled() || event == null) return;
        int type = event.getEventType();
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            if (Build.VERSION.SDK_INT >= 28 && event.getPackageName() != null
                    && AMAZON.equals(event.getPackageName().toString())
                    && isActiveWindowChange(event)) {
                windowsObserved = true;
                boolean enabled = getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE)
                        .getBoolean(HomeLogcatWatcher.KEY_WINDOWS_CHANGED_ENABLED, false);
                log("TYPE_WINDOWS_CHANGED active candidate; enabled=" + enabled);
                if (enabled) requestHome("windows-changed", false);
            }
            return;
        }
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkgValue = event.getPackageName();
        CharSequence clsValue = event.getClassName();
        if (pkgValue == null) return;
        String pkg = pkgValue.toString();
        String cls = clsValue == null ? null : clsValue.toString();
        log("window " + pkg + "/" + cls);

        HomeEvidence.Destination observed = destination(pkg);
        if (isLauncher(observed)) {
            if (HomeLaunchPolicy.isTransientWindowClass(cls)) {
                log("ignored launcher helper window " + cls + " during HOME");
                return;
            }
            onTargetLauncherVisible("window", observed);
            return;
        }
        if (isAmazonHomeEvent(pkg, cls)) {
            onAmazonHome();
            return;
        }
        if (AMAZON.equals(pkg) || FIRE_HOME_STARTER.equals(pkg)) {
            onAmazonNonHome(cls);
            return;
        }
        if ("com.android.systemui".equals(pkg) || "android".equals(pkg)) return;

        boolean own = getPackageName().equals(pkg);
        if (own && (cls == null || !cls.contains("ManagerActivity"))) return;
        onUserWindow(pkg, cls);
    }

    private void onAmazonHome() {
        onAmazonHome = true;
        targetFront = false;
        lastHomeSignalAt = SystemClock.elapsedRealtime();
        cancelSettle();
        if (paused) {
            cancelRetry();
            cancelAlarm();
            homeRequested = false;
            clearPendingHomeTiming();
                return;
        }
        keyPath = false;
        requestHome("window", false);
    }

    private void requestHome(String source, boolean availabilityChecked) {
        if (paused || !masterEnabled() || launchPolicy == null) return;
        if (!availabilityChecked && !targetAvailable()) {
            log("Target/fallback launcher not installed; leaving Amazon home visible");
            cancelRetry();
            cancelAlarm();
            homeRequested = false;
            clearPendingHomeTiming();
                return;
        }
        long now = SystemClock.elapsedRealtime();
        HomeRequestGate.SignalKind signalKind;
        if ("settle".equals(source) || ("screen-on".equals(source) && onAmazonHome)) {
            signalKind = HomeRequestGate.SignalKind.RECOVERY;
        } else if ("window".equals(source)) {
            signalKind = HomeRequestGate.SignalKind.WINDOW;
        } else {
            signalKind = HomeRequestGate.SignalKind.EARLY;
        }
        if (!homeGate.allow(now, homeRequested, signalKind)) {
            log("HOME duplicado absorvido pelo limitador (origem=" + source + ", tipo=" + signalKind + ")");
            return;
        }
        // A gate-approved new physical press supersedes any retry/key verification from
        // the previous press. Do not let a stale callback race the fresh launch.
        handler.removeCallbacks(retry);
        handler.removeCallbacks(keyVerify);
        homeRequested = true;
        keyPath = "key".equals(source);
        lastHomeSignalAt = now;
        cancelSettle();
        requestWall = System.currentTimeMillis();
        timingStart = now;
        lastOutcome = Outcome.WAITING;
        handler.removeCallbacks(expire);
        handler.postDelayed(expire, REQUEST_EXPIRY_MS);
        launchPolicy.request(now);
        log("HOME requested by " + source + "; attempts=" + launchPolicy.getAttempts());
        pump(now);
    }

    private void launchQuiet() {
        requestWall = System.currentTimeMillis();
        lastHomeSignalAt = SystemClock.elapsedRealtime();
        LauncherCatalog.Target target = resolveTarget();
        if (target == null) return;
        boolean launched = Build.VERSION.SDK_INT >= 29 ? tryDirectLaunch(target) : scheduleAlarmLaunch(target);
        log("quiet refresh; target=" + target.packageName + " accepted=" + launched);
        scheduleSettleCheck(1);
    }

    private void pump(long now) {
        if (!homeRequested || paused || launchPolicy == null) return;
        if (!launchPolicy.take(now)) {
            scheduleRetry(now);
            return;
        }
        LauncherCatalog.Target target = resolveTarget();
        if (target == null) {
            log("no launchable target available; cancelling HOME request");
            finishHomeRequest();
            clearPendingHomeTiming();
            return;
        }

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
        if (!homeRequested || paused || launchPolicy == null) return;
        String[] top = topForeground(3000L, requestWall);
        if (top == null || HomeLaunchPolicy.isTransientWindowClass(top[1])
                || "com.android.systemui".equals(top[0]) || "android".equals(top[0])) {
            lastOutcome = Outcome.UNCERTAIN;
            log("key launch unconfirmed; waiting for window or expiry");
            return;
        }
        HomeEvidence.Destination observed = destination(top[0]);
        if (isLauncher(observed)) {
            onTargetLauncherVisible("key-verify", observed);
            return;
        }
        if (!isAmazonHomeEvent(top[0], top[1])) {
            // A foreground transition after this key may be an intentional user choice.
            lastOutcome = Outcome.OTHER;
            targetFront = false;
            finishHomeRequest();
            clearPendingHomeTiming();
            return;
        }
        log("system home still in front after key; falling back to retries");
        keyPath = false;
        long now = SystemClock.elapsedRealtime();
        if (!launchPolicy.isActive()) launchPolicy.request(now);
        pump(now);
    }

    private void retryHome() {
        if (!homeRequested || paused || launchPolicy == null || !launchPolicy.isActive()) return;
        long now = SystemClock.elapsedRealtime();
        pump(now);
    }

    private void scheduleRetry(long now) {
        handler.removeCallbacks(retry);
        if (launchPolicy == null) return;
        long delay = launchPolicy.delay(now);
        if (delay >= 0L) handler.postDelayed(retry, delay);
    }

    private void cancelRetry() {
        handler.removeCallbacks(retry);
        handler.removeCallbacks(keyVerify);
        if (launchPolicy != null) launchPolicy.cancel();
    }

    private boolean tryDirectLaunch(LauncherCatalog.Target target) {
        if (target == null) return false;
        try {
            startActivity(LauncherController.buildLaunchIntent(this, target),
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
            // AlarmManager replaces an existing alarm with the same PendingIntent. A new
            // physical HOME press can therefore re-arm the exact launch even while a prior
            // transition is pending, instead of being swallowed by an in-flight flag.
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
        Intent intent = LauncherController.buildLaunchIntent(context, target);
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
            if (alarms != null && target != null) alarms.cancel(launch(context, target));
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
        boolean hadRequest = homeRequested || onAmazonHome;
        targetFront = true;
        if (hadRequest) {
            lastOutcome = observed == HomeEvidence.Destination.PRIMARY
                    ? Outcome.PRIMARY : Outcome.FALLBACK;
        }
        if ("window".equals(source) && hadRequest) recordTargetArrival();
        else clearPendingHomeTiming();
        finishHomeRequest();
        RamGuardian.scheduleAfterHome(this);
        if (hadRequest) scheduleSettleCheck(2);
        log("Target launcher visible via " + source);
    }

    private boolean pendingHome() {
        return homeRequested || onAmazonHome;
    }

    private void onUserWindow(String pkg, String cls) {
        boolean transientWindow = HomeLaunchPolicy.isTransientWindowClass(cls);
        long now = SystemClock.elapsedRealtime();
        if (pendingHome() && (transientWindow || now - lastHomeSignalAt < TAKEOVER_GRACE_MS)) {
            log("ignored transient window " + pkg + "/" + cls + " during HOME");
            return;
        }
        boolean hadRequest = pendingHome();
        if (hadRequest) lastOutcome = Outcome.OTHER;
        if (!transientWindow) targetFront = false;
        cancelSettle();
        finishHomeRequest();
        clearPendingHomeTiming();
        if (hadRequest) log("HOME cancelled because " + pkg + " is in front");
        if (!getPackageName().equals(pkg)) RamGuardian.recordForegroundApp(this, pkg);
    }

    private void onAmazonNonHome(String cls) {
        long now = SystemClock.elapsedRealtime();
        if (homeRequested && !paused && (HomeLaunchPolicy.isTransientWindowClass(cls)
                || now - lastHomeSignalAt < AMAZON_TRANSITION_GRACE_MS)) {
            log("ignored Amazon helper window " + cls + " during HOME");
            return;
        }
        boolean hadRequest = pendingHome();
        targetFront = false;
        cancelSettle();
        finishHomeRequest();
        clearPendingHomeTiming();
        if (hadRequest) log("HOME cancelled because Amazon non-home window is in front");
    }

    private void finishHomeRequest() {
        cancelRetry();
        cancelAlarm();
        handler.removeCallbacks(expire);
        homeRequested = false;
        onAmazonHome = false;
        keyPath = false;
        if (masterEnabled()) paused = false;
    }

    private void expireRequest() {
        if (!homeRequested && !onAmazonHome) return;
        lastOutcome = Outcome.EXPIRED;
        log("HOME request expired without confirmation");
        finishHomeRequest();
        clearPendingHomeTiming();
    }

    private void scheduleSettleCheck(int checks) {
        settleChecksLeft = checks;
        handler.removeCallbacks(settleCheck);
        handler.postDelayed(settleCheck, SETTLE_CHECK_MS);
    }

    private void cancelSettle() {
        settleChecksLeft = 0;
        handler.removeCallbacks(settleCheck);
    }

    private void verifySettled() {
        if (paused || pendingHome() || launchPolicy == null || !targetAvailable()) return;
        String[] top = topForeground(3000L, requestWall);
        long now = SystemClock.elapsedRealtime();
        if (now - settleWindowStart > SETTLE_RELAUNCH_WINDOW_MS) {
            settleWindowStart = now;
            settleRelaunches = 0;
        }
        if (top != null && isAmazonHomeEvent(top[0], top[1])
                && settleRelaunches < SETTLE_MAX_RELAUNCHES) {
            settleRelaunches++;
            log("Amazon home on top after settle; relaunching active/fallback launcher");
            targetFront = false;
            settleChecksLeft = 0;
            keyPath = false;
            requestHome("settle", false);
            return;
        }
        if (--settleChecksLeft > 0) handler.postDelayed(settleCheck, SETTLE_RECHECK_MS);
    }

    private String[] topForeground(long windowMs, long since) {
        try {
            if (!RamGuardian.hasUsageAccess(this)) return null;
            UsageStatsManager usage = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            if (usage == null) return null;
            long now = System.currentTimeMillis();
            long start = Math.max(now - windowMs, since);
            if (start >= now) return null;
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
            return evidence.top();
        } catch (Throwable ignored) {
            return null;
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
        Log.i(ProductIdentity.LOG_TAG, "guard: " + message + " (amazonHome=" + onAmazonHome
                + " requested=" + homeRequested + " paused=" + paused + ")");
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        RamGuardian.onSystemTrimMemory(this, level);
    }

    @Override public void onInterrupt() { }
}
