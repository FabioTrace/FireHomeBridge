package com.firehome.manager;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.util.DisplayMetrics;
import android.view.FrameMetrics;
import android.view.Gravity;
import android.view.FocusFinder;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.DateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Native, remote-friendly Fire TV launcher manager with HOME routing and recovery controls.
 * Compatible with Android API 25–36 (Android-based Fire OS 6/7/8/14/16).
 */
public final class ManagerActivity extends Activity {
    private static final int REQ_PICK_APK = 4102;
    private static final String APP_VERSION = ProductIdentity.VERSION;

    private static final int BG = 0xFF070C14;
    private static final int PANEL = 0xFF0F1826;
    private static final int PANEL_ALT = 0xFF162336;
    private static final int PANEL_FOCUS = 0xFF1A3550;
    private static final int BORDER = 0xFF21324B;
    private static final int ACCENT = 0xFF38BDF8;
    private static final int TEXT = 0xFFF8FAFC;
    private static final int MUTED = 0xFF9FB2C9;
    private static final int OK = 0xFF34D399;
    private static final int WARN = 0xFFFBBF24;
    private static final int CRIT = 0xFFF87171;

    private static final String[] PAGES = {"INÍCIO", "LAUNCHERS", "DESEMPENHO", "CONFIGURAÇÕES", "REGISTROS"};

    private LinearLayout pageContent;
    private ScrollView pageScroll;
    private TextView globalStatus;
    private TextView headerSubtitle;
    private TextView headerVersion;
    private Button selfUpdateButton;
    private boolean selfCheckRunning;
    private boolean manualUpdateRequested;
    private boolean alternateSelfInstaller;
    private TextView homeEngineStateValue;
    private static final String SYSTEM_REVISION = "observed_system_revision";
    private boolean revisionChanged;
    private TextView readerValue;
    private TextView accessValue;
    private TextView outcomeValue;
    private TextView alarmStateValue;
    private TextView homeRamValue;
    private TextView homeLatencyValue;
    private TextView homeAutoCleanupValue;
    private TextView homeOverrideValue;
    private RamBarView homeRamBar;
    private TextView settingsEngineStateValue;
    private TextView settingsUsageStateValue;
    private TextView settingsAutoCleanupValue;
    private TextView settingsOverrideValue;

    private TextView launcherReleaseStatus;
    private String lastReleasePkg;
    private String lastReleaseTag;
    private boolean latestCheckInProgress;
    private static final int REQ_INSTALL = 4103;
    private static final int REQ_REMOVE = 4104;
    private static final int REQ_EXPORT = 4105;
    private static final int REQ_SELF_UPDATE = 4106;
    private boolean selfInstallerOpen;
    private boolean selfPermissionPending;
    private boolean exportPickerOpen;
    private boolean exportInProgress;
    private InstallerCache pendingApk;
    private String removingPackage;
    private boolean installerOpen;
    private boolean resumed;
    private boolean waitingForInstallPermission;
    private volatile boolean downloadInProgress;

    private String currentPage = "INÍCIO";
    private boolean lastRenderedPortrait;
    private boolean uiDetached;
    private Object backInvokedDispatcher;
    private Object backInvokedCallback;
    private boolean backInvokedRegistered;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService workerExecutor = Executors.newSingleThreadExecutor();
    // A slow GitHub lookup must not queue ahead of local RAM diagnostics.
    private final ExecutorService updateExecutor = Executors.newSingleThreadExecutor();
    private SharedPreferences history;

    private final Map<String, LinearLayout> navButtons = new HashMap<>();
    private final Map<String, ImageView> navIcons = new HashMap<>();
    private final Map<String, TextView> navLabels = new HashMap<>();

    // Live profiling runs only while Desempenho is visible.
    private boolean performanceMonitorRunning;
    private boolean frameMetricsRegistered;
    private boolean benchmarkRunning;
    private volatile int lastTrimLevelSeen = -1;
    private final RamScanHistory ramScanHistory = new RamScanHistory();
    private volatile int scanGeneration;
    private volatile int monitorGeneration;
    private boolean pssInFlight;
    private long nextPssAt;
    private TextView perfDecisions;
    private TextView homeFloorValue;
    private boolean refreshProcessesOnReturn;
    private volatile int cleanupGeneration;
    private int pendingManual = -1;

    private TextView perfRamValue;
    private TextView perfPressureValue;
    private RamBarView perfRamBar;
    private TextView perfPssValue;
    private TextView perfHeapValue;
    private TextView perfCpuValue;
    private TextView perfThermalValue;
    private TextView perfFrameValue;
    private TextView perfTrimValue;
    private TextView perfHomeLatencyValue;
    private TextView perfHomeAverageValue;
    private TextView perfHomeChecks;
    private TextView perfRamFollowUp;
    private TextView perfAutoAction;
    private TextView benchmarkValue;
    private MemoryTrendView memoryTrendView;

    private TextView processScanStatus;
    private TextView processCleanupResult;
    private Button batchCleanupButton;
    private LinearLayout processResults;
    private final List<ProcessCandidate> currentCandidates = new ArrayList<>();

    private long cpuPreviousWallMs = -1L;
    private long cpuPreviousMs = -1L;
    private double latestProcessCpuPercent = -1.0;
    private long frameCount;
    private long slowFrameCount;
    private long droppedFrameCallbacks;
    private long frameDurationTotalNs;
    private long maxFrameDurationNs;
    private long benchmarkStartedAt;
    private long benchmarkRamSum;
    private long benchmarkRamMin = Long.MAX_VALUE;
    private long benchmarkRamMax;
    private long benchmarkFirstRam = -1L;
    private long benchmarkLastRam = -1L;
    private int benchmarkSamples;
    private double benchmarkCpuPeak;
    private long benchmarkFramesAtStart;
    private long benchmarkSlowFramesAtStart;
    private long benchmarkDroppedCallbacksAtStart;

    private final Runnable performanceTicker = new Runnable() {
        @Override public void run() {
            if (!performanceMonitorRunning || !"DESEMPENHO".equals(currentPage) || isFinishing()) return;
            samplePerformance();
            main.postDelayed(this, benchmarkRunning ? 1000L : 2000L);
        }
    };

    private final Runnable homeTicker = new Runnable() {
        @Override public void run() {
            if (uiDetached || !"INÍCIO".equals(currentPage) || isFinishing() || BridgeState.isPaused(ManagerActivity.this)) return;
            refreshDynamicStatus();
            main.postDelayed(this, 3000L);
        }
    };

    private final Window.OnFrameMetricsAvailableListener frameMetricsListener =
            new Window.OnFrameMetricsAvailableListener() {
        @Override public void onFrameMetricsAvailable(Window window, FrameMetrics metrics, int dropCount) {
            if (!performanceMonitorRunning || !"DESEMPENHO".equals(currentPage)) return;
            droppedFrameCallbacks += Math.max(0, dropCount);
            long total = metrics.getMetric(FrameMetrics.TOTAL_DURATION);
            long deadline = frameDeadlineNs(metrics);
            boolean first = metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) != 0L;
            if (first || total <= 0L || deadline <= 0L) return;
            frameCount++;
            frameDurationTotalNs += total;
            if (total > deadline) slowFrameCount++;
            if (total > maxFrameDurationNs) maxFrameDurationNs = total;
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        applyImmersiveUi();
        history = getSharedPreferences("manager_history", MODE_PRIVATE);
        RamGuardian.syncPause(this);
        SharedPreferences controls = getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE);
        String baseline = controls.getString(SYSTEM_REVISION, null);
        if (baseline == null) controls.edit().putString(SYSTEM_REVISION, systemRevision()).apply();
        else revisionChanged = !baseline.equals(systemRevision());
        if (state != null) {
            installerOpen = state.getBoolean("installerOpen");
            waitingForInstallPermission = state.getBoolean("installPermission");
            removingPackage = state.getString("removingPackage");
            String savedPage = state.getString("currentPage");
            if (java.util.Arrays.asList(PAGES).contains(savedPage)) currentPage = savedPage;
            else if (state.getBoolean("launcherPage")) currentPage = "LAUNCHERS";
            exportPickerOpen = state.getBoolean("exportPickerOpen");
            selfInstallerOpen = state.getBoolean("selfInstallerOpen");
            selfPermissionPending = state.getBoolean("selfPermissionPending");
            alternateSelfInstaller = state.getBoolean("alternateSelfInstaller");
            if (exportPickerOpen) currentPage = "REGISTROS";
        }
        pendingApk = InstallerCache.restore(this);
        SelfUpdate.restore(this);
        logEvent("Gerenciador aberto (v" + APP_VERSION + ")");
        buildShell();
        showPage(currentPage);
        if (!pageContent.isInTouchMode()) focusActiveTab();
        registerPredictiveBackCallback();
    }

    /**
     * Keeps the TV canvas immersive while respecting safe insets on Android 15/16,
     * where edge-to-edge is enforced for apps targeting API 35+.
     */
    private void applyImmersiveUi() {
        try {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            getWindow().getDecorView().setSystemUiVisibility(flags);
        } catch (Throwable ignored) { }
    }

    private void applySafeInsets(View root) {
        if (root == null || Build.VERSION.SDK_INT < 35) return;
        final int baseLeft = root.getPaddingLeft();
        final int baseTop = root.getPaddingTop();
        final int baseRight = root.getPaddingRight();
        final int baseBottom = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            // Stable insets remain available while immersive system bars are temporarily hidden.
            int left = Math.max(0, insets.getStableInsetLeft());
            int top = Math.max(0, insets.getStableInsetTop());
            int right = Math.max(0, insets.getStableInsetRight());
            int bottom = Math.max(0, insets.getStableInsetBottom());
            view.setPadding(baseLeft + left, baseTop + top,
                    baseRight + right, baseBottom + bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    /** Uses the public predictive-back callback through reflection to preserve minSdk 25. */
    private void registerPredictiveBackCallback() {
        if (Build.VERSION.SDK_INT < 33 || backInvokedRegistered) return;
        try {
            Class<?> callbackClass = Class.forName("android.window.OnBackInvokedCallback");
            Class<?> dispatcherClass = Class.forName("android.window.OnBackInvokedDispatcher");
            Object dispatcher = Activity.class.getMethod("getOnBackInvokedDispatcher").invoke(this);
            Object callback = java.lang.reflect.Proxy.newProxyInstance(
                    callbackClass.getClassLoader(), new Class<?>[] { callbackClass },
                    (proxy, method, args) -> {
                        if ("onBackInvoked".equals(method.getName())) {
                            handleBackNavigation();
                            return null;
                        }
                        if ("toString".equals(method.getName())) return "FireHomeBridgeBackCallback";
                        if ("hashCode".equals(method.getName())) return Integer.valueOf(System.identityHashCode(proxy));
                        if ("equals".equals(method.getName())) return Boolean.valueOf(args != null && args.length == 1 && proxy == args[0]);
                        return null;
                    });
            dispatcherClass.getMethod("registerOnBackInvokedCallback", Integer.TYPE, callbackClass)
                    .invoke(dispatcher, Integer.valueOf(0), callback);
            backInvokedDispatcher = dispatcher;
            backInvokedCallback = callback;
            backInvokedRegistered = true;
        } catch (Throwable failure) {
            // Legacy onBackPressed remains as a fallback if the OEM has an incomplete API.
            android.util.Log.w(ProductIdentity.LOG_TAG, "Predictive Back indisponível; usando fallback", failure);
        }
    }

    private void unregisterPredictiveBackCallback() {
        if (!backInvokedRegistered || backInvokedDispatcher == null || backInvokedCallback == null) return;
        try {
            Class<?> callbackClass = Class.forName("android.window.OnBackInvokedCallback");
            Class<?> dispatcherClass = Class.forName("android.window.OnBackInvokedDispatcher");
            dispatcherClass.getMethod("unregisterOnBackInvokedCallback", callbackClass)
                    .invoke(backInvokedDispatcher, backInvokedCallback);
        } catch (Throwable failure) {
            android.util.Log.w(ProductIdentity.LOG_TAG, "Não foi possível remover callback Back", failure);
        } finally {
            backInvokedDispatcher = null;
            backInvokedCallback = null;
            backInvokedRegistered = false;
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersiveUi();
    }

    @Override protected void onStart() {
        super.onStart();
        if (uiDetached && !isFinishing()) {
            uiDetached = false;
            buildShell();
            showPage(currentPage);
        } else if (refreshProcessesOnReturn && "DESEMPENHO".equals(currentPage)) {
            scanBackgroundProcesses();
        }
        refreshProcessesOnReturn = false;
    }

    @Override protected void onResume() {
        super.onResume();
        RamGuardian.syncPause(this);
        boolean masterEnabled = BridgeState.homeEnabled(this);
        if (Build.VERSION.SDK_INT < 28) {
            if (masterEnabled && RamGuardian.hasUsageAccess(this)) Keeper.start(this);
            else Keeper.stop(this);
        }
        if (Build.VERSION.SDK_INT >= 28) {
            if (Build.VERSION.SDK_INT == 28 && masterEnabled && Guard.isConnected()) AlarmTuning.engage(this);
            else AlarmTuning.release(this);
            Guard.refreshAlarmTuning();
        }
        resumed = true;
        Guard.managerResumed();
        if (accessValue != null) accessValue.setText(Guard.accessStatus(this));
        SelfUpdateSession.attach(this);
        boolean returned = installerOpen;
        boolean permission = waitingForInstallPermission;
        installerOpen = waitingForInstallPermission = false;
        pendingApk = InstallerCache.restore(this);
        String notice = reconcilePackages(returned);
        refreshDynamicStatus();
        if ("INÍCIO".equals(currentPage)) scheduleHomeRefresh();
        refreshUpdateNotice();
        if ("DESEMPENHO".equals(currentPage)) startPerformanceMonitor();
        else if ("LAUNCHERS".equals(currentPage)) showPage("LAUNCHERS");
        if (notice != null) setGlobalNotice(notice);
        if (permission && pendingApk != null) {
            if (canInstallUnknownSources()) startInstaller();
            else setGlobalNotice("Autorização pendente. Retome a instalação quando quiser.");
        }
        if (selfInstallerOpen || selfPermissionPending) {
            boolean permissionReturn = selfPermissionPending;
            selfInstallerOpen = selfPermissionPending = false;
            if (SelfUpdate.restore(this) != null) {
                if (permissionReturn && canInstallUnknownSources() && "INÍCIO".equals(currentPage))
                    prepareSelfInstall();
                else setGlobalNotice("Atualização não concluída. Retome pelo botão na aba Início.");
            }
        }
        onSelfUpdateSessionChanged();
        if (!SelfUpdateSession.active(this)) maybeCheckUpdate(false);
    }

    @Override protected void onPause() {
        SelfUpdateSession.detach(this);
        resumed = false;
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("installerOpen", installerOpen);
        out.putBoolean("installPermission", waitingForInstallPermission);
        out.putString("removingPackage", removingPackage);
        out.putBoolean("launcherPage", "LAUNCHERS".equals(currentPage));
        out.putString("currentPage", currentPage);
        out.putBoolean("exportPickerOpen", exportPickerOpen);
        out.putBoolean("selfInstallerOpen", selfInstallerOpen);
        out.putBoolean("selfPermissionPending", selfPermissionPending);
        out.putBoolean("alternateSelfInstaller", alternateSelfInstaller);
        super.onSaveInstanceState(out);
    }

    // Some TV installers return RESULT_CANCELED even on success. Confirm the package,
    // version and activity before changing anything in the catalog.
    private String reconcilePackages(boolean returned) {
        String removed = removingPackage;
        removingPackage = null;
        if (removed != null) {
            try {
                getPackageManager().getPackageInfo(removed, 0);
                return "O pacote continua instalado. Seleção preservada.";
            } catch (PackageManager.NameNotFoundException missing) {
                RamGuardian.forgetForegroundApp(this, removed);
                sendHomeControl(Guard.ACTION_TARGET_CHANGED);
                logEvent("Remoção confirmada: " + removed);
                return "Pacote removido. Destino HOME atualizado.";
            }
        }
        if (pendingApk == null) return returned ? "Arquivo indisponível. Confira o catálogo." : null;
        InstallerPolicy.Result status = pendingApk.result(this);
        if (status == InstallerPolicy.Result.PENDING) {
            return returned ? "Instalação não confirmada. Você pode retomar ou descartar o APK." : null;
        }
        String pkg = pendingApk.pkg;
        String cls = LauncherController.resolveMainActivity(this, pkg);
        if (status == InstallerPolicy.Result.INSTALLED && pendingApk.external && !cls.isEmpty()
                && LauncherCatalog.findBuiltIn(pkg) == null && !isManuallyRegisteredLauncher(pkg)) {
            LauncherController.registerCustomLauncher(this, pkg, cls, LauncherController.resolveAppLabel(this, pkg));
        }
        pendingApk.discard(this);
        pendingApk = null;
        sendHomeControl(Guard.ACTION_TARGET_CHANGED);
        if (status == InstallerPolicy.Result.NEWER) return "O aparelho já tem uma versão mais recente.";
        if (cls.isEmpty()) return "Pacote instalado sem atividade de abertura detectada.";
        logEvent("Versão instalada confirmada: " + pkg);
        return "Versão instalada confirmada. Confira o destino HOME no catálogo.";
    }

    @Override protected void onStop() {
        refreshProcessesOnReturn = "DESEMPENHO".equals(currentPage);
        scanGeneration++;
        cleanupGeneration++;
        if (processCleanupResult != null) processCleanupResult.setText("");
        stopPerformanceMonitor();
        main.removeCallbacks(homeTicker);
        if (processResults != null) processResults.removeAllViews();
        currentCandidates.clear();
        super.onStop();
    }

    @Override protected void onDestroy() {
        unregisterPredictiveBackCallback();
        stopPerformanceMonitor();
        main.removeCallbacksAndMessages(null);
        workerExecutor.shutdownNow();
        updateExecutor.shutdownNow();
        super.onDestroy();
    }

    private boolean inPage(View view) {
        if (pageScroll == null) return false;
        for (View current = view; current != null; ) {
            if (current == pageScroll) return true;
            android.view.ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
        }
        return false;
    }

    private boolean focusActiveTab() {
        if (uiDetached || pageContent == null) return false;
        LinearLayout active = navButtons.get(currentPage);
        if (active == null || !active.requestFocus()) return false;
        if (pageScroll != null) pageScroll.scrollTo(0, 0);
        return true;
    }

    private void handleBackNavigation() {
        LinearLayout active = navButtons.get(currentPage);
        if (!uiDetached && active != null && !active.hasFocus() && focusActiveTab()) {
            return; // Keep the current page; only return to its tab.
        }
        finish();
    }

    private View horizontalTarget(View focused, int direction) {
        if (pageScroll == null || focused == pageScroll || !inPage(focused)) return null;
        Rect from = new Rect(), to = new Rect();
        focused.getDrawingRect(from);
        pageScroll.offsetDescendantRectToMyCoords(focused, from);
        View best = null;
        long score = Long.MAX_VALUE;
        for (View candidate : pageScroll.getFocusables(direction < 0 ? View.FOCUS_LEFT : View.FOCUS_RIGHT)) {
            if (candidate == focused || candidate == pageScroll || candidate == pageContent
                    || !candidate.isEnabled() || !candidate.isShown() || !inPage(candidate)) continue;
            candidate.getDrawingRect(to);
            pageScroll.offsetDescendantRectToMyCoords(candidate, to);
            long next = TabNavigation.horizontalScore(from.left, from.top, from.right, from.bottom,
                    to.left, to.top, to.right, to.bottom, direction);
            if (next < score) { score = next; best = candidate; }
        }
        return best;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        View focused = getCurrentFocus();
        if (inPage(focused)) {
            if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                // Consume both edges; native focus search must never escape into tabs.
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    View next = horizontalTarget(focused, code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                    if (next != null) next.requestFocus();
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_UP && event.getAction() == KeyEvent.ACTION_DOWN
                    && !pageScroll.canScrollVertically(-1)) {
                View next = FocusFinder.getInstance().findNextFocus(pageScroll,
                        focused == pageScroll ? null : focused, View.FOCUS_UP);
                boolean hasAbove = next != null && next != focused && next != pageScroll && inPage(next);
                if (TabNavigation.returnToActive(true, true, hasAbove) && focusActiveTab()) return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public void onBackPressed() {
        handleBackNavigation();
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        lastTrimLevelSeen = level;
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            stopPerformanceMonitor();
            if (!benchmarkRunning) releaseUiResources();
        }
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE
                && !waitingForInstallPermission && !installerOpen && removingPackage == null
                && !downloadInProgress && !latestCheckInProgress && !selfInstallerOpen && !selfPermissionPending
                && !exportPickerOpen
                && !exportInProgress && !benchmarkRunning && !isFinishing()) {
            finish();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SELF_UPDATE) {
            selfInstallerOpen = false;
            if (resultCode != RESULT_OK) {
                String detail = data == null ? "" : data.getStringExtra("android.content.pm.extra.STATUS_MESSAGE");
                logEvent("Instalador de atualização: resultado " + resultCode + (detail == null || detail.isEmpty() ? "" : " · " + detail));
                setGlobalNotice("Atualização não concluída. Consulte Registros.");
            }
            return;
        }
        if (requestCode == REQ_EXPORT) {
            exportPickerOpen = false;
            if (resultCode == RESULT_OK && data != null && data.getData() != null)
                exportDiagnostics(data.getData());
            return;
        }
        if (requestCode == REQ_PICK_APK && resultCode == RESULT_OK && data != null && data.getData() != null) {
            importExternalApkFromUri(data.getData());
        }
    }

    private void releaseUiResources() {
        if (uiDetached) return;
        uiDetached = true;
        ramScanHistory.begin(-1L);
        scanGeneration++;
        cleanupGeneration++;
        main.removeCallbacks(homeTicker);
        if (memoryTrendView != null) memoryTrendView.clearSamples();
        if (processResults != null) processResults.removeAllViews();
        if (pageContent != null) pageContent.removeAllViews();
        navButtons.clear();
        navIcons.clear();
        navLabels.clear();
        currentCandidates.clear();
        pageContent = null;
        pageScroll = null;
        globalStatus = null;
        headerSubtitle = null;
        headerVersion = null;
        selfUpdateButton = null;
        homeEngineStateValue = null;
        readerValue = null;
        accessValue = null;
        outcomeValue = null;
        alarmStateValue = null;
        homeRamValue = null;
        homeFloorValue = null;
        perfDecisions = null;
        homeLatencyValue = null;
        homeAutoCleanupValue = null;
        homeOverrideValue = null;
        homeRamBar = null;
        settingsEngineStateValue = null;
        settingsUsageStateValue = null;
        settingsAutoCleanupValue = null;
        settingsOverrideValue = null;
        launcherReleaseStatus = null;
        perfRamValue = null;
        perfPressureValue = null;
        perfRamBar = null;
        perfPssValue = null;
        perfHeapValue = null;
        perfCpuValue = null;
        perfThermalValue = null;
        perfFrameValue = null;
        perfTrimValue = null;
        perfHomeLatencyValue = null;
        perfHomeAverageValue = null;
        perfHomeChecks = null;
        perfRamFollowUp = null;
        perfAutoAction = null;
        benchmarkValue = null;
        memoryTrendView = null;
        processScanStatus = null;
        processCleanupResult = null;
        batchCleanupButton = null;
        processResults = null;
        try { setContentView(new View(this)); }
        catch (Throwable ignored) { }
    }

    private boolean isPortrait() {
        Configuration cfg = getResources().getConfiguration();
        if (cfg != null && cfg.orientation == Configuration.ORIENTATION_PORTRAIT) return true;
        if (cfg != null && cfg.orientation == Configuration.ORIENTATION_LANDSCAPE) return false;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        return dm != null && dm.heightPixels > dm.widthPixels;
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (uiDetached) return;
        boolean portraitNow = isPortrait();
        if (portraitNow != lastRenderedPortrait) {
            String activePage = currentPage;
            buildShell();
            showPage(activePage);
            LinearLayout activeNav = navButtons.get(activePage);
            if (activeNav != null) activeNav.requestFocus();
        }
    }

    private int dp(float value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }

    private GradientDrawable panelDrawable(int color, int strokeColor, int strokeWidth, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (strokeWidth > 0) d.setStroke(dp(strokeWidth), strokeColor);
        return d;
    }

    private Drawable resolveVectorIcon(String drawableName, int fallbackResId, int tintColor) {
        try {
            int id = getResources().getIdentifier(drawableName, "drawable", getPackageName());
            Drawable d = getResources().getDrawable(id != 0 ? id : fallbackResId, getTheme());
            if (d != null) {
                d = d.mutate();
                d.setColorFilter(tintColor, PorterDuff.Mode.SRC_IN);
            }
            return d;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void buildShell() {
        boolean portrait = isPortrait();
        lastRenderedPortrait = portrait;
        navButtons.clear();
        navIcons.clear();
        navLabels.clear();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(portrait ? 14 : 32), dp(portrait ? 12 : 20), dp(portrait ? 14 : 32), dp(portrait ? 10 : 14));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);
        ImageView brandIcon = new ImageView(this);
        brandIcon.setImageResource(R.drawable.fire_home_manager_icon);
        brandIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int iconSize = dp(portrait ? 38 : 44);
        LinearLayout.LayoutParams brandIconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        brandIconLp.rightMargin = dp(portrait ? 10 : 14);
        header.addView(brandIcon, brandIconLp);

        LinearLayout titleWrap = new LinearLayout(this);
        titleWrap.setOrientation(LinearLayout.VERTICAL);
        TextView brand = text(ProductIdentity.NAME, portrait ? 17 : 21, TEXT, true);
        // Let the header title wrap on narrow TV resolutions instead of clipping.
        titleWrap.addView(brand);
        LauncherCatalog.Target active = LauncherController.getActiveTarget(this);
        headerSubtitle = text("Launchers · HOME · desempenho · Alvo: " + active.label, 11, MUTED, false);
        headerSubtitle.setSingleLine(false);
        titleWrap.addView(headerSubtitle);
        header.addView(titleWrap, new LinearLayout.LayoutParams(0, -2, 1));

        headerVersion = text(safe(Build.MODEL) + " · v" + APP_VERSION, 11, ACCENT, true);
        headerVersion.setSingleLine(false);
        LinearLayout.LayoutParams verLp = new LinearLayout.LayoutParams(-2, -2);
        verLp.leftMargin = dp(8);
        header.addView(headerVersion, verLp);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        pageScroll = scroll;
        final int scrollId = 2001;
        scroll.setId(scrollId);
        scroll.setFillViewport(true);

        final int[] navIds = { 1001, 1002, 1003, 1004, 1005 };
        LinearLayout navWrapper = new LinearLayout(this);
        navWrapper.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams navWrapLp = new LinearLayout.LayoutParams(-1, -2);
        navWrapLp.topMargin = dp(portrait ? 10 : 12);
        navWrapLp.bottomMargin = dp(portrait ? 8 : 12);

        if (!portrait) {
            LinearLayout navRow = new LinearLayout(this);
            navRow.setOrientation(LinearLayout.HORIZONTAL);
            navRow.setGravity(Gravity.CENTER_VERTICAL);
            for (int i = 0; i < PAGES.length; i++) {
                LinearLayout item = navItem(PAGES[i], false);
                item.setId(navIds[i]);
                item.setNextFocusLeftId(navIds[Math.max(0, i - 1)]);
                item.setNextFocusRightId(navIds[Math.min(PAGES.length - 1, i + 1)]);
                item.setNextFocusDownId(scrollId);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                lp.setMargins(dp(4), 0, dp(4), 0);
                navRow.addView(item, lp);
            }
            navWrapper.addView(navRow, new LinearLayout.LayoutParams(-1, -2));
        } else {
            int[][] portraitRows = new int[][] { { 0, 1 }, { 2, 3 }, { 4 } };
            for (int r = 0; r < portraitRows.length; r++) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                int[] indices = portraitRows[r];
                for (int c = 0; c < indices.length; c++) {
                    int idx = indices[c];
                    LinearLayout item = navItem(PAGES[idx], true);
                    item.setId(navIds[idx]);
                    item.setNextFocusLeftId(navIds[Math.max(0, idx - 1)]);
                    item.setNextFocusRightId(navIds[Math.min(PAGES.length - 1, idx + 1)]);
                    item.setNextFocusUpId(r == 0 ? navIds[4] : navIds[r == 1 ? idx - 2 : 2]);
                    item.setNextFocusDownId(r == 2 ? scrollId : navIds[Math.min(4, idx + 2)]);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                    lp.setMargins(dp(3), 0, dp(3), r < portraitRows.length - 1 ? dp(6) : 0);
                    row.addView(item, lp);
                }
                navWrapper.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
        }
        root.addView(navWrapper, navWrapLp);

        pageContent = new LinearLayout(this);
        pageContent.setOrientation(LinearLayout.VERTICAL);
        pageContent.setPadding(0, dp(2), 0, dp(14));
        scroll.addView(pageContent, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        globalStatus = text("", portrait ? 11 : 12, MUTED, false);
        globalStatus.setPadding(dp(2), dp(8), dp(2), 0);
        globalStatus.setVisibility(View.GONE);
        root.addView(globalStatus);
        applySafeInsets(root);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 35) root.requestApplyInsets();
    }

    private void setGlobalNotice(String msg) {
        if (globalStatus == null) return;
        if (msg == null || msg.trim().isEmpty()) {
            globalStatus.setText("");
            globalStatus.setVisibility(View.GONE);
        } else {
            globalStatus.setText(msg);
            globalStatus.setVisibility(View.VISIBLE);
        }
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private String iconNameForPage(String page) {
        if ("INÍCIO".equals(page)) return "ic_fhm_home";
        if ("LAUNCHERS".equals(page)) return "ic_fhm_launchers";
        if ("DESEMPENHO".equals(page)) return "ic_fhm_perf";
        if ("CONFIGURAÇÕES".equals(page)) return "ic_fhm_settings";
        return "ic_fhm_logs";
    }

    private int fallbackIconForPage(String page) {
        if ("INÍCIO".equals(page)) return android.R.drawable.ic_menu_view;
        if ("LAUNCHERS".equals(page)) return android.R.drawable.ic_menu_sort_by_size;
        if ("DESEMPENHO".equals(page)) return android.R.drawable.ic_menu_manage;
        if ("CONFIGURAÇÕES".equals(page)) return android.R.drawable.ic_menu_preferences;
        return android.R.drawable.ic_menu_recent_history;
    }

    private String displayLabelForPage(String page) {
        if ("INÍCIO".equals(page)) return "Início";
        if ("LAUNCHERS".equals(page)) return "Launchers";
        if ("DESEMPENHO".equals(page)) return "Desempenho";
        if ("CONFIGURAÇÕES".equals(page)) return "Configurações";
        return "Registros";
    }

    private LinearLayout navItem(final String page, boolean portrait) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER);
        item.setMinimumHeight(dp(portrait ? 42 : 46));
        item.setPadding(dp(portrait ? 6 : 10), dp(8), dp(portrait ? 6 : 10), dp(8));
        item.setFocusable(true);
        item.setClickable(true);
        ImageView icon = new ImageView(this);
        Drawable d = resolveVectorIcon(iconNameForPage(page), fallbackIconForPage(page), ACCENT);
        if (d != null) icon.setImageDrawable(d);
        int iconDim = dp(portrait ? 15 : 17);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconDim, iconDim);
        iconLp.rightMargin = dp(portrait ? 5 : 7);
        item.addView(icon, iconLp);
        TextView label = text(displayLabelForPage(page), portrait ? 12 : 12, TEXT, true);
        label.setSingleLine(false);
        label.setMaxLines(2);
        label.setGravity(Gravity.CENTER);
        item.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        navButtons.put(page, item);
        navIcons.put(page, icon);
        navLabels.put(page, label);
        applyNavStyle(page, false);
        item.setOnFocusChangeListener((v, focused) -> applyNavStyle(page, focused));
        item.setOnClickListener(v -> { if (!page.equals(currentPage)) showPage(page); });
        item.setOnKeyListener((view, code, event) -> {
            if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            // Only the tab strip handles these keys. The content, dialogs and
            // text fields keep their native focus and directional behavior.
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                int index = java.util.Arrays.asList(PAGES).indexOf(page);
                int next = TabNavigation.next(index, PAGES.length,
                        code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                if (next >= 0) {
                    String destination = PAGES[next];
                    LinearLayout tab = navButtons.get(destination);
                    if (tab != null && tab.requestFocus() && !destination.equals(currentPage))
                        showPage(destination);
                }
            }
            return true;
        });
        return item;
    }

    private void applyNavStyle(String page, boolean focused) {
        LinearLayout item = navButtons.get(page);
        ImageView icon = navIcons.get(page);
        TextView label = navLabels.get(page);
        if (item == null || icon == null || label == null) return;
        boolean active = page.equals(currentPage);
        int bg = focused ? PANEL_FOCUS : (active ? 0xFF15304A : PANEL_ALT);
        int stroke = focused ? ACCENT : (active ? 0xFF2F7CA6 : BORDER);
        int strokeWidth = focused ? 3 : (active ? 2 : 1);
        item.setBackground(panelDrawable(bg, stroke, strokeWidth, 12));
        int iconTint = focused ? TEXT : (active ? ACCENT : MUTED);
        Drawable d = resolveVectorIcon(iconNameForPage(page), fallbackIconForPage(page), iconTint);
        if (d != null) icon.setImageDrawable(d);
        label.setTextColor(focused || active ? TEXT : MUTED);
    }

    private void refreshNavStyles() {
        for (String page : PAGES) {
            LinearLayout item = navButtons.get(page);
            applyNavStyle(page, item != null && item.hasFocus());
        }
    }

    private String iconNameForAction(String label) {
        String upper = label == null ? "" : label.toUpperCase(Locale.US);
        if (upper.contains("ATUALIZ") || upper.contains("BAIXAR") || upper.contains("INSTALAR") || upper.contains("VERIFICAR") || upper.contains("APK")) return "ic_fhm_update";
        if (upper.contains("LAUNCHER") || upper.contains("CATÁLOGO") || upper.contains("USAR NO HOME") || upper.contains("RECUPERAÇÃO")) return "ic_fhm_launchers";
        if (upper.contains("LIBERAR") || upper.contains("RAM") || upper.contains("ANALISAR") || upper.contains("GUARDIÃO")) return "ic_fhm_ram";
        if (upper.contains("TESTE") || upper.contains("DESEMPENHO")) return "ic_fhm_perf";
        if (upper.contains("ABRIR ") || upper.contains("HOME")) return "ic_fhm_home";
        if (upper.contains("REGISTRO") || upper.contains("HISTÓRICO")) return "ic_fhm_logs";
        if (upper.contains("CONFIG") || upper.contains("ACESSIBILIDADE") || upper.contains("USO DE APPS") || upper.contains("TRANSIÇÃO") || upper.contains("COBERTURA")) return "ic_fhm_settings";
        return "ic_fhm_perf";
    }

    private Button actionButton(String label, boolean compact) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(TEXT);
        b.setTextSize(compact ? 11 : 13);
        b.setAllCaps(false);
        b.setSingleLine(false);
        b.setGravity(Gravity.CENTER);
        Drawable actionIcon = resolveVectorIcon(iconNameForAction(label), android.R.drawable.ic_menu_info_details, ACCENT);
        if (actionIcon != null) {
            b.setCompoundDrawablesWithIntrinsicBounds(actionIcon, null, null, null);
            b.setCompoundDrawablePadding(dp(compact ? 6 : 8));
        }
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(compact ? 42 : 48));
        b.setPadding(dp(compact ? 10 : 14), dp(8), dp(compact ? 10 : 14), dp(8));
        b.setFocusable(true);
        b.setFocusableInTouchMode(false);
        b.setTag(Boolean.FALSE);
        styleActionButton(b, false);
        b.setOnFocusChangeListener((v, focused) -> styleActionButton(b, focused));
        return b;
    }

    private void styleActionButton(Button b, boolean focused) {
        boolean primary = Boolean.TRUE.equals(b.getTag());
        int bg = focused ? PANEL_FOCUS : (primary ? 0xFF124666 : PANEL_ALT);
        int stroke = focused ? ACCENT : (primary ? 0xFF2D88B8 : BORDER);
        int strokeWidth = focused ? 3 : (primary ? 2 : 1);
        b.setBackground(panelDrawable(bg, stroke, strokeWidth, 12));
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        c.setBackground(panelDrawable(PANEL, BORDER, 1, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        pageContent.addView(c, lp);
        return c;
    }

    private void addDivider(LinearLayout box) {
        View v = new View(this);
        v.setBackgroundColor(0xFF1E2E46);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(1));
        lp.topMargin = dp(12);
        lp.bottomMargin = dp(10);
        box.addView(v, lp);
    }

    private TextView addLine(LinearLayout box, String label, String value) {
        boolean portrait = isPortrait();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setGravity(portrait ? Gravity.START : Gravity.CENTER_VERTICAL);
        TextView l = text(label, portrait ? 12 : 13, MUTED, false);
        TextView v = text(value, 13, TEXT, true);
        if (portrait) {
            row.addView(l, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(-1, -2);
            valLp.topMargin = dp(2);
            row.addView(v, valLp);
        } else {
            row.addView(l, new LinearLayout.LayoutParams(dp(190), -2));
            LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(0, -2, 1);
            valLp.leftMargin = dp(8);
            row.addView(v, valLp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(portrait ? 8 : 6);
        box.addView(row, lp);
        return v;
    }

    private TextView addMetricLine(LinearLayout box, String label, String initialValue) {
        boolean portrait = isPortrait();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setGravity(portrait ? Gravity.START : Gravity.CENTER_VERTICAL);
        TextView l = text(label, portrait ? 12 : 13, MUTED, false);
        TextView value = text(initialValue, 13, TEXT, true);
        if (portrait) {
            row.addView(l, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(-1, -2);
            valLp.topMargin = dp(2);
            row.addView(value, valLp);
        } else {
            row.addView(l, new LinearLayout.LayoutParams(dp(205), -2));
            LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(0, -2, 1);
            valLp.leftMargin = dp(8);
            row.addView(value, valLp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(portrait ? 8 : 6);
        box.addView(row, lp);
        return value;
    }

    private Button addButton(LinearLayout box, String label, Runnable action, boolean primary) {
        Button b = actionButton(label, false);
        b.setTag(Boolean.valueOf(primary));
        styleActionButton(b, b.hasFocus());
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        box.addView(b, lp);
        return b;
    }

    private void showPage(String page) {
        if (pageContent == null) { currentPage = page; return; }
        boolean changedPage = !page.equals(currentPage);
        if (!"DESEMPENHO".equals(page)) {
            scanGeneration++;
            cleanupGeneration++;
            stopPerformanceMonitor();
            if (processResults != null) processResults.removeAllViews();
            currentCandidates.clear();
        }
        if (!"INÍCIO".equals(page)) main.removeCallbacks(homeTicker);
        currentPage = page;
        LinearLayout activeNav = navButtons.get(currentPage);
        if (pageScroll != null && activeNav != null) pageScroll.setNextFocusUpId(activeNav.getId());
        refreshNavStyles();
        if (headerSubtitle != null) {
            LauncherCatalog.Target active = LauncherController.getActiveTarget(this);
            headerSubtitle.setText("Launchers · HOME · desempenho · Alvo: " + active.label);
        }
        selfUpdateButton = null;
        homeEngineStateValue = null;
        readerValue = null;
        accessValue = null;
        outcomeValue = null;
        alarmStateValue = null;
        homeRamValue = null;
        homeFloorValue = null;
        perfDecisions = null;
        homeLatencyValue = null;
        homeAutoCleanupValue = null;
        homeOverrideValue = null;
        homeRamBar = null;
        settingsEngineStateValue = null;
        settingsUsageStateValue = null;
        settingsAutoCleanupValue = null;
        settingsOverrideValue = null;
        launcherReleaseStatus = null;
        batchCleanupButton = null;
        perfRamValue = null;
        perfPressureValue = null;
        perfRamBar = null;
        perfPssValue = null;
        perfHeapValue = null;
        perfCpuValue = null;
        perfThermalValue = null;
        perfFrameValue = null;
        perfTrimValue = null;
        perfHomeLatencyValue = null;
        perfHomeAverageValue = null;
        perfHomeChecks = null;
        perfRamFollowUp = null;
        perfAutoAction = null;
        benchmarkValue = null;
        memoryTrendView = null;
        processScanStatus = null;
        processCleanupResult = null;
        processResults = null;
        pageContent.removeAllViews();
        if ("INÍCIO".equals(page)) showHome();
        else if ("LAUNCHERS".equals(page)) showLaunchers();
        else if ("DESEMPENHO".equals(page)) showPerformance();
        else if ("CONFIGURAÇÕES".equals(page)) showSettings();
        else showHistory();
        if (changedPage && pageScroll != null) {
            pageScroll.scrollTo(0, 0);
            if (!pageContent.isInTouchMode()) focusActiveTab();
        }
        refreshUpdateNotice();
        setGlobalNotice(null);
    }

    private void refreshDynamicStatus() {
        if (readerValue != null) readerValue.setText(watcherState(
                getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE)));
        if (outcomeValue != null) outcomeValue.setText(Guard.lastHomeOutcome());
        if (perfHomeChecks != null) perfHomeChecks.setText(Guard.homeDiagnostics());
        if (alarmStateValue != null) alarmStateValue.setText(alarmState());
        if (headerSubtitle != null) {
            LauncherCatalog.Target active = LauncherController.getActiveTarget(this);
            headerSubtitle.setText("Launchers · HOME · desempenho · Alvo: " + active.label);
        }
        if ("INÍCIO".equals(currentPage)) {
            if (homeEngineStateValue != null) homeEngineStateValue.setText(homeEngineState());
            updateHomeMemory();
            if (homeLatencyValue != null) homeLatencyValue.setText(homeLatencySummary());
            if (homeAutoCleanupValue != null) homeAutoCleanupValue.setText(autoCleanupStatus(false));
            if (homeOverrideValue != null) homeOverrideValue.setText(overrideContentionSummary());
        } else if ("CONFIGURAÇÕES".equals(currentPage)) {
            if (settingsEngineStateValue != null) settingsEngineStateValue.setText(homeEngineState());
            if (settingsUsageStateValue != null) settingsUsageStateValue.setText(usageAccessSummary());
            if (settingsAutoCleanupValue != null) settingsAutoCleanupValue.setText(autoCleanupStatus(false));
            if (settingsOverrideValue != null) settingsOverrideValue.setText(overrideContentionSummary());
        }
    }

    private LinearLayout detachedCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        c.setBackground(panelDrawable(PANEL, BORDER, 1, 14));
        return c;
    }

    private void addCardHeader(LinearLayout box, String kicker, String title) {
        TextView k = text(kicker.toUpperCase(Locale.US), 10, ACCENT, true);
        box.addView(k);
        TextView t = text(title, 15, TEXT, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(2);
        box.addView(t, lp);
    }

    private void toggleGlobalPause() {
        boolean next = !BridgeState.isPaused(this);
        if (!BridgeState.setPaused(this, next)) {
            setGlobalNotice("Não foi possível salvar o estado.");
            return;
        }
        RamGuardian.syncPause(this);
        scanGeneration++;
        cleanupGeneration++;
        main.removeCallbacks(homeTicker);
        stopPerformanceMonitor();
        Guard.syncMasterState(this);
        logEvent(next ? "Bridge pausado" : "Bridge retomado");
        showPage(currentPage);
        View button = findViewById(3001);
        if (button != null) button.requestFocus();
        else focusActiveTab();
        setGlobalNotice(next ? "Pausado. HOME e limpeza de RAM suspensos." : "Bridge retomado.");
    }

    private void showHome() {
        boolean portrait = isPortrait();
        LauncherCatalog.Target active = LauncherController.getActiveTarget(this);
        LauncherCatalog.Target resolved = LauncherController.resolveActiveOrFallback(this);
        LauncherCatalog.Target fallback = LauncherController.getFallbackTarget(this);

        LinearLayout hero = card();
        TextView headline = text(resolved == null ? "Tela inicial da Amazon" : resolved.label, portraitTitleSize(), TEXT, true);
        hero.addView(headline);
        TextView desc = text(
                BridgeState.isPaused(this) ? "Bridge pausado" : (BridgeState.homeEnabled(this) ? "Launcher HOME" : "HOME desativado"),
                13, MUTED, false);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(-1, -2);
        dLp.topMargin = dp(4);
        dLp.bottomMargin = dp(12);
        hero.addView(desc, dLp);

        if (resolved == null) {
            TextView warnBox = text(
                    "Launcher não instalado. Selecione outro na aba Launchers.",
                    12, WARN, true);
            warnBox.setPadding(dp(12), dp(10), dp(12), dp(10));
            warnBox.setBackground(panelDrawable(0xFF261D12, WARN, 1, 10));
            LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(-1, -2);
            wLp.bottomMargin = dp(12);
            hero.addView(warnBox, wLp);
        } else if (!resolved.packageName.equals(active.packageName)) {
            TextView warnBox = text(
                    "Usando launcher alternativo: " + resolved.label + ".",
                    12, WARN, true);
            warnBox.setPadding(dp(12), dp(10), dp(12), dp(10));
            warnBox.setBackground(panelDrawable(0xFF261D12, WARN, 1, 10));
            LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(-1, -2);
            wLp.bottomMargin = dp(12);
            hero.addView(warnBox, wLp);
        }

        if (Guard.hasCompetingAccessibilityOverride(this)) {
            TextView warnBox = text(
                    "Dois serviços podem controlar HOME. Confira a substituição interna do launcher.",
                    12, WARN, true);
            warnBox.setPadding(dp(12), dp(10), dp(12), dp(10));
            warnBox.setBackground(panelDrawable(0xFF261D12, WARN, 1, 10));
            LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(-1, -2);
            wLp.bottomMargin = dp(12);
            hero.addView(warnBox, wLp);
        }

        LinearLayout heroActions = new LinearLayout(this);
        heroActions.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);

        Button openBtn = actionButton(resolved == null ? "Sem launcher disponível" : "Abrir " + resolved.label, false);
        openBtn.setEnabled(resolved != null);
        openBtn.setTag(Boolean.TRUE);
        styleActionButton(openBtn, false);
        openBtn.setOnClickListener(v -> openActiveLauncher());
        LinearLayout.LayoutParams openLp = portrait
                ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(0, -2, 1);
        if (!portrait) openLp.rightMargin = dp(6);
        heroActions.addView(openBtn, openLp);

        Button launchersBtn = actionButton("Trocar launcher", false);
        launchersBtn.setOnClickListener(v -> showPage("LAUNCHERS"));
        LinearLayout.LayoutParams lLp = portrait
                ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(0, -2, 1);
        if (portrait) lLp.topMargin = dp(8);
        else { lLp.leftMargin = dp(4); lLp.rightMargin = dp(4); }
        heroActions.addView(launchersBtn, lLp);

        Button perfBtn = actionButton("Gerenciar RAM", false);
        perfBtn.setOnClickListener(v -> showPage("DESEMPENHO"));
        LinearLayout.LayoutParams perfLp = portrait
                ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(0, -2, 1);
        if (portrait) perfLp.topMargin = dp(8);
        else perfLp.leftMargin = dp(6);
        heroActions.addView(perfBtn, perfLp);
        hero.addView(heroActions);
        Button pauseButton = addButton(hero, BridgeState.isPaused(this) ? "Retomar Bridge" : "Pausar Bridge",
                this::toggleGlobalPause, true);
        pauseButton.setId(3001);
        selfUpdateButton = addButton(hero, "Verificar atualização · v" + APP_VERSION, this::checkSelfUpdate, false);
        refreshUpdateNotice();

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);

        LinearLayout memory = detachedCard();
        addCardHeader(memory, "Memória", "RAM do dispositivo");
        homeRamBar = new RamBarView(this);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, dp(16));
        barLp.topMargin = dp(10);
        barLp.bottomMargin = dp(6);
        memory.addView(homeRamBar, barLp);
        homeRamValue = addLine(memory, "RAM disponível / total", "Lendo…");
        homeFloorValue = addLine(memory, "Meta / limite do sistema", "Lendo…");
        updateHomeMemory();
        addLine(memory, "Memória do aplicativo", ownMemorySummary());
        homeAutoCleanupValue = addLine(memory, "Limpeza automática", autoCleanupStatus(false));
        addLine(memory, "Protegidos · mais recente primeiro", RamGuardian.recentDisplay(this));

        LinearLayout device = detachedCard();
        addCardHeader(device, "Motor HOME", "Estado do HOME");
        SharedPreferences homeControls = getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE);
        addLine(device, "Launcher disponível", resolved == null ? "Tela Amazon" : resolved.label + " (" + packageVersion(resolved.packageName) + ")");
        addLine(device, "Launcher de recuperação", fallback == null ? "Não definido (usa tela Amazon)" : fallback.label);
        addLine(device, "Aparelho / Mecanismo", safe(Build.MODEL) + " · " + mechanismName());
        homeEngineStateValue = addLine(device, "Estado", homeEngineState());
        readerValue = addLine(device, "Detector antecipado", watcherState(homeControls));
        if (Build.VERSION.SDK_INT >= 28) accessValue = addLine(device, "Acessos auxiliares", Guard.accessStatus(this));
        if (Build.VERSION.SDK_INT >= 28) {
            outcomeValue = addLine(device, "Último HOME", Guard.lastHomeOutcome());
        }
        homeLatencyValue = addLine(device, "Latência", homeLatencySummary());
        addLine(device, "Aceleração", AlarmTuning.describe(this));
        if (revisionChanged) addLine(device, "Sistema atualizado", "Confira HOME e permissões em Configurações");
        homeOverrideValue = addLine(device, "Conflito de HOME", overrideContentionSummary());
        addDivider(device);
        addButton(device, "Gerenciar launchers", () -> showPage("LAUNCHERS"), false);

        if (portrait) {
            LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(-1, -2);
            mLp.bottomMargin = dp(12);
            grid.addView(memory, mLp);
            grid.addView(device, new LinearLayout.LayoutParams(-1, -2));
        } else {
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, -2, 1);
            leftLp.rightMargin = dp(6);
            LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, -2, 1);
            rightLp.leftMargin = dp(6);
            grid.addView(memory, leftLp);
            grid.addView(device, rightLp);
        }
        pageContent.addView(grid, new LinearLayout.LayoutParams(-1, -2));

        scheduleHomeRefresh();
    }

    private void scheduleHomeRefresh() {
        main.removeCallbacks(homeTicker);
        if (!BridgeState.isPaused(this)) main.postDelayed(homeTicker, 3000L);
    }

    private int portraitTitleSize() {
        return isPortrait() ? 20 : 23;
    }

    private void showLaunchers() {
        boolean portrait = isPortrait();
        LauncherCatalog.Target active = LauncherController.getActiveTarget(this);
        LauncherCatalog.Target fallback = LauncherController.getFallbackTarget(this);

        LinearLayout summary = card();
        addCardHeader(summary, "Launcher", "Destino do HOME");
        LauncherCatalog.Target effective = LauncherController.resolveActiveOrFallback(this);
        addLine(summary, "Destino disponível", effective == null ? "Tela Amazon" : effective.label);
        addLine(summary, "Launcher preferido", active.label + " · " + active.packageName);
        addLine(summary, "Atividade detectada", active.activityClass.isEmpty() ? "Resolução automática" : active.activityClass);
        addLine(summary, "Launcher de recuperação", fallback == null ? "Nenhum (abre Amazon se o alvo falhar)" : fallback.label + " · " + fallback.packageName);
        launcherReleaseStatus = text(
                lastReleaseTag == null
                        ? "Selecione, instale ou atualize um launcher."
                        : "Última consulta: " + lastReleasePkg + " · " + lastReleaseTag,
                12, MUTED, false);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(-1, -2);
        stLp.topMargin = dp(8);
        summary.addView(launcherReleaseStatus, stLp);

        LinearLayout topBtns = new LinearLayout(this);
        topBtns.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(-1, -2);
        tbLp.topMargin = dp(10);

        Button pickApk = actionButton("Instalar APK externo", false);
        pickApk.setTag(Boolean.TRUE);
        styleActionButton(pickApk, false);
        pickApk.setOnClickListener(v -> pickExternalApk());
        LinearLayout.LayoutParams p1 = portrait ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1);
        if (!portrait) p1.rightMargin = dp(6);
        topBtns.addView(pickApk, p1);

        Button addCustom = actionButton("Adicionar launcher", false);
        addCustom.setOnClickListener(v -> showAddCustomLauncherDialog());
        LinearLayout.LayoutParams p2 = portrait ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1);
        if (portrait) p2.topMargin = dp(8);
        else p2.leftMargin = dp(6);
        topBtns.addView(addCustom, p2);
        summary.addView(topBtns, tbLp);

        if (pendingApk != null && pendingApk.file.isFile()) {
            addButton(summary, "Retomar instalação: " + pendingApk.pkg, this::startInstaller, false);
            addButton(summary, "Descartar APK pendente", () -> {
                if (packageBusy() || pendingApk == null) return;
                pendingApk.discard(this);
                pendingApk = null;
                showPage("LAUNCHERS");
            }, false);
        }
        if (fallback != null) {
            addButton(summary, "Remover reserva", () -> {
                LauncherController.setFallbackTarget(this, "", "", "");
                sendHomeControl(Guard.ACTION_TARGET_CHANGED);
                logEvent("Launcher de recuperação removido");
                showPage("LAUNCHERS");
            }, false);
        }

        LinearLayout catalogCard = card();
        addCardHeader(catalogCard, "Catálogo", "Launchers disponíveis");
        List<LauncherController.InstalledInfo> entries = LauncherController.inspectCatalog(this);
        for (LauncherController.InstalledInfo item : entries) {
            addLauncherEntryRow(catalogCard, item, active, fallback, portrait);
        }
    }

    private void addLauncherEntryRow(
            LinearLayout parent,
            final LauncherController.InstalledInfo info,
            LauncherCatalog.Target active,
            LauncherCatalog.Target fallback,
            boolean portrait) {
        final LauncherCatalog.CatalogEntry entry = info.entry;
        boolean isActive = active.packageName.equals(entry.packageName);
        boolean isFallback = fallback != null && fallback.packageName.equals(entry.packageName);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setBackground(panelDrawable(isActive ? 0xFF11263B : PANEL_ALT, isActive ? ACCENT : BORDER, isActive ? 2 : 1, 12));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.topMargin = dp(10);
        parent.addView(row, rowLp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        ImageView icon = new ImageView(this);
        if (info.installed) {
            try { icon.setImageDrawable(getPackageManager().getApplicationIcon(entry.packageName)); }
            catch (Throwable ignored) { icon.setImageDrawable(resolveVectorIcon("ic_fhm_launchers", android.R.drawable.sym_def_app_icon, ACCENT)); }
        } else {
            icon.setImageDrawable(resolveVectorIcon("ic_fhm_launchers", android.R.drawable.sym_def_app_icon, MUTED));
        }
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int dim = dp(portrait ? 34 : 40);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dim, dim);
        iconLp.rightMargin = dp(10);
        head.addView(icon, iconLp);

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        String statusTag = isActive ? " · PREFERIDO" : (isFallback ? " · RECUPERAÇÃO" : "");
        TextView title = text(entry.label + statusTag, portrait ? 14 : 15, isActive ? ACCENT : TEXT, true);
        meta.addView(title);
        String actDisplay = info.resolvedActivity.isEmpty() ? (info.installed ? "indisponível" : "a detectar") : info.resolvedActivity;
        TextView sub = text(
                entry.packageName + " · " + (info.installed ? "Instalado " + info.versionLabel : "Não instalado")
                        + "\nAtividade: " + actDisplay,
                11, MUTED, false);
        meta.addView(sub);
        head.addView(meta, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(head);

        if (!entry.description.isEmpty()) {
            TextView desc = text(entry.description, 11, MUTED, false);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
            dlp.topMargin = dp(6);
            row.addView(desc, dlp);
        }

        List<Button> buttons = new ArrayList<>();

        if (info.installed && !info.resolvedActivity.isEmpty() && !isActive) {
            Button useBtn = actionButton("Usar no HOME", true);
            useBtn.setTag(Boolean.TRUE);
            styleActionButton(useBtn, false);
            useBtn.setOnClickListener(v -> activateLauncher(entry.packageName, info.resolvedActivity, entry.label));
            buttons.add(useBtn);
        }
        if (info.installed && !info.resolvedActivity.isEmpty() && !isActive && !isFallback) {
            Button fbBtn = actionButton("Usar como reserva", true);
            fbBtn.setOnClickListener(v -> {
                if (LauncherController.availableActivity(this, new LauncherCatalog.Target(
                        entry.packageName, info.resolvedActivity, entry.label)).isEmpty()) {
                    showPage("LAUNCHERS");
                    setGlobalNotice("Launcher indisponível para recuperação.");
                    return;
                }
                LauncherController.setFallbackTarget(this, entry.packageName, info.resolvedActivity, entry.label);
                sendHomeControl(Guard.ACTION_TARGET_CHANGED);
                logEvent("Launcher de recuperação definido: " + entry.label);
                showPage("LAUNCHERS");
            });
            buttons.add(fbBtn);
        }
        if (isManuallyRegisteredLauncher(entry.packageName) && !isActive && !isFallback) {
            Button removeRegistrationBtn = actionButton("Remover cadastro", true);
            removeRegistrationBtn.setOnClickListener(v -> confirmRemoveCustomLauncher(entry));
            buttons.add(removeRegistrationBtn);
        }
        if ("me.efesser.flauncher".equals(entry.packageName)) {
            Button store = actionButton("Ver no Google Play", false);
            store.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                            "https://play.google.com/store/apps/details?id=me.efesser.flauncher")));
                } catch (android.content.ActivityNotFoundException unavailable) {
                    setGlobalNotice("Sem navegador ou loja. Importe o APK pelo seletor.");
                }
            });
            buttons.add(store);
        }
        if (entry.hasOfficialUpdateFeed()) {
            boolean supported = Build.VERSION.SDK_INT >= LauncherCatalog.minimumSdk(entry.packageName);
            Button updBtn = actionButton(supported ? (info.installed ? "Atualizar" : "Instalar") : "Requer Android 8+", true);
            updBtn.setEnabled(supported);
            updBtn.setAlpha(supported ? 1f : 0.55f);
            updBtn.setOnClickListener(v -> checkCatalogRelease(entry));
            buttons.add(updBtn);
        }
        if (info.installed && LauncherCatalog.isUninstallAllowed(getPackageName(), entry.packageName, info.systemApp)) {
            Button rmBtn = actionButton("Desinstalar", true);
            rmBtn.setOnClickListener(v -> confirmUninstallLauncher(entry, isActive));
            buttons.add(rmBtn);
        }
        addLauncherActions(row, buttons, portrait);
    }

    private void addLauncherActions(LinearLayout parent, List<Button> buttons, boolean portrait) {
        if (buttons.isEmpty()) return;
        Configuration config = getResources().getConfiguration();
        // Leave space for the screen inset, both cards and the gap between buttons.
        int available = Math.max(0, config.screenWidthDp - 144);
        int minColumn = Math.round(180 * Math.max(1f, config.fontScale));
        int columns = portrait ? 1 : Math.max(1, Math.min(3, available / minColumn));
        for (int start = 0; start < buttons.size(); start += columns) {
            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setBaselineAligned(false);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.topMargin = dp(8);
            parent.addView(bar, rowParams);
            int end = Math.min(start + columns, buttons.size());
            for (int i = start; i < end; i++) {
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
                if (i > start) params.leftMargin = dp(8);
                bar.addView(buttons.get(i), params);
            }
        }
    }

    private boolean isManuallyRegisteredLauncher(String pkg) {
        if (pkg == null) return false;
        for (LauncherCatalog.CatalogEntry item : LauncherController.getCustomEntries(this)) {
            if (pkg.equals(item.packageName)) return true;
        }
        return false;
    }

    private void confirmRemoveCustomLauncher(final LauncherCatalog.CatalogEntry entry) {
        new AlertDialog.Builder(this)
                .setTitle("Remover registro de " + entry.label + "?")
                .setMessage("Remove apenas o cadastro. O app não será desinstalado.")
                .setNegativeButton("CANCELAR", (d, w) -> d.dismiss())
                .setPositiveButton("REMOVER REGISTRO", (d, w) -> {
                    LauncherController.removeCustomLauncher(this, entry.packageName);
                    logEvent("Registro manual removido: " + entry.packageName);
                    showPage("LAUNCHERS");
                })
                .show();
    }

    private void activateLauncher(String pkg, String cls, String label) {
        if (LauncherController.availableActivity(this, new LauncherCatalog.Target(pkg, cls, label)).isEmpty()) {
            showPage("LAUNCHERS");
            setGlobalNotice("O launcher não está disponível para abertura.");
            return;
        }
        LauncherController.setActiveTarget(this, pkg, cls, label);
        sendHomeControl(Guard.ACTION_TARGET_CHANGED);
        logEvent("Launcher HOME alterado para: " + label + " (" + pkg + ")");
        setGlobalNotice("Botão HOME agora abre " + label + " sem reinstalar o aplicativo.");
        showPage("LAUNCHERS");
    }

    private void confirmUninstallLauncher(final LauncherCatalog.CatalogEntry entry, final boolean wasActive) {
        new AlertDialog.Builder(this)
                .setTitle("Desinstalar " + entry.label + "?")
                .setMessage(wasActive
                        ? "Este é o launcher ativo no momento. Se a remoção for confirmada, HOME usará a recuperação disponível ou a tela da Amazon. A preferência será mantida para uma reinstalação."
                        : "O instalador do Android será aberto para remover " + entry.packageName + ".")
                .setNegativeButton("CANCELAR", (d, w) -> d.dismiss())
                .setPositiveButton("DESINSTALAR", (d, w) -> {
                    if (packageBusy()) return;
                    try {
                        PackageInfo info = getPackageManager().getPackageInfo(entry.packageName, 0);
                        if (!LauncherCatalog.isUninstallAllowed(getPackageName(), entry.packageName,
                                LauncherController.isSystemPackage(info))) {
                            setGlobalNotice("Pacote protegido contra remoção.");
                            return;
                        }
                        removingPackage = entry.packageName;
                        Intent remove = LauncherController.buildUninstallIntent(removingPackage);
                        try {
                            startActivityForResult(remove, REQ_REMOVE);
                        } catch (android.content.ActivityNotFoundException unsupported) {
                            startActivityForResult(remove.setAction(Intent.ACTION_DELETE), REQ_REMOVE);
                        }
                        logEvent("Solicitada desinstalação de " + entry.label);
                    } catch (Exception e) {
                        removingPackage = null;
                        setGlobalNotice("Falha ao iniciar desinstalação: " + e.getMessage());
                    }
                })
                .show();
    }

    private boolean packageBusy() {
        if (!downloadInProgress && !latestCheckInProgress && !installerOpen
                && !waitingForInstallPermission && !selfInstallerOpen && !selfPermissionPending
                && removingPackage == null && !SelfUpdateSession.active(this)) return false;
        setGlobalNotice("Aguarde a operação em andamento.");
        return true;
    }

    private void pickExternalApk() {
        if (packageBusy()) return;
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                        "application/vnd.android.package-archive", "application/octet-stream"});
        try {
            try {
                startActivityForResult(pick, REQ_PICK_APK);
            } catch (android.content.ActivityNotFoundException unsupported) {
                pick.removeExtra(Intent.EXTRA_MIME_TYPES);
                startActivityForResult(pick.setAction(Intent.ACTION_GET_CONTENT), REQ_PICK_APK);
            }
        } catch (Exception e) {
            setGlobalNotice("Seletor indisponível. Instale o APK via ADB e volte ao catálogo.");
        }
    }

    private void importExternalApkFromUri(final Uri uri) {
        if (packageBusy()) return;
        if (!"content".equals(uri.getScheme())) {
            setGlobalNotice("Escolha o APK usando um provedor de arquivos do sistema.");
            return;
        }
        downloadInProgress = true;
        setGlobalNotice("Lendo APK externo selecionado…");
        workerExecutor.execute(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                publishPreparedApk(InstallerCache.stage(this, in, -1L, null, null));
            } catch (Exception e) {
                packageError(e);
            }
        });
    }

    private void packageError(Exception failure) {
        main.post(() -> {
            downloadInProgress = false;
            if (!isDestroyed()) {
                logEvent("Falha ao preparar APK: " + failure.getMessage());
                setGlobalNotice("Falha ao preparar APK. Consulte Registros.");
            }
        });
    }

    private void publishPreparedApk(InstallerCache entry) {
        main.post(() -> {
            downloadInProgress = false;
            if (isFinishing() || isDestroyed()) {
                entry.discard(this);
                return;
            }
            InstallerPolicy.Result status = entry.result(this);
            if (status != InstallerPolicy.Result.PENDING) {
                entry.discard(this);
                setGlobalNotice(status == InstallerPolicy.Result.NEWER
                        ? "Uma versão mais recente já está instalada." : "Esta versão já está instalada.");
                return;
            }
            entry.remember(this);
            pendingApk = entry;
            logEvent("APK validado: " + entry.pkg);
            if (resumed && "LAUNCHERS".equals(currentPage)) {
                showPage("LAUNCHERS");
                startInstaller();
            } else setGlobalNotice("APK pronto para retomar na aba Launchers.");
        });
    }

    private void showAddCustomLauncherDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(12), dp(18), dp(4));

        final EditText pkgInput = new EditText(this);
        pkgInput.setHint("Pacote (ex.: com.wolf.firelauncher)");
        pkgInput.setSingleLine(true);
        box.addView(pkgInput);

        final EditText clsInput = new EditText(this);
        clsInput.setHint("Atividade principal (opcional — auto-detectada)");
        clsInput.setSingleLine(true);
        box.addView(clsInput);

        final EditText labelInput = new EditText(this);
        labelInput.setHint("Nome de exibição (opcional)");
        labelInput.setSingleLine(true);
        box.addView(labelInput);

        new AlertDialog.Builder(this)
                .setTitle("Adicionar launcher personalizado")
                .setView(box)
                .setNegativeButton("CANCELAR", (d, w) -> d.dismiss())
                .setPositiveButton("SALVAR", (d, w) -> {
                    String pkg = pkgInput.getText().toString().trim();
                    String cls = clsInput.getText().toString().trim();
                    String lbl = labelInput.getText().toString().trim();
                    if (!LauncherCatalog.isValidLauncherTarget(getPackageName(), pkg)) {
                        setGlobalNotice("Pacote inválido ou reservado pela Amazon ou pelo próprio aplicativo.");
                        return;
                    }
                    LauncherController.registerCustomLauncher(this, pkg, cls, lbl);
                    logEvent("Launcher manual registrado: " + pkg);
                    showPage("LAUNCHERS");
                })
                .show();
    }

    private void checkSelfUpdate() {
        if (!resumed) return;
        if (SelfUpdateSession.active(this)) {
            if (presentSelfConfirmation()) return;
            new AlertDialog.Builder(this).setTitle("Instalação em andamento")
                .setMessage("Se a confirmação não estiver aberta, cancele para tentar de novo.")
                .setNegativeButton("VOLTAR",null)
                .setPositiveButton("CANCELAR INSTALAÇÃO",(d,w) -> {
                    try {
                        SelfUpdateSession.cancel(this);
                        setGlobalNotice("Instalação cancelada. APK preservado.");
                    } catch (Exception failure) { setGlobalNotice(failure.getMessage()); }
                }).show();
            return;
        }
        if (packageBusy()) return;
        SelfUpdate.Pending pending = SelfUpdate.restore(this);
        if (pending != null) {
            new AlertDialog.Builder(this).setTitle("Atualização " + pending.version + " baixada")
                .setMessage("APK verificado. Escolha como instalar.")
                .setNegativeButton("AGORA NÃO", null)
                .setNeutralButton("OPÇÕES", (d,w) -> new AlertDialog.Builder(this)
                    .setTitle("Opções de atualização")
                    .setItems(new String[]{"Instalador alternativo","Descartar APK"},(dialog,which) -> {
                        if (which==0) { alternateSelfInstaller=true; prepareSelfInstall(); }
                        else { SelfUpdate.discard(this); setGlobalNotice("APK descartado."); }
                    }).show())
                .setPositiveButton("RETOMAR", (d,w) -> { alternateSelfInstaller=false; prepareSelfInstall(); })
                .show();
            return;
        }
        SelfUpdatePolicy.Release cached=UpdateNotice.cached(this);
        if (cached != null && !UpdateNotice.due(this,System.currentTimeMillis())) {
            offerSelfUpdate(cached);
            return;
        }
        maybeCheckUpdate(true);
    }

    private void refreshUpdateNotice() {
        SelfUpdatePolicy.Release release = UpdateNotice.cached(this);
        if (headerVersion != null) {
            headerVersion.setText(release == null ? safe(Build.MODEL) + " · v" + APP_VERSION : "Nova versão · " + release.version);
            headerVersion.setTextColor(ACCENT);
        }
        if (selfUpdateButton != null) {
            selfUpdateButton.setText(release == null ? (selfCheckRunning ? "Verificando atualização…" : "Verificar atualização · v" + APP_VERSION)
                    : "Atualizar para " + release.version + (release.preview ? " · prévia" : ""));
            selfUpdateButton.setTag(release != null);
            styleActionButton(selfUpdateButton,selfUpdateButton.hasFocus());
        }
    }

    private void maybeCheckUpdate(boolean manual) {
        if (!resumed || isFinishing() || isDestroyed()) return;
        if (manual) manualUpdateRequested = true;
        if (selfCheckRunning) return;
        if (!manual && (BridgeState.isPaused(this) || !UpdateNotice.due(this,System.currentTimeMillis())
                || downloadInProgress || latestCheckInProgress || selfInstallerOpen || selfPermissionPending
                || SelfUpdateSession.active(this))) return;
        selfCheckRunning = true;
        UpdateNotice.started(this,System.currentTimeMillis());
        refreshUpdateNotice();
        if (manual) setGlobalNotice("Verificando atualização…");
        updateExecutor.execute(() -> {
            SelfUpdatePolicy.Release found=null;
            String error=null;
            try {
                found=SelfUpdate.check();
                UpdateNotice.completed(getApplicationContext(),found);
            } catch (Exception failure) { error=failure.getMessage(); }
            final SelfUpdatePolicy.Release release=found;
            final String problem=error;
            main.post(() -> {
                selfCheckRunning=false;
                boolean requested=manualUpdateRequested;
                manualUpdateRequested=false;
                if(isDestroyed() || isFinishing()) return;
                refreshUpdateNotice();
                if(!requested || !resumed || !"INÍCIO".equals(currentPage)) return;
                if(problem!=null) {
                    setGlobalNotice("Falha na consulta: " + problem);
                    return;
                }
                if(release==null) setGlobalNotice("Você está na versão mais recente.");
                else if(!packageBusy()) offerSelfUpdate(release);
            });
        });
    }

    private void offerSelfUpdate(SelfUpdatePolicy.Release release) {
        new AlertDialog.Builder(this).setTitle("Atualização " + release.version)
                .setMessage((release.preview ? "Prévia" : "Versão publicada") + " · " + formatBytes(release.size)
                    + "\n\nAs configurações serão mantidas. Confirme no instalador.")
                .setNegativeButton("AGORA NÃO",null)
                .setPositiveButton("BAIXAR E INSTALAR",(d,w)->downloadSelfUpdate(release)).show();
    }

    private void downloadSelfUpdate(SelfUpdatePolicy.Release release) {
        if (packageBusy() || !resumed) return;
        alternateSelfInstaller=false;
        downloadInProgress = true;
        setGlobalNotice("Baixando e verificando Fire Home Bridge " + release.version + "…");
        workerExecutor.execute(() -> {
            try {
                SelfUpdate.Pending pending = SelfUpdate.download(getApplicationContext(),release);
                main.post(() -> selfUpdatePrepared(pending));
            } catch (Exception failure) { packageError(failure); }
        });
    }

    private void prepareSelfInstall() {
        if (packageBusy() || !resumed) return;
        downloadInProgress = true;
        setGlobalNotice("Conferindo o APK de atualização…");
        workerExecutor.execute(() -> {
            try {
                SelfUpdate.Pending pending = SelfUpdate.revalidate(getApplicationContext());
                main.post(() -> selfUpdatePrepared(pending));
            } catch (Exception failure) { packageError(failure); }
        });
    }

    private void selfUpdatePrepared(SelfUpdate.Pending pending) {
        downloadInProgress = false;
        if (isFinishing() || isDestroyed()) return;
        if (!resumed || !"INÍCIO".equals(currentPage)) {
            setGlobalNotice("Atualização validada. Retome pelo botão na aba Início.");
            return;
        }
        if (packageBusy()) return;
        logEvent("Atualização oficial validada: " + pending.version);
        if (Build.VERSION.SDK_INT >= 26 && !canInstallUnknownSources()) {
            selfPermissionPending = true;
            setGlobalNotice("Autorize instalar apps desconhecidos para Fire Home Bridge e retorne.");
            try {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.fromParts("package",getPackageName(),null)));
                } catch (android.content.ActivityNotFoundException missing) {
                    startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
                }
            } catch (Exception unavailable) {
                selfPermissionPending = false;
                setGlobalNotice("Autorize a instalação nas configurações do Fire OS e retome.");
            }
            return;
        }
        if (!alternateSelfInstaller) {
            downloadInProgress=true;
            setGlobalNotice("Preparando instalação…");
            updateExecutor.execute(() -> {
                try {
                    SelfUpdateSession.stage(getApplicationContext(),pending);
                    main.post(() -> {
                        downloadInProgress=false;
                        if (!isDestroyed() && !isFinishing()) onSelfUpdateSessionChanged();
                    });
                } catch (Exception failure) {
                    main.post(() -> {
                        downloadInProgress=false;
                        if (!isDestroyed() && !isFinishing()) {
                            logEvent("Sessão de atualização: " + failure.getMessage());
                            setGlobalNotice("Não foi possível preparar a instalação. Use Opções para tentar outro instalador.");
                        }
                    });
                }
            });
            return;
        }
        alternateSelfInstaller=false;
        try {
            Uri uri = Uri.parse("content://" + getPackageName() + ".apkprovider/self-update/" + Uri.encode(pending.file.getName()));
            Intent intent = new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive");
            intent.setClipData(android.content.ClipData.newRawUri("APK",uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.putExtra(Intent.EXTRA_RETURN_RESULT,true);
            selfInstallerOpen = true;
            try { startActivityForResult(intent,REQ_SELF_UPDATE); }
            catch (android.content.ActivityNotFoundException unavailable) {
                intent.setAction(Intent.ACTION_INSTALL_PACKAGE);
                intent.setData(uri);
                startActivityForResult(intent,REQ_SELF_UPDATE);
            }
            setGlobalNotice("Confirme a atualização no instalador do Fire OS.");
        } catch (Exception unavailable) {
            selfInstallerOpen = false;
            setGlobalNotice("Instalador indisponível. Retome a atualização quando quiser.");
        }
    }

    private boolean presentSelfConfirmation() {
        if (!resumed || isFinishing() || isDestroyed() || !"INÍCIO".equals(currentPage)) return false;
        Intent confirmation=SelfUpdateSession.takeConfirmation(this);
        if (confirmation==null) return false;
        try {
            startActivity(confirmation);
            return true;
        } catch (RuntimeException unavailable) {
            logEvent("Confirmação de atualização indisponível.");
            setGlobalNotice("Cancele e tente o instalador alternativo.");
            return true;
        }
    }

    void onSelfUpdateSessionChanged() {
        if (!resumed || isFinishing() || isDestroyed()) return;
        String result=SelfUpdateSession.takeResult(this);
        if (result!=null) {
            logEvent(result);
            setGlobalNotice(result);
        } else if (presentSelfConfirmation()) {
            setGlobalNotice("Confirme a atualização no Fire OS.");
        } else if (SelfUpdateSession.active(this)) {
            setGlobalNotice("Instalação pendente. Confira em Início.");
        }
    }

    private void checkCatalogRelease(final LauncherCatalog.CatalogEntry entry) {
        if (!entry.hasOfficialUpdateFeed() || Build.VERSION.SDK_INT < LauncherCatalog.minimumSdk(entry.packageName)) return;
        if (packageBusy()) return;
        latestCheckInProgress = true;
        final String apiUrl = "https://api.github.com/repos/" + entry.githubRepo + "/releases/latest";
        setGlobalNotice("Consultando release oficial de " + entry.label + "…");
        workerExecutor.execute(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(apiUrl).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(20000);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setRequestProperty("User-Agent", ProductIdentity.USER_AGENT);
                if (c.getResponseCode() != 200) throw new Exception("GitHub HTTP " + c.getResponseCode());
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream in = c.getInputStream()) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) {
                        if (out.size()+count>2*1024*1024) throw new IOException("Resposta excessiva.");
                        out.write(buffer,0,count);
                    }
                }
                JSONObject json = new JSONObject(out.toString("UTF-8"));
                JSONArray assets = json.getJSONArray("assets");
                String foundUrl = null;
                String foundName = null;
                String foundDigest = "";
                long foundSize = -1L;
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.getJSONObject(i);
                    String name = asset.getString("name");
                    if (LauncherCatalog.matchesReleaseAsset(name, entry.assetKeyword)) {
                        foundUrl = asset.getString("browser_download_url");
                        foundName = name;
                        foundDigest = asset.isNull("digest") ? "" : asset.optString("digest", "");
                        foundSize = asset.optLong("size",-1);
                        if (foundSize<=0 || foundSize>256L*1024*1024
                                || (LauncherCatalog.requiresDigest(entry.packageName) && !SelfUpdatePolicy.validDigest(foundDigest))) {
                            foundUrl=null;
                            continue;
                        }
                        break;
                    }
                }
                if (foundUrl == null) throw new Exception("Release sem APK compatível.");
                String expectedPrefix = "https://github.com/" + entry.githubRepo + "/releases/download/";
                if (!foundUrl.startsWith(expectedPrefix)) throw new Exception("URL fora do repositório oficial.");
                final String url = foundUrl;
                final String digest = foundDigest;
                final String name = foundName;
                final long size = foundSize;
                final String tag = json.optString("tag_name", "última versão");
                main.post(() -> {
                    latestCheckInProgress = false;
                    if (!resumed || isFinishing() || isDestroyed() || !"LAUNCHERS".equals(currentPage)) return;
                    lastReleasePkg = entry.packageName;
                    lastReleaseTag = tag;
                    if (launcherReleaseStatus != null) {
                        launcherReleaseStatus.setText("Release oficial de " + entry.label + ": " + tag + " (" + name + ")");
                    }
                    String warning = "tv.dumbtv.home".equals(entry.packageName)
                            ? "Este pacote também foi usado pelo Guard antigo. Se ele estiver instalado, confira a restauração do alarme e a assinatura antes de continuar.\n\n" : "";
                    new AlertDialog.Builder(this)
                            .setTitle(entry.label + " " + tag)
                            .setMessage(warning + name + " · " + formatBytes(size) + "\n\nInstalar pelo Fire OS? Desative o HOME interno do launcher se usar o Bridge.")
                            .setNegativeButton("AGORA NÃO", (d, w) -> d.dismiss())
                            .setPositiveButton("BAIXAR E INSTALAR", (d, w) -> downloadCatalogApk(entry, url, digest, size))
                            .show();
                });
            } catch (Exception e) {
                final String message = e.getMessage();
                main.post(() -> {
                    latestCheckInProgress = false;
                    setGlobalNotice("Não foi possível consultar " + entry.label + ": " + message);
                });
            } finally { if (c != null) c.disconnect(); }
        });
    }

    private void downloadCatalogApk(LauncherCatalog.CatalogEntry entry, String url, String digest, long size) {
        if (packageBusy()) return;
        downloadInProgress = true;
        setGlobalNotice("Baixando " + entry.label + " " + lastReleaseTag + "…");
        workerExecutor.execute(() -> {
            HttpURLConnection c = null;
            try {
                c = SelfUpdate.downloadConnection(url);
                long reported=c.getContentLengthLong();
                if(reported>=0 && reported!=size) throw new IOException("Tamanho do APK divergente.");
                try (InputStream in = c.getInputStream()) {
                    publishPreparedApk(InstallerCache.stage(this, in, size, digest, entry.packageName));
                }
            } catch (Exception e) {
                packageError(e);
            } finally { if (c != null) c.disconnect(); }
        });
    }

    private void showPerformance() {
        if (BridgeState.isPaused(this)) {
            LinearLayout pausedCard = card();
            addCardHeader(pausedCard, "Desempenho", "Bridge pausado");
            pausedCard.addView(text("Monitoramento e limpeza suspensos.", 13, MUTED, false));
            addLine(pausedCard, "Última limpeza", RamGuardian.getLastAutoActionSummary(this));
            addLine(pausedCard, "Apps protegidos", RamGuardian.recentDisplay(this));
            Button resumeButton = addButton(pausedCard, "Retomar Bridge", this::toggleGlobalPause, true);
            resumeButton.setId(3001);
            return;
        }
        LinearLayout live = card();
        addCardHeader(live, "Memória", "Uso de recursos");
        perfRamBar = new RamBarView(this);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, dp(18));
        barLp.topMargin = dp(10);
        barLp.bottomMargin = dp(6);
        live.addView(perfRamBar, barLp);

        perfRamValue = addMetricLine(live, "RAM disponível / total", "Lendo…");
        perfPressureValue = addMetricLine(live, "Pressão de memória", "Lendo…");
        perfPssValue = addMetricLine(live, "PSS do aplicativo", "Lendo…");
        perfHeapValue = addMetricLine(live, "Heap Java do aplicativo", "Lendo…");
        perfCpuValue = addMetricLine(live, "CPU do aplicativo", "Lendo…");
        perfThermalValue = addMetricLine(live, "Estado térmico", "Lendo…");
        perfTrimValue = addMetricLine(live, "Último aviso de memória", lastTrimSummary());

        TextView trendTitle = text("RAM disponível", 12, MUTED, false);
        LinearLayout.LayoutParams trendTitleLp = new LinearLayout.LayoutParams(-1, -2);
        trendTitleLp.topMargin = dp(10);
        live.addView(trendTitle, trendTitleLp);
        memoryTrendView = new MemoryTrendView(this);
        LinearLayout.LayoutParams trendLp = new LinearLayout.LayoutParams(-1, dp(84));
        trendLp.topMargin = dp(5);
        live.addView(memoryTrendView, trendLp);

        addDivider(live);
        boolean autoGuardianOn = RamGuardian.isAutoEnabled(this);
        addLine(live, "Limpeza automática de RAM", autoCleanupStatus(true));
        addLine(live, "Protegidos · mais recente primeiro", RamGuardian.recentDisplay(this));
        perfAutoAction = addLine(live, "Última ação automática", RamGuardian.getLastAutoActionSummary(this));
        if (RamCleanupPolicy.supportsCrossAppBackgroundCleanup(Build.VERSION.SDK_INT)) {
            perfDecisions = addLine(live, "Avaliações automáticas na sessão", RamGuardian.decisionSummary());
            perfRamFollowUp = addLine(live, "Segunda leitura na sessão", RamGuardian.followUpSummary());
        }
        if (RamCleanupPolicy.supportsCrossAppBackgroundCleanup(Build.VERSION.SDK_INT)) {
            addButton(live, autoGuardianOn
                    ? "Desativar limpeza automática"
                    : "Ativar limpeza automática", () -> {
                boolean nextState = !RamGuardian.isAutoConfigured(this);
                RamGuardian.setAutoEnabled(this, nextState);
                logEvent("Limpeza automática de RAM " + (nextState ? "ativada" : "desativada"));
                showPage("DESEMPENHO");
            }, false);
        } else {
            TextView passiveMemory = text("Android 14+: apenas monitoramento de memória.", 12, WARN, false);
            passiveMemory.setPadding(0, dp(6), 0, dp(4));
            live.addView(passiveMemory);
        }

        LinearLayout processes = card();
        addCardHeader(processes, "Processos", "Apps em segundo plano");
        TextView processNote = text(
                Build.VERSION.SDK_INT <= 28
                        ? "Exclui apps recentes, launchers e serviços ativos."
                        : "Android 10+: lista apps ociosos conforme o histórico de uso.",
                12, MUTED, false);
        processNote.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams processNoteLp = new LinearLayout.LayoutParams(-1, -2);
        processNoteLp.topMargin = dp(4);
        processes.addView(processNote, processNoteLp);

        processScanStatus = text("Analisando processos…", 12, TEXT, false);
        processScanStatus.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams processStatusLp = new LinearLayout.LayoutParams(-1, -2);
        processStatusLp.topMargin = dp(8);
        processes.addView(processScanStatus, processStatusLp);

        processCleanupResult = text("", 12, OK, false);
        processCleanupResult.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams cleanupResultLp = new LinearLayout.LayoutParams(-1, -2);
        cleanupResultLp.topMargin = dp(4);
        processes.addView(processCleanupResult, cleanupResultLp);

        boolean portrait = isPortrait();
        LinearLayout cleanupActions = new LinearLayout(this);
        cleanupActions.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-1, -2);
        actionsLp.topMargin = dp(10);

        Button processScan = actionButton("Analisar processos", false);
        processScan.setTag(Boolean.TRUE);
        styleActionButton(processScan, false);
        processScan.setOnClickListener(v -> scanBackgroundProcesses());
        if (!RamCleanupPolicy.supportsCrossAppBackgroundCleanup(Build.VERSION.SDK_INT)) {
            processScan.setEnabled(false);
            processScan.setAlpha(0.5f);
            processScan.setText("Limpeza externa indisponível (API 34+)");
        }
        LinearLayout.LayoutParams scanLp = portrait
                ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(0, -2, 1);
        if (!portrait) scanLp.rightMargin = dp(6);
        cleanupActions.addView(processScan, scanLp);

        batchCleanupButton = actionButton("Liberar RAM", false);
        batchCleanupButton.setEnabled(false);
        batchCleanupButton.setAlpha(0.55f);
        batchCleanupButton.setOnClickListener(v -> confirmBatchCleanup());
        if (!RamCleanupPolicy.supportsCrossAppBackgroundCleanup(Build.VERSION.SDK_INT)) {
            batchCleanupButton.setEnabled(false);
            batchCleanupButton.setAlpha(0.45f);
        }
        LinearLayout.LayoutParams batchLp = portrait
                ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(0, -2, 1);
        if (portrait) batchLp.topMargin = dp(8);
        else batchLp.leftMargin = dp(6);
        cleanupActions.addView(batchCleanupButton, batchLp);
        processes.addView(cleanupActions, actionsLp);

        processResults = new LinearLayout(this);
        processResults.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams processResultsLp = new LinearLayout.LayoutParams(-1, -2);
        processResultsLp.topMargin = dp(10);
        processes.addView(processResults, processResultsLp);

        LinearLayout render = card();
        addCardHeader(render, "Desempenho", "Latência e fluidez");
        perfFrameValue = addMetricLine(render, "Quadros lentos da interface", "Coletando…");
        perfHomeLatencyValue = addLine(render, "Última janela medida após HOME", homeLatencySummary());
        perfHomeAverageValue = addLine(render, "Média HOME → launcher", homeAverageSummary());
        perfHomeChecks = addLine(render, "HOME nesta sessão do Guard", Guard.homeDiagnostics());
        addDivider(render);
        benchmarkValue = text(history.getString("last_benchmark", "Nenhum teste executado nesta instalação."), 12, MUTED, false);
        benchmarkValue.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams resultLp = new LinearLayout.LayoutParams(-1, -2);
        resultLp.bottomMargin = dp(4);
        render.addView(benchmarkValue, resultLp);
        addButton(render, "Iniciar teste de 20s", this::startBenchmark, false);

        startPerformanceMonitor();
        // Passing through this tab with the remote must not queue a full scan
        // for a page that is no longer visible.
        final int initialGeneration = scanGeneration;
        main.postDelayed(() -> {
            if (initialGeneration == scanGeneration && "DESEMPENHO".equals(currentPage)
                    && !uiDetached && !isFinishing() && resumed) scanBackgroundProcesses();
        }, 250L);
    }

    private long frameDeadlineNs(FrameMetrics metrics) {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                long systemDeadline = metrics.getMetric(13);
                if (systemDeadline > 0L) return systemDeadline;
            } catch (Throwable ignored) { }
        }
        float refreshRate = 60.0f;
        try {
            if (getWindowManager() != null && getWindowManager().getDefaultDisplay() != null) {
                float reported = getWindowManager().getDefaultDisplay().getRefreshRate();
                if (reported > 1.0f && reported < 1000.0f) refreshRate = reported;
            }
        } catch (Throwable ignored) { }
        return (long) (1_000_000_000.0 / refreshRate);
    }

    private void startPerformanceMonitor() {
        if (performanceMonitorRunning || !"DESEMPENHO".equals(currentPage) || isFinishing() || BridgeState.isPaused(this)) return;
        performanceMonitorRunning = true;
        nextPssAt = 0L;
        cpuPreviousWallMs = -1L;
        cpuPreviousMs = -1L;
        latestProcessCpuPercent = -1.0;
        frameCount = 0L;
        slowFrameCount = 0L;
        droppedFrameCallbacks = 0L;
        frameDurationTotalNs = 0L;
        maxFrameDurationNs = 0L;
        try {
            if (Build.VERSION.SDK_INT >= 24 && getWindow() != null) {
                getWindow().addOnFrameMetricsAvailableListener(frameMetricsListener, main);
                frameMetricsRegistered = true;
            }
        } catch (Throwable ignored) { frameMetricsRegistered = false; }
        main.removeCallbacks(performanceTicker);
        performanceTicker.run();
    }

    private void stopPerformanceMonitor() {
        if (!performanceMonitorRunning && !frameMetricsRegistered) return;
        performanceMonitorRunning = false;
        monitorGeneration++;
        main.removeCallbacks(performanceTicker);
        if (frameMetricsRegistered) {
            try { if (getWindow() != null) getWindow().removeOnFrameMetricsAvailableListener(frameMetricsListener); }
            catch (Throwable ignored) { }
            frameMetricsRegistered = false;
        }
        if (benchmarkRunning) {
            benchmarkRunning = false;
            if (benchmarkValue != null) benchmarkValue.setText("Teste interrompido porque a tela de desempenho foi fechada.");
        }
    }

    private void updateHomeMemory() {
        if (homeRamValue == null || homeFloorValue == null || homeRamBar == null) return;
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        try {
            if (am != null) am.getMemoryInfo(info);
        } catch (RuntimeException unavailable) { info = null; }
        if (info == null || info.totalMem <= 0) {
            homeRamValue.setText("Indisponível");
            homeFloorValue.setText("Indisponível");
            homeRamBar.setData(0L, 0L, MUTED);
            return;
        }
        long floor = RamCleanupPolicy.computePressureFloorBytes(info.totalMem, info.threshold);
        int color = info.lowMemory || info.availMem <= info.threshold ? CRIT
                : info.availMem <= floor ? WARN : ACCENT;
        homeRamBar.setData(info.availMem, info.totalMem, color);
        homeRamValue.setText(formatBytes(info.availMem) + " disponível / " + formatBytes(info.totalMem));
        homeFloorValue.setText(formatBytes(floor) + " / " + formatBytes(info.threshold));
    }

    private void requestOwnPss() {
        long now = SystemClock.elapsedRealtime();
        if (pssInFlight || now < nextPssAt || perfPssValue == null) return;
        int session = monitorGeneration;
        pssInFlight = true;
        nextPssAt = now + 6000L;
        workerExecutor.execute(() -> {
            String sample = "Indisponível";
            if (session == monitorGeneration) {
                try {
                    Debug.MemoryInfo own = new Debug.MemoryInfo();
                    Debug.getMemoryInfo(own);
                    sample = formatBytes(own.getTotalPss() * 1024L) + " · PSS próprio";
                } catch (RuntimeException unavailable) { /* Keep the explicit unavailable state. */ }
            }
            final String result = sample;
            main.post(() -> {
                pssInFlight = false;
                if (session == monitorGeneration && performanceMonitorRunning && perfPssValue != null) {
                    perfPssValue.setText(result);
                }
            });
        });
    }

    private void samplePerformance() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        if (am != null) {
            try { am.getMemoryInfo(info); }
            catch (Throwable ignored) { info = null; }
        } else info = null;

        if (info != null) {
            long floor = RamCleanupPolicy.computePressureFloorBytes(info.totalMem, info.threshold);
            int barColor = ACCENT;
            String pressure;
            if (info.lowMemory || info.availMem <= info.threshold) {
                pressure = "CRÍTICA · Fire OS abaixo do limite";
                barColor = CRIT;
            } else if (info.availMem <= floor) {
                pressure = "ATIVA · abaixo do piso (" + formatBytes(floor) + ")";
                barColor = WARN;
            } else {
                pressure = "NORMAL · folga acima do piso (" + formatBytes(floor) + ")";
            }
            if (perfRamBar != null) perfRamBar.setData(info.availMem, info.totalMem, barColor);
            if (perfRamValue != null) {
                int availablePercent = info.totalMem > 0L
                        ? (int) Math.round(100.0 * info.availMem / (double) info.totalMem) : -1;
                perfRamValue.setText(formatBytes(info.availMem) + " disponíveis ("
                        + (availablePercent >= 0 ? availablePercent + "%" : "—") + ") / " + formatBytes(info.totalMem));
            }
            if (perfPressureValue != null) {
                perfPressureValue.setTextColor(barColor == ACCENT ? OK : barColor);
                perfPressureValue.setText(pressure + " · threshold " + formatBytes(info.threshold));
            }
            if (memoryTrendView != null) memoryTrendView.addSample(info.availMem);
            if (benchmarkRunning && info.availMem > 0L) {
                benchmarkRamSum += info.availMem;
                benchmarkSamples++;
                if (benchmarkFirstRam < 0L) benchmarkFirstRam = info.availMem;
                benchmarkLastRam = info.availMem;
                benchmarkRamMin = Math.min(benchmarkRamMin, info.availMem);
                benchmarkRamMax = Math.max(benchmarkRamMax, info.availMem);
            }
        } else {
            if (perfRamValue != null) perfRamValue.setText("Indisponível");
            if (perfPressureValue != null) perfPressureValue.setText("Indisponível");
        }

        requestOwnPss();

        Runtime runtime = Runtime.getRuntime();
        long heapUsed = runtime.totalMemory() - runtime.freeMemory();
        if (perfHeapValue != null) perfHeapValue.setText(formatBytes(heapUsed) + " / " + formatBytes(runtime.maxMemory()));

        long wallNow = SystemClock.elapsedRealtime();
        long cpuNow = android.os.Process.getElapsedCpuTime();
        if (cpuPreviousWallMs > 0L && wallNow > cpuPreviousWallMs && cpuNow >= cpuPreviousMs) {
            latestProcessCpuPercent = 100.0 * (cpuNow - cpuPreviousMs) / (double) (wallNow - cpuPreviousWallMs);
            if (latestProcessCpuPercent < 0.0) latestProcessCpuPercent = 0.0;
        }
        cpuPreviousWallMs = wallNow;
        cpuPreviousMs = cpuNow;
        if (perfCpuValue != null) {
            perfCpuValue.setText(latestProcessCpuPercent < 0.0 ? "Calculando…" :
                    String.format(Locale.US, "%.1f%% de um núcleo", latestProcessCpuPercent));
        }
        if (benchmarkRunning && latestProcessCpuPercent >= 0.0) {
            benchmarkCpuPeak = Math.max(benchmarkCpuPeak, latestProcessCpuPercent);
        }

        if (perfThermalValue != null) perfThermalValue.setText(thermalSummary());
        if (perfTrimValue != null) perfTrimValue.setText(lastTrimSummary());
        if (perfHomeLatencyValue != null) perfHomeLatencyValue.setText(homeLatencySummary());
        if (perfHomeAverageValue != null) perfHomeAverageValue.setText(homeAverageSummary());
        if (perfHomeChecks != null) {
            String details = Guard.homeDiagnostics();
            if (!details.contentEquals(perfHomeChecks.getText())) perfHomeChecks.setText(details);
        }
        if (perfRamFollowUp != null && !RamGuardian.followUpSummary().contentEquals(perfRamFollowUp.getText())) {
            perfRamFollowUp.setText(RamGuardian.followUpSummary());
        }
        if (perfDecisions != null) {
            String decisions = RamGuardian.decisionSummary();
            if (!decisions.contentEquals(perfDecisions.getText())) perfDecisions.setText(decisions);
        }
        if (perfAutoAction != null) {
            String action = RamGuardian.getLastAutoActionSummary(this);
            if (!action.contentEquals(perfAutoAction.getText())) perfAutoAction.setText(action);
        }
        if (perfFrameValue != null) {
            if (frameCount == 0L) perfFrameValue.setText("Aguardando quadros…");
            else {
                double percent = 100.0 * slowFrameCount / (double) frameCount;
                double averageMs = frameDurationTotalNs / (double) frameCount / 1000000.0;
                perfFrameValue.setText(String.format(Locale.US, "%.1f%% acima do prazo · média %.1f ms · pico %.1f ms · %d quadro(s)",
                        percent, averageMs, maxFrameDurationNs / 1000000.0, frameCount));
            }
        }

        if (benchmarkRunning) {
            long elapsed = wallNow - benchmarkStartedAt;
            if (elapsed >= 20000L) finishBenchmark();
            else if (benchmarkValue != null) {
                benchmarkValue.setText("Coletando dados: " + Math.max(0L, (20000L - elapsed + 999L) / 1000L) + " s restantes. Mantenha esta tela aberta.");
            }
        }
    }

    private void startBenchmark() {
        if (BridgeState.isPaused(this)) return;
        if (!performanceMonitorRunning) startPerformanceMonitor();
        benchmarkRunning = true;
        benchmarkStartedAt = SystemClock.elapsedRealtime();
        benchmarkRamSum = 0L;
        benchmarkRamMin = Long.MAX_VALUE;
        benchmarkRamMax = 0L;
        benchmarkFirstRam = -1L;
        benchmarkLastRam = -1L;
        benchmarkSamples = 0;
        cpuPreviousWallMs = SystemClock.elapsedRealtime();
        cpuPreviousMs = android.os.Process.getElapsedCpuTime();
        latestProcessCpuPercent = -1.0;
        benchmarkCpuPeak = -1.0;
        benchmarkFramesAtStart = frameCount;
        benchmarkSlowFramesAtStart = slowFrameCount;
        benchmarkDroppedCallbacksAtStart = droppedFrameCallbacks;
        if (benchmarkValue != null) benchmarkValue.setText("Teste em andamento: 20 segundos. Não saia desta tela.");
        main.removeCallbacks(performanceTicker);
        main.postDelayed(performanceTicker, 1000L);
    }

    private void finishBenchmark() {
        benchmarkRunning = false;
        long averageRam = benchmarkSamples > 0 ? benchmarkRamSum / benchmarkSamples : -1L;
        long slow = Math.max(0L, slowFrameCount - benchmarkSlowFramesAtStart);
        long frames = Math.max(0L, frameCount - benchmarkFramesAtStart);
        String jank = frames > 0 ? String.format(Locale.US, "%.1f%%", 100.0 * slow / (double) frames) : "sem amostras";
        String ramDelta = benchmarkFirstRam >= 0L && benchmarkLastRam >= 0L
                ? signedBytes(benchmarkLastRam - benchmarkFirstRam) : "indisponível";
        String cpuPeak = benchmarkCpuPeak >= 0.0
                ? String.format(Locale.US, "%.1f%%", benchmarkCpuPeak) : "indisponível";
        String result = "20 s · RAM média " + (averageRam >= 0 ? formatBytes(averageRam) : "indisponível")
                + " · faixa " + (benchmarkRamMin != Long.MAX_VALUE ? formatBytes(benchmarkRamMin) + "–" + formatBytes(benchmarkRamMax) : "indisponível")
                + " · variação " + ramDelta
                + " · CPU pico do aplicativo " + cpuPeak
                + " · quadros lentos " + jank + " · callbacks perdidos " + Math.max(0L, droppedFrameCallbacks - benchmarkDroppedCallbacksAtStart);
        history.edit().putString("last_benchmark", result).apply();
        logEvent("Teste de desempenho de 20 s concluído: " + result);
        if (benchmarkValue != null) benchmarkValue.setText(result + "\nA medição descreve este período; não é uma nota universal do aparelho.");
    }

    private static final class ProcessCandidate {
        final String packageName;
        final String label;
        final String category;
        final boolean autoRestartRisk;
        final boolean activeWorker;
        long pssKb;
        int processCount;
        long priorKb, priorSeconds;
        int tier = RamCleanupPolicy.TIER_CACHED;

        ProcessCandidate(String packageName, String label, String category, boolean autoRestartRisk, boolean activeWorker, long pssKb) {
            this.packageName = packageName;
            this.label = label;
            this.category = category;
            this.autoRestartRisk = autoRestartRisk;
            this.activeWorker = activeWorker;
            this.pssKb = pssKb;
            this.processCount = 1;
        }
    }

    private boolean isSafeOptionalAmazonPackage(String name) {
        return RamGuardian.isSafeOptionalAmazonPackage(name);
    }

    private boolean isProtectedCriticalPackage(String name, Set<String> activeHelpers) {
        return RamGuardian.isProtectedCriticalPackage(this, name, activeHelpers);
    }

    private Set<String> collectProtectedHelpers() {
        return RamGuardian.collectProtectedHelpers(this);
    }

    private Set<String> collectRecentlyActivePackages(long windowMs) {
        return RamGuardian.collectRecentUsedPackages(this, windowMs);
    }

    private void scanBackgroundProcesses() {
        if (BridgeState.isPaused(this) || processResults == null || processScanStatus == null) return;
        if (!RamCleanupPolicy.supportsCrossAppBackgroundCleanup(Build.VERSION.SDK_INT)) {
            processResults.removeAllViews();
            currentCandidates.clear();
            if (processScanStatus != null) processScanStatus.setText("Diagnóstico passivo: Android 14/API 34+ não permite que aplicativos comuns encerrem processos de outros apps.");
            if (processCleanupResult != null) processCleanupResult.setText("Nenhuma solicitação de encerramento será enviada neste dispositivo.");
            updateBatchButtonState();
            return;
        }
        final int generation = ++scanGeneration;
        processResults.removeAllViews();
        currentCandidates.clear();
        updateBatchButtonState();
        processScanStatus.setText("Analisando processos elegíveis em segundo plano…");

        workerExecutor.execute(() -> {
            if (!RamGuardian.hasUsageAccess(this)) {
                postScanError(generation, "Ative Uso de Apps em Configurações para que a análise preserve os aplicativos usados recentemente.");
                return;
            }
            final ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (am == null) {
                postScanError(generation, "ActivityManager indisponível.");
                return;
            }
            Set<String> protectedHelpers = collectProtectedHelpers();
            ArrayList<ProcessCandidate> found = new ArrayList<>();
            boolean pssExposed = Build.VERSION.SDK_INT <= 28;
            String emptyMessage;

            String lastProtectedApp = RamGuardian.getLastProtectedUserApp(this);
            long keepWarmMs = Math.max(90_000L, RamGuardian.getKeepWarmMinutes(this) * 60_000L);
            if (generation != scanGeneration) return;
            Set<String> protectedRecent = pssExposed ? collectRecentlyActivePackages(keepWarmMs) : null;
            if (pssExposed && protectedRecent == null) {
                postScanError(generation, "Não foi possível ler o histórico de Uso de Apps. Nenhum processo será listado para limpeza até a consulta funcionar.");
                return;
            }
            if (pssExposed) {
                List<ActivityManager.RunningAppProcessInfo> running;
                try { running = am.getRunningAppProcesses(); }
                catch (Throwable t) {
                    postScanError(generation, "O Fire OS bloqueou a listagem de processos.");
                    return;
                }
                if (running == null || running.isEmpty()) {
                    postScanResult(generation, found, "O Fire OS não expôs processos de outros aplicativos nesta leitura.");
                    return;
                }
                Set<String> blockedActivePkgs = new HashSet<>();
                for (ActivityManager.RunningAppProcessInfo proc : running) {
                    if (proc == null || proc.pkgList == null) continue;
                    if (proc.uid == android.os.Process.myUid() || proc.importance < ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE) {
                        Collections.addAll(blockedActivePkgs, proc.pkgList);
                    }
                }
                List<String> scanPkgs = new ArrayList<>();
                List<Integer> scanPids = new ArrayList<>();
                List<Integer> scanImps = new ArrayList<>();
                Map<String, Boolean> activeWorkerMap = new HashMap<>();
                Map<String, PackageInfo> pkgInfoCache = new HashMap<>();
                for (ActivityManager.RunningAppProcessInfo proc : running) {
                    if (generation != scanGeneration) return;
                    if (proc == null || proc.pid <= 0 || proc.uid == android.os.Process.myUid()
                            || proc.importance < ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE
                            || proc.pkgList == null || proc.pkgList.length == 0) {
                        continue;
                    }
                    String chosen = null;
                    boolean ambiguous = false;
                    for (String pkg : proc.pkgList) {
                        if (chosen != null && !chosen.equals(pkg)) { ambiguous = true; break; }
                        chosen = pkg;
                    }
                    if (chosen == null || ambiguous || blockedActivePkgs.contains(chosen)
                            || protectedRecent.contains(chosen)
                            || isProtectedCriticalPackage(chosen, protectedHelpers)) continue;
                    PackageInfo packageInfo = pkgInfoCache.get(chosen);
                    if (packageInfo == null && !pkgInfoCache.containsKey(chosen)) {
                        try { packageInfo = getPackageManager().getPackageInfo(chosen, 0); }
                        catch (Throwable ignored) { packageInfo = null; }
                        pkgInfoCache.put(chosen, packageInfo);
                    }
                    if (packageInfo == null || packageInfo.applicationInfo == null) continue;
                    if (!RamGuardian.isCleanupEligibleApp(getPackageManager(), packageInfo)) continue;
                    if (RamGuardian.isActiveWorkerProcess(proc, chosen)) {
                        activeWorkerMap.put(chosen, Boolean.TRUE);
                    }
                    scanPkgs.add(chosen);
                    scanPids.add(Integer.valueOf(proc.pid));
                    scanImps.add(Integer.valueOf(proc.importance));
                }
                if (generation != scanGeneration) return;
                if (!scanPids.isEmpty()) {
                    int[] pidArray = new int[scanPids.size()];
                    for (int i = 0; i < pidArray.length; i++) pidArray[i] = scanPids.get(i).intValue();
                    Debug.MemoryInfo[] infos = null;
                    try { infos = am.getProcessMemoryInfo(pidArray); }
                    catch (Throwable ignored) { }
                    if (infos != null && infos.length == pidArray.length) {
                        Map<String, Long> pssByPkg = new HashMap<>();
                        Map<String, Integer> procCountByPkg = new HashMap<>();
                        Map<String, Integer> minImpByPkg = new HashMap<>();
                        for (int i = 0; i < pidArray.length; i++) {
                            Debug.MemoryInfo info = infos[i];
                            if (info == null) continue;
                            long pss = info.getTotalPss();
                            if (pss <= 0L) continue;
                            String chosen = scanPkgs.get(i);
                            int imp = scanImps.get(i).intValue();
                            Long prevPss = pssByPkg.get(chosen);
                            pssByPkg.put(chosen, Long.valueOf((prevPss == null ? 0L : prevPss.longValue()) + pss));
                            Integer prevCount = procCountByPkg.get(chosen);
                            procCountByPkg.put(chosen, Integer.valueOf((prevCount == null ? 0 : prevCount.intValue()) + 1));
                            Integer prevImp = minImpByPkg.get(chosen);
                            minImpByPkg.put(chosen, Integer.valueOf(prevImp == null ? imp : Math.min(prevImp.intValue(), imp)));
                        }
                        for (Map.Entry<String, Long> entry : pssByPkg.entrySet()) {
                            String chosen = entry.getKey();
                            long totalPss = entry.getValue().longValue();
                            PackageInfo packageInfo = pkgInfoCache.get(chosen);
                            if (packageInfo == null || packageInfo.applicationInfo == null) continue;
                            int minImp = minImpByPkg.containsKey(chosen) ? minImpByPkg.get(chosen).intValue() : RamCleanupPolicy.IMPORTANCE_SERVICE;
                            boolean isAmazonFamily = RamCleanupPolicy.isAmazonFamily(chosen);
                            boolean isLastApp = chosen.equals(lastProtectedApp);
                            boolean knownRestart = RamGuardian.isAutoRestarted(chosen);
                            boolean workerActive = Boolean.TRUE.equals(activeWorkerMap.get(chosen));
                            boolean restartProne = !RamCleanupPolicy.isBatchSafeCandidate(minImp, isAmazonFamily, isLastApp, knownRestart, workerActive);
                            String label = String.valueOf(getPackageManager().getApplicationLabel(packageInfo.applicationInfo));
                            String category;
                            if (isLastApp) {
                                category = "Último app usado (protegido no lote)";
                            } else if (workerActive) {
                                category = "Sincronização de cards ativa (protegida no lote)";
                            } else if (knownRestart) {
                                category = "Novo PID observado após limpeza";
                            } else if (isAmazonFamily) {
                                category = restartProne ? "Serviço Amazon (pode reiniciar)" : "App Amazon em cache";
                            } else {
                                category = restartProne ? "Serviço em 2º plano (pode reiniciar)" : "App em cache";
                            }
                            ProcessCandidate candidate = new ProcessCandidate(chosen, label, category, restartProne, workerActive, totalPss);
                            candidate.tier = RamCleanupPolicy.classifyTier(minImp);
                            Integer procCount = procCountByPkg.get(chosen);
                            if (procCount != null && procCount.intValue() > 1) candidate.processCount = procCount.intValue();
                            found.add(candidate);
                        }
                    }
                }
                Collections.sort(found, new Comparator<ProcessCandidate>() {
                    @Override public int compare(ProcessCandidate a, ProcessCandidate b) {
                        if (a.autoRestartRisk != b.autoRestartRisk) return a.autoRestartRisk ? 1 : -1;
                        return Long.compare(b.pssKb, a.pssKb);
                    }
                });
                emptyMessage = "Nenhum processo em cache foi encontrado em segundo plano com PSS mensurável.";
            } else {
                List<String> idlePackages = RamGuardian.collectIdleBackgroundPackages(this, keepWarmMs);
                if (idlePackages == null) {
                    postScanError(generation, "Não foi possível consultar a lista de apps recentes. Nenhum processo será disponibilizado para limpeza.");
                    return;
                }
                for (String pkg : idlePackages) {
                    if (generation != scanGeneration) return;
                    if (isProtectedCriticalPackage(pkg, protectedHelpers) || pkg.equals(lastProtectedApp)
                            || RamCleanupPolicy.isChannelSyncPackage(pkg)) continue;
                    if (RamGuardian.isAmazonProtected(pkg)
                            || RamGuardian.isAutoRestarted(pkg)) continue;
                    try {
                        PackageInfo packageInfo = getPackageManager().getPackageInfo(pkg, 0);
                        if (!RamGuardian.isCleanupEligibleApp(getPackageManager(), packageInfo)) continue;
                        String label = String.valueOf(getPackageManager().getApplicationLabel(packageInfo.applicationInfo));
                        found.add(new ProcessCandidate(pkg, label, "App em 2º plano há mais de " + RamGuardian.getKeepWarmMinutes(this) + " min (PSS oculto)", false, false, 0L));
                    } catch (Throwable ignored) { }
                }
                Collections.sort(found, new Comparator<ProcessCandidate>() {
                    @Override public int compare(ProcessCandidate a, ProcessCandidate b) { return a.label.compareToIgnoreCase(b.label); }
                });
                if (found.size() > 15) found.subList(15, found.size()).clear();
                emptyMessage = idlePackages.isEmpty()
                        ? "Nenhum app ocioso em segundo plano foi encontrado no histórico de Uso de Apps."
                        : "Nenhum app ocioso elegível para limpeza.";
            }

            postScanResult(generation, found, emptyMessage);
        });
    }

    private void postScanError(int generation, String message) {
        main.post(() -> {
            if (isFinishing() || generation != scanGeneration || !"DESEMPENHO".equals(currentPage)) return;
            if (processScanStatus != null) processScanStatus.setText(message);
            updateBatchButtonState();
        });
    }

    private void postScanResult(int generation, List<ProcessCandidate> found, String emptyMessage) {
        long measuredAt = SystemClock.elapsedRealtime();
        main.post(() -> {
            if (isFinishing() || generation != scanGeneration || !"DESEMPENHO".equals(currentPage)) return;
            if (processResults == null || processScanStatus == null) return;
            processResults.removeAllViews();
            currentCandidates.clear();
            currentCandidates.addAll(found);
            if (Build.VERSION.SDK_INT <= 28) {
                for (ProcessCandidate c : found) {
                    c.priorKb = ramScanHistory.priorKb(c.packageName, measuredAt);
                    c.priorSeconds = ramScanHistory.elapsedSeconds(measuredAt);
                }
                ramScanHistory.begin(measuredAt);
                for (ProcessCandidate c : found) ramScanHistory.add(c.packageName, c.pssKb);
            }
            updateBatchButtonState();

            if (found.isEmpty()) {
                processScanStatus.setText(emptyMessage);
                logEvent("Análise de processos: nenhum candidato elegível");
                return;
            }
            long batchPssKb = 0L;
            int batchCount = 0;
            for (ProcessCandidate c : found) {
                if (!c.autoRestartRisk) {
                    batchCount++;
                    batchPssKb += c.pssKb;
                }
            }
            if (batchCount > 0 && batchPssKb > 0L) {
                processScanStatus.setText(batchCount + " app(s) em cache elegíveis (" + formatBytes(batchPssKb * 1024L)
                        + " PSS) + " + (found.size() - batchCount) + " protegido(s) ou serviço(s) ativo(s).");
            } else if (batchCount > 0) {
                processScanStatus.setText(batchCount + " app(s) ocioso(s) elegível(is) para limpeza.");
            } else {
                processScanStatus.setText(found.size() + " app(s) encontrados, mas todos são serviços/workers protegidos no lote.");
            }
            for (ProcessCandidate candidate : found) addProcessCandidateRow(candidate);
            logEvent("Análise de processos: " + found.size() + " listado(s), " + batchCount + " seguro(s) para lote");
        });
    }

    private List<ProcessCandidate> safeBatchTargets() {
        List<ProcessCandidate> list = new ArrayList<>();
        for (ProcessCandidate c : currentCandidates) {
            if (!c.autoRestartRisk) list.add(c);
        }
        return list;
    }

    private void updateBatchButtonState() {
        if (batchCleanupButton == null) return;
        List<ProcessCandidate> safeTargets = safeBatchTargets();
        boolean ready = RamCleanupPolicy.supportsCrossAppBackgroundCleanup(Build.VERSION.SDK_INT)
                && !safeTargets.isEmpty();
        batchCleanupButton.setEnabled(ready);
        batchCleanupButton.setAlpha(ready ? 1f : 0.55f);
        if (ready) {
            long totalKb = 0L;
            for (ProcessCandidate c : safeTargets) totalKb += c.pssKb;
            batchCleanupButton.setText(totalKb > 0L
                    ? "Liberar seguros (" + safeTargets.size() + " · " + formatBytes(totalKb * 1024L) + ")"
                    : "Liberar seguros (" + safeTargets.size() + " apps)");
        } else {
            batchCleanupButton.setText("Liberar RAM");
        }
    }

    private void addProcessCandidateRow(final ProcessCandidate candidate) {
        Configuration config = getResources().getConfiguration();
        boolean portrait = isPortrait() || config.screenWidthDp < 144 + 500 * Math.max(1f, config.fontScale);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackground(panelDrawable(PANEL_ALT, BORDER, 0, 16));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.bottomMargin = dp(8);
        processResults.addView(row, rowLp);

        LinearLayout infoWrap = new LinearLayout(this);
        infoWrap.setOrientation(LinearLayout.HORIZONTAL);
        infoWrap.setGravity(Gravity.CENTER_VERTICAL);

        ImageView appIcon = new ImageView(this);
        if (processResults.getChildCount() <= 8) {
            try { appIcon.setImageDrawable(getPackageManager().getApplicationIcon(candidate.packageName)); }
            catch (Throwable ignored) { appIcon.setImageDrawable(resolveVectorIcon("ic_fhm_ram", android.R.drawable.sym_def_app_icon, MUTED)); }
        } else {
            appIcon.setImageDrawable(resolveVectorIcon("ic_fhm_ram", android.R.drawable.sym_def_app_icon, MUTED));
        }
        appIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int iconSize = dp(portrait ? 34 : 38);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.rightMargin = dp(10);
        infoWrap.addView(appIcon, iconLp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(candidate.label, portrait ? 13 : 14, TEXT, true);
        name.setMaxLines(2);
        String detailText = candidate.pssKb > 0L
                ? formatBytes(candidate.pssKb * 1024L) + " PSS · " + candidate.processCount + " proc · " + candidate.category
                : candidate.category;
        if (candidate.priorKb > 0 && candidate.pssKb > 0) {
            detailText += "\nPSS anterior " + formatBytes(candidate.priorKb * 1024L)
                    + " · intervalo " + (candidate.priorSeconds > 0 ? candidate.priorSeconds + " s" : "< 1 s");
        }
        TextView detail = text(detailText, 11, candidate.activeWorker ? WARN : MUTED, false);
        info.addView(name);
        info.addView(detail);
        infoWrap.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

        if (portrait) {
            row.addView(infoWrap, new LinearLayout.LayoutParams(-1, -2));
        } else {
            row.addView(infoWrap, new LinearLayout.LayoutParams(0, -2, 1));
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);

        Button close = actionButton("Encerrar", true);
        boolean cleanupSupported = RamCleanupPolicy.supportsCrossAppBackgroundCleanup(Build.VERSION.SDK_INT);
        close.setEnabled(cleanupSupported && !candidate.activeWorker);
        close.setAlpha(cleanupSupported && !candidate.activeWorker ? 1f : 0.45f);
        close.setOnClickListener(v -> confirmEndBackgroundPackage(candidate));
        LinearLayout.LayoutParams closeLp = portrait
                ? new LinearLayout.LayoutParams(0, -2, 1)
                : new LinearLayout.LayoutParams(-2, -2);
        if (!portrait) closeLp.leftMargin = dp(8);
        actions.addView(close, closeLp);

        Button protect = actionButton("Proteger", true);
        protect.setOnClickListener(v -> {
            RamGuardian.setUserProtected(this, candidate.packageName, true);
            logEvent("App protegido da limpeza: " + candidate.label);
            setGlobalNotice(candidate.label + " protegido. Para remover, abra Configurações.");
            scanBackgroundProcesses();
        });
        LinearLayout.LayoutParams protectLp = portrait
                ? new LinearLayout.LayoutParams(0, -2, 1)
                : new LinearLayout.LayoutParams(-2, -2);
        protectLp.leftMargin = dp(8);
        actions.addView(protect, protectLp);

        LinearLayout.LayoutParams actionsLp = portrait
                ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(-2, -2);
        if (portrait) actionsLp.topMargin = dp(8);
        row.addView(actions, actionsLp);
    }

    private void confirmEndBackgroundPackage(ProcessCandidate candidate) {
        if (!RamCleanupPolicy.supportsCrossAppBackgroundCleanup(Build.VERSION.SDK_INT)) {
            setGlobalNotice("Limpeza de processos de outros apps não é permitida pelo Android 14/API 34 ou superior.");
            return;
        }
        if (candidate.activeWorker) {
            setGlobalNotice("Encerramento bloqueado: " + candidate.label + " está sincronizando cards.");
            return;
        }
        if (isProtectedCriticalPackage(candidate.packageName, collectProtectedHelpers())) return;
        String pssText = candidate.pssKb > 0L
                ? "PSS medido: " + formatBytes(candidate.pssKb * 1024L) + ".\n\n"
                : "PSS oculto pelo Android 10+ (PIDs variam conforme o firmware).\n\n";
        String workerWarning = candidate.activeWorker
                ? "Atenção: este app está sincronizando cards/jobs em segundo plano neste momento.\n\n"
                : "";
        new AlertDialog.Builder(this)
                .setTitle("Encerrar " + candidate.label + "?")
                .setMessage(pssText + workerWarning
                        + "O Fire OS receberá uma solicitação segura para encerrar apenas processos em segundo plano deste app.")
                .setNegativeButton("CANCELAR", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("ENCERRAR", (dialog, which) -> endBackgroundPackage(candidate))
                .show();
    }

    private void confirmBatchCleanup() {
        if (!RamCleanupPolicy.supportsCrossAppBackgroundCleanup(Build.VERSION.SDK_INT)) {
            setGlobalNotice("Limpeza de processos de outros apps não é permitida pelo Android 14/API 34 ou superior.");
            return;
        }
        List<ProcessCandidate> safeTargets = safeBatchTargets();
        if (safeTargets.isEmpty()) return;
        long totalKb = 0L;
        for (ProcessCandidate c : safeTargets) totalKb += c.pssKb;
        String summary = totalKb > 0L
                ? safeTargets.size() + " app(s) em cache somando " + formatBytes(totalKb * 1024L) + " de PSS."
                : safeTargets.size() + " app(s) ociosos elegíveis.";
        new AlertDialog.Builder(this)
                .setTitle("Liberar RAM segura?")
                .setMessage(summary + "\n\nApps com sincronização ativa de cards e serviços Amazon protegidos foram excluídos do lote.")
                .setNegativeButton("CANCELAR", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("LIBERAR AGORA", (dialog, which) -> runBatchCleanup())
                .show();
    }

    private void endBackgroundPackage(ProcessCandidate candidate) {
        List<ProcessCandidate> single = new ArrayList<>();
        single.add(candidate);
        executeSafeCleanup(single, candidate.label);
    }

    private void runBatchCleanup() {
        List<ProcessCandidate> snapshot = safeBatchTargets();
        if (!snapshot.isEmpty()) executeSafeCleanup(snapshot, snapshot.size() + " app(s)");
    }

    private void executeSafeCleanup(final List<ProcessCandidate> targets, final String labelSummary) {
        if (BridgeState.isPaused(this)) { setGlobalNotice("Retome o Bridge para limpar a RAM."); return; }
        if (!RamCleanupPolicy.supportsCrossAppBackgroundCleanup(Build.VERSION.SDK_INT)) {
            setGlobalNotice("Nenhum processo foi encerrado: Android 14/API 34+ bloqueia essa operação para apps comuns.");
            return;
        }
        if (pendingManual == cleanupGeneration) {
            setGlobalNotice("Aguarde o resultado da limpeza atual.");
            return;
        }
        final long snapshot = RamGuardian.navigationSnapshot();
        if (snapshot < 0L) {
            setGlobalNotice("Aguarde a conclusão do HOME antes de iniciar a limpeza.");
            return;
        }
        final int runId = ++cleanupGeneration;
        pendingManual = runId;
        if (processScanStatus != null) processScanStatus.setText("Revalidando e encerrando processos em segundo plano…");
        if (processCleanupResult != null) processCleanupResult.setText("Aguardando estabilização de RAM e verificação de PID (3,5 s)…");

        workerExecutor.execute(() -> {
            if (runId != cleanupGeneration || BridgeState.isPaused(this)) return;
            long navigation = RamGuardian.beginManual(snapshot);
            if (navigation < 0L) {
                manualStatus(runId, "A navegação mudou ou há uma limpeza em andamento. Aguarde antes de tentar novamente.");
                return;
            }
            try {
                cleanSelected(targets, labelSummary, runId, navigation);
            } catch (RuntimeException unavailable) {
                manualStatus(runId, "Limpeza interrompida. Dados do sistema indisponíveis.");
            } finally {
                RamGuardian.endManual(this, navigation);
            }
        });
    }

    private void manualStatus(int runId, String message) {
        main.post(() -> {
            if (isFinishing() || runId != cleanupGeneration) return;
            pendingManual = -1;
            if (processScanStatus != null) processScanStatus.setText(message);
            if (processCleanupResult != null) processCleanupResult.setText("");
        });
    }

    private void cleanSelected(List<ProcessCandidate> targets, String labelSummary, int runId, long navigation) {
        if (!RamGuardian.hasUsageAccess(this)) {
            manualStatus(runId, "Ative Uso de Apps antes de encerrar processos.");
            return;
        }
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (am == null) {
            manualStatus(runId, "ActivityManager indisponível.");
            return;
        }
        Set<String> protectedHelpers = collectProtectedHelpers();
        long keepWarmMs = Math.max(90_000L, RamGuardian.getKeepWarmMinutes(this) * 60_000L);
        boolean visible = Build.VERSION.SDK_INT <= 28;
        Set<String> protectedRecent = visible ? collectRecentlyActivePackages(keepWarmMs) : null;
        List<String> idle = visible ? null : RamGuardian.collectIdleBackgroundPackages(this, keepWarmMs);
        if (visible ? protectedRecent == null : idle == null) {
            manualStatus(runId, "Limpeza cancelada. Histórico de uso indisponível.");
            return;
        }
        String lastProtectedApp = RamGuardian.getLastProtectedUserApp(this);
        ActivityManager.MemoryInfo before = new ActivityManager.MemoryInfo();
        long available = -1L;
        try { am.getMemoryInfo(before); available = before.availMem; }
        catch (RuntimeException ignored) { }
        final long lastRamBeforeCleanup = available;

        final List<String> requestedPkgs = new ArrayList<>();
        final List<String> requestFailedPkgs = new ArrayList<>();
        final List<String> protectedWorkerPkgs = new ArrayList<>();
        final Map<String, Set<Integer>> pidsBefore = new HashMap<>();
        long revalidatedPssKb = 0L;
        for (ProcessCandidate candidate : targets) {
            if (runId != cleanupGeneration || !RamGuardian.canContinue(navigation)) break;
            if ((visible ? protectedRecent.contains(candidate.packageName) : !idle.contains(candidate.packageName))
                    || candidate.packageName.equals(lastProtectedApp)
                    || isProtectedCriticalPackage(candidate.packageName, protectedHelpers)) continue;
            if (candidate.activeWorker || (Build.VERSION.SDK_INT > 28
                    && RamCleanupPolicy.isChannelSyncPackage(candidate.packageName))) {
                protectedWorkerPkgs.add(candidate.packageName);
                continue;
            }
            try {
                PackageInfo packageInfo = getPackageManager().getPackageInfo(candidate.packageName, 0);
                ApplicationInfo appInfo = packageInfo.applicationInfo;
                if (appInfo == null) continue;
                if (!RamGuardian.isCleanupEligibleApp(getPackageManager(), packageInfo)) continue;

                long currentPss = 0L;
                if (Build.VERSION.SDK_INT <= 28) {
                    Set<Integer> beforeSet = RamGuardian.snapshotBackgroundPids(am, candidate.packageName, candidate.tier);
                    currentPss = RamGuardian.measureBackgroundPss(am, beforeSet);
                    if (currentPss <= 0L || beforeSet.isEmpty()) continue;
                    // Re-check worker state, priority and PID identity after measuring PSS.
                    if (!RamVerification.unchanged(beforeSet, RamGuardian.snapshotBackgroundPids(
                            am, candidate.packageName, candidate.tier))) continue;
                    pidsBefore.put(candidate.packageName, beforeSet);
                }
                if (runId != cleanupGeneration || !RamGuardian.canContinue(navigation)) break;
                if (RamGuardian.protectedRecent(this, candidate.packageName)) continue;
                am.killBackgroundProcesses(candidate.packageName);
                RamGuardian.manualSent(navigation, candidate.packageName);
                requestedPkgs.add(candidate.packageName);
                revalidatedPssKb += currentPss;
            } catch (Throwable failure) {
                requestFailedPkgs.add(candidate.packageName);
                Log.w(ProductIdentity.LOG_TAG, "Solicitação manual de encerramento falhou: " + candidate.packageName, failure);
            }
        }

        final int finalRequested = requestedPkgs.size();
        final int finalFailed = requestFailedPkgs.size();
        final int finalProtectedWorkers = protectedWorkerPkgs.size();
        final long finalPssKb = revalidatedPssKb;
        main.post(() -> {
            if (isFinishing() || runId != cleanupGeneration) return;
            if (finalRequested == 0) {
                pendingManual = -1;
                String status = "Nenhum processo elegível permaneceu em segundo plano na revalidação.";
                if (finalProtectedWorkers > 0) status = finalProtectedWorkers + " app(s) protegidos por sincronização ativa; nenhuma solicitação enviada.";
                if (finalFailed > 0) status += " Falha(s) ao enviar: " + finalFailed + ".";
                if (!RamGuardian.canContinue(navigation)) status = "Limpeza interrompida por mudança de navegação ou proteção.";
                if (processCleanupResult != null) processCleanupResult.setText(status);
                scanBackgroundProcesses();
                return;
            }
            logEvent("Limpeza solicitada: " + labelSummary + " (" + finalRequested + " pacote(s)"
                    + (finalPssKb > 0L ? ", PSS " + formatBytes(finalPssKb * 1024L) : "") + ")");
            if (processScanStatus != null) processScanStatus.setText("Solicitação enviada (" + finalRequested + " app(s)). Medindo PID e RAM em 3,5 s…");
            main.postDelayed(() -> {
                if (isFinishing() || runId != cleanupGeneration || !"DESEMPENHO".equals(currentPage)) return;
                workerExecutor.execute(() -> {
                    final String observation = RamGuardian.verifySent(am, requestedPkgs, pidsBefore, navigation);
                    ActivityManager.MemoryInfo after = new ActivityManager.MemoryInfo();
                    long afterAvail = -1L;
                    try { am.getMemoryInfo(after); afterAvail = after.availMem; }
                    catch (Throwable ignored) { }
                    final long lastRamAfterCleanup = afterAvail;
                    main.post(() -> {
                        if (isFinishing() || runId != cleanupGeneration || !"DESEMPENHO".equals(currentPage)) return;
                        pendingManual = -1;
                        if (processCleanupResult != null) {
                            String pidSummary = observation;
                            if (finalFailed > 0) pidSummary += " · " + finalFailed + " falha(s)";
                            if (finalProtectedWorkers > 0) pidSummary += " · " + finalProtectedWorkers + " sync(s) protegida(s)";
                            if (lastRamBeforeCleanup >= 0L && lastRamAfterCleanup >= 0L) {
                                long delta = lastRamAfterCleanup - lastRamBeforeCleanup;
                                processCleanupResult.setTextColor(delta >= 0L ? OK : WARN);
                                processCleanupResult.setText(pidSummary + " · RAM disponível antes "
                                        + formatBytes(lastRamBeforeCleanup) + " · depois " + formatBytes(lastRamAfterCleanup)
                                        + " · variação: " + signedBytes(delta));
                            } else {
                                processCleanupResult.setText(pidSummary);
                            }
                        }
                        scanBackgroundProcesses();
                    });
                });
            }, 3500L);
        });
    }

    private String thermalSummary() {
        if (Build.VERSION.SDK_INT < 29) return "Não exposto nesta API/firmware";
        try {
            PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
            if (power == null) return "Indisponível";
            Method m = PowerManager.class.getMethod("getCurrentThermalStatus");
            int status = ((Number) m.invoke(power)).intValue();
            switch (status) {
                case 0: return "Normal";
                case 1: return "Leve";
                case 2: return "Moderado";
                case 3: return "Severo";
                case 4: return "Crítico";
                case 5: return "Emergência";
                case 6: return "Desligamento térmico";
                default: return "Status " + status;
            }
        } catch (Throwable ignored) { return "Não disponibilizado pelo firmware"; }
    }

    private String lastTrimSummary() {
        int level = lastTrimLevelSeen;
        if (level < 0) return "Nenhum aviso nesta sessão";
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE) return "Memória extremamente baixa";
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE) return "Pressão alta em segundo plano";
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) return "Aplicativo em segundo plano";
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) return "Interface ocultada";
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) return "Pressão crítica do sistema";
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) return "Pressão baixa do sistema";
        return "Nível " + level;
    }

    private final class RamBarView extends View {
        private long availBytes;
        private long totalBytes;
        private int barColor = ACCENT;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        RamBarView(Context context) {
            super(context);
            trackPaint.setColor(PANEL_ALT);
        }

        void setData(long avail, long total, int color) {
            this.availBytes = Math.max(0L, avail);
            this.totalBytes = Math.max(1L, total);
            this.barColor = color;
            postInvalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float r = h / 2f;
            canvas.drawRoundRect(0f, 0f, w, h, r, r, trackPaint);
            float usedRatio = Math.max(0.03f, Math.min(1f, (totalBytes - availBytes) / (float) totalBytes));
            fillPaint.setColor(barColor);
            canvas.drawRoundRect(0f, 0f, w * usedRatio, h, r, r, fillPaint);
        }
    }

    private final class MemoryTrendView extends View {
        private final ArrayDeque<Long> points = new ArrayDeque<>();
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path trendPath = new Path();

        MemoryTrendView(Context context) {
            super(context);
            gridPaint.setColor(BORDER);
            gridPaint.setStrokeWidth(dp(1));
            linePaint.setColor(ACCENT);
            linePaint.setStrokeWidth(dp(2.5f));
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setStrokeJoin(Paint.Join.ROUND);
            labelPaint.setColor(MUTED);
            labelPaint.setTextSize(dp(11));
        }

        void addSample(long value) {
            if (value <= 0L) return;
            if (points.size() >= 30) points.removeFirst();
            points.addLast(value);
            postInvalidate();
        }

        void clearSamples() { points.clear(); postInvalidate(); }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float left = dp(4), right = getWidth() - dp(4);
            float top = dp(10), bottom = getHeight() - dp(10);
            if (right <= left || bottom <= top) return;
            for (int i = 0; i < 3; i++) {
                float y = top + (bottom - top) * i / 2f;
                canvas.drawLine(left, y, right, y, gridPaint);
            }
            if (points.size() < 2) {
                canvas.drawText("Coletando amostras…", left + dp(4), (top + bottom) / 2f, labelPaint);
                return;
            }
            long min = Long.MAX_VALUE, max = 0L;
            for (Long value : points) { min = Math.min(min, value); max = Math.max(max, value); }
            if (max <= min) max = min + 1L;
            trendPath.reset();
            int index = 0;
            float width = right - left;
            float step = points.size() > 1 ? width / (points.size() - 1) : width;
            for (Long value : points) {
                float ratio = (value - min) / (float) (max - min);
                float y = bottom - ratio * (bottom - top);
                float x = left + index * step;
                if (index == 0) trendPath.moveTo(x, y); else trendPath.lineTo(x, y);
                index++;
            }
            canvas.drawPath(trendPath, linePaint);
        }
    }

    private void sendHomeControl(String action) {
        try { sendBroadcast(new Intent(action).setPackage(getPackageName()), HomeLogcatWatcher.INTERNAL_PERMISSION); }
        catch (Throwable t) { logEvent("Falha ao enviar comando ao Guard: " + t.getMessage()); }
    }

    private void showSettings() {
        SharedPreferences homeControls = getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE);
        boolean homeEnabled = homeControls.getBoolean("master_enabled", true);
        boolean watcherEnabled = homeControls.getBoolean(HomeLogcatWatcher.KEY_WATCH_ENABLED, true);
        boolean readLogsGranted = Build.VERSION.SDK_INT < 23 || checkSelfPermission("android.permission.READ_LOGS") == PackageManager.PERMISSION_GRANTED;
        boolean closeDialogs = homeControls.getBoolean("close_dialogs_enabled", true);
        boolean windowsChanged = homeControls.getBoolean(HomeLogcatWatcher.KEY_WINDOWS_CHANGED_ENABLED, false);
        LauncherCatalog.Target active = LauncherController.getActiveTarget(this);

        LinearLayout detectorCard = card();
        addCardHeader(detectorCard, "HOME", "Detecção e aceleração");
        addLine(detectorCard, "Launcher preferido", active.label + " (" + active.packageName + ")");
        addLine(detectorCard, "Mecanismo HOME", homeEngineState());
        addLine(detectorCard, "Detector antecipado (READ_LOGS)", !watcherEnabled ? "Desativado" : (readLogsGranted ? "Permissão concedida" : "Aguardando ADB"));
        readerValue = addLine(detectorCard, "Leitor de eventos do Guard", watcherState(homeControls));
        if (Build.VERSION.SDK_INT >= 28) accessValue = addLine(detectorCard, "Acessos auxiliares", Guard.accessStatus(this));
        addLine(detectorCard, "TYPE_WINDOWS_CHANGED",
                (windowsChanged ? "Teste solicitado" : "Somente diagnóstico")
                + (Guard.observedWindowChange() ? " · observado nesta sessão" : " · sem evento confirmado"));
        alarmStateValue = addLine(detectorCard, "Alarme HOME", alarmState());
        if (revisionChanged) {
            addLine(detectorCard, "Versão do sistema mudou",
                    "Teste HOME, confira o Guard e as permissões antes de dispensar este aviso.");
            addButton(detectorCard, "Dispensar aviso desta versão do sistema", () -> {
                homeControls.edit().putString(SYSTEM_REVISION, systemRevision()).apply();
                revisionChanged = false;
                showPage("CONFIGURAÇÕES");
            }, false);
        }
        settingsOverrideValue = addLine(detectorCard, "Conflito de HOME", overrideContentionSummary());
        addDivider(detectorCard);
        addButton(detectorCard, homeEnabled ? "Desativar HOME" : "Ativar HOME", () -> {
            boolean next = !getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE).getBoolean("master_enabled", true);
            getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE).edit().putBoolean("master_enabled", next).commit();
            Guard.syncMasterState(this);
            logEvent("Mecanismo HOME " + (next ? "ativado" : "pausado"));
            showPage("CONFIGURAÇÕES");
        }, true);
        addButton(detectorCard, watcherEnabled ? "Desativar detector antecipado (READ_LOGS)" : "Ativar detector antecipado (READ_LOGS)", () -> {
            boolean next = !getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE).getBoolean(HomeLogcatWatcher.KEY_WATCH_ENABLED, true);
            getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE).edit().putBoolean(HomeLogcatWatcher.KEY_WATCH_ENABLED, next).apply();
            if (next) {
                boolean masterOn = BridgeState.homeEnabled(this);
                if (masterOn) sendHomeControl(HomeLogcatWatcher.ACTION_START);
            } else {
                HomeLogcatWatcher.stop();
            }
            logEvent("Detector antecipado " + (next ? "ativado" : "desativado"));
            showPage("CONFIGURAÇÕES");
        }, false);
        addButton(detectorCard, "Reiniciar HOME", () -> {
            sendHomeControl("com.firehome.manager.action.RESTART_GUARD");
            logEvent("Mecanismo HOME reiniciado pelo gerenciador");
            showPage("CONFIGURAÇÕES");
        }, false);
        addButton(detectorCard, closeDialogs ? "Desativar sinal homekey do Android" : "Ativar sinal homekey do Android", () -> {
            boolean next = !getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE).getBoolean("close_dialogs_enabled", true);
            getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE).edit().putBoolean("close_dialogs_enabled", next).apply();
            logEvent("Sinal ACTION_CLOSE_SYSTEM_DIALOGS " + (next ? "ativado" : "desativado"));
            showPage("CONFIGURAÇÕES");
        }, false);
        addButton(detectorCard, windowsChanged ? "Desativar sinal TYPE_WINDOWS_CHANGED" : "Testar sinal TYPE_WINDOWS_CHANGED", () -> {
            boolean next = !getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE)
                    .getBoolean(HomeLogcatWatcher.KEY_WINDOWS_CHANGED_ENABLED, false);
            getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE).edit()
                    .putBoolean(HomeLogcatWatcher.KEY_WINDOWS_CHANGED_ENABLED, next).apply();
            logEvent("Sinal TYPE_WINDOWS_CHANGED " + (next ? "ativado para teste" : "retornado a diagnóstico"));
            showPage("CONFIGURAÇÕES");
        }, false);
        if (!readLogsGranted && watcherEnabled) {
            addButton(detectorCard, "Permitir READ_LOGS (ADB)", () -> new AlertDialog.Builder(this)
                    .setTitle("Permissão do detector antecipado")
                    .setMessage("Com o Fire TV conectado por ADB, execute:\n\nadb shell pm grant com.firehome.manager android.permission.READ_LOGS\n\nDepois volte ao aplicativo ou desperte a TV para retomar o leitor. Sem essa permissão, o Guard continua usando a acessibilidade.")
                    .setPositiveButton("OK", null).show(), false);
        }
        if (Build.VERSION.SDK_INT == 28) {
            addButton(detectorCard, "Ajustar alarme (Fire OS 7)", () -> {
                boolean enabled = BridgeState.homeEnabled(this) && Guard.isConnected();
                boolean optimized = enabled && AlarmTuning.engage(this);
                Guard.refreshAlarmTuning();
                String message = AlarmTuning.describe(this);
                if (!enabled) {
                    message += "\n\nO Guard precisa estar conectado e o mecanismo HOME ativo.";
                } else if (!optimized && checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                        != PackageManager.PERMISSION_GRANTED) {
                    message += "\n\nPermissão especial ausente. Confira a configuração pelo ADB.";
                }
                new AlertDialog.Builder(this)
                        .setTitle("Estado do alarme HOME")
                        .setMessage(message)
                        .setPositiveButton("OK", null)
                        .show();
                logEvent("Alarme HOME: " + message);
                showPage("CONFIGURAÇÕES");
            }, false);
        }

        LinearLayout transitionCard = card();
        addCardHeader(transitionCard, "Permissões", "Acessibilidade e Uso de Apps");
        settingsEngineStateValue = addLine(transitionCard, "Estado", homeEngineState());
        settingsUsageStateValue = addLine(transitionCard, "Uso de Apps", usageAccessSummary());
        addLine(transitionCard, "Transição HOME", "Direta, sem sobreposição.");
        addDivider(transitionCard);
        TextView transitionNote = text("A transição depende da versão do Fire OS.", 12, WARN, false);
        transitionNote.setPadding(0, dp(6), 0, dp(4));
        transitionCard.addView(transitionNote);
        if (Build.VERSION.SDK_INT >= 28) {
            addButton(transitionCard, "Abrir Acessibilidade", () -> openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS), true);
        }
        addButton(transitionCard, "Abrir Uso de Apps", () -> openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS), false);

        LinearLayout tuning = card();
        addCardHeader(tuning, "RAM", "Limpeza e proteção");
        settingsAutoCleanupValue = addLine(tuning, "Limpeza automática de RAM", autoCleanupStatus(false));
        addLine(tuning, "Preservar apps usados nos últimos", RamGuardian.getKeepWarmMinutes(this) + " min");
        addDivider(tuning);
        if (RamCleanupPolicy.supportsCrossAppBackgroundCleanup(Build.VERSION.SDK_INT)) {
            addButton(tuning, RamGuardian.isAutoConfigured(this)
                    ? "Desativar limpeza automática"
                    : "Ativar limpeza automática", () -> {
                boolean nextState = !RamGuardian.isAutoConfigured(this);
                RamGuardian.setAutoEnabled(this, nextState);
                logEvent("Limpeza automática de RAM " + (nextState ? "ativada" : "desativada"));
                showPage("CONFIGURAÇÕES");
            }, false);
        } else {
            TextView passiveMemory = text("Limpeza de outros apps indisponível nesta versão do Android.", 12, WARN, false);
            passiveMemory.setPadding(0, dp(6), 0, dp(4));
            tuning.addView(passiveMemory);
        }
        addButton(tuning, "Tempo de proteção", () -> {
            int minutes = RamGuardian.cycleKeepWarmMinutes(this);
            logEvent("Tempo de preservação de apps recentes: " + minutes + " min");
            showPage("CONFIGURAÇÕES");
        }, false);
        addDivider(tuning);
        List<String> protectedList = new ArrayList<>(RamGuardian.getUserProtected(this));
        Collections.sort(protectedList);
        addLine(tuning, "Apps protegidos por você", protectedList.isEmpty() ? "Nenhum" : String.valueOf(protectedList.size()));
        for (final String pkg : protectedList) {
            String shown = pkg;
            try {
                shown = String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)));
            } catch (Throwable ignored) { }
            final String shownName = shown;
            addButton(tuning, "Remover proteção: " + shownName, () -> {
                RamGuardian.setUserProtected(this, pkg, false);
                logEvent("Proteção removida: " + shownName);
                showPage("CONFIGURAÇÕES");
            }, false);
        }
    }

    private void showHistory() {
        LinearLayout logs = card();
        addCardHeader(logs, "Registros", "Histórico");
        addButton(logs, "Exportar TXT", () -> exportDiagnostics(null), true);
        addButton(logs, "Salvar como…", this::chooseDiagnosticDestination, false);
        logs.addView(text("Diagnóstico da sessão e histórico. Exportação local.", 12, MUTED, false));
        addDivider(logs);
        String raw = history.getString("events", "[]");
        try {
            JSONArray events = new JSONArray(raw);
            if (events.length() == 0) {
                TextView empty = text("Nenhum registro disponível.", 13, MUTED, false);
                empty.setPadding(0, dp(8), 0, dp(4));
                logs.addView(empty);
            }
            for (int i = events.length() - 1; i >= 0; i--) {
                JSONObject event = events.getJSONObject(i);
                TextView line = text(event.optString("time") + " · " + event.optString("message"), 12, TEXT, false);
                line.setPadding(0, dp(6), 0, dp(6));
                logs.addView(line);
            }
        } catch (Exception e) { logs.addView(text("Não foi possível ler o histórico local.", 13, WARN, false)); }
        addDivider(logs);
        addButton(logs, "Limpar histórico", () -> new AlertDialog.Builder(this)
                .setTitle("Limpar histórico?")
                .setMessage("Todos os eventos registrados nesta instalação serão removidos.")
                .setNegativeButton("CANCELAR", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("LIMPAR", (dialog, which) -> {
                    history.edit().putString("events", "[]").apply();
                    DiagnosticJournal.clear();
                    logEvent("Histórico reiniciado");
                    showPage("REGISTROS");
                })
                .show(), false);
    }

    private void chooseDiagnosticDestination() {
        if (exportInProgress || exportPickerOpen) return;
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE, DiagnosticExport.FILE_NAME);
        try {
            exportPickerOpen = true;
            startActivityForResult(save, REQ_EXPORT);
        } catch (RuntimeException unavailable) {
            exportPickerOpen = false;
            exportDiagnostics(null); // Fire OS may omit a document picker.
        }
    }

    private void exportDiagnostics(Uri uri) {
        if (exportInProgress) return;
        exportInProgress = true;
        final Context app = getApplicationContext();
        SharedPreferences controls = getSharedPreferences(HomeLogcatWatcher.LEGACY_PREFS, MODE_PRIVATE);
        LauncherCatalog.Target target = LauncherController.getActiveTarget(this);
        StringBuilder report = new StringBuilder();
        report.append(ProductIdentity.NAME).append(" ").append(APP_VERSION)
                .append(" (").append(ProductIdentity.VERSION_CODE).append(")\n")
                .append("export_wall_ms=").append(System.currentTimeMillis()).append('\n')
                .append("model=").append(Build.MODEL).append(" | api=").append(Build.VERSION.SDK_INT)
                .append(" | firmware=").append(Build.DISPLAY).append('\n')
                .append("target=").append(target.packageName).append(" | version=").append(packageVersion(target.packageName)).append('\n')
                .append("global_paused=").append(BridgeState.isPaused(this)).append('\n')
                .append("engine=").append(homeEngineState()).append('\n')
                .append("reader=").append(watcherState(controls)).append('\n')
                .append("access=").append(Build.VERSION.SDK_INT >= 28 ? Guard.accessStatus(this) : usageAccessSummary()).append('\n')
                .append("reader_details=").append(HomeLogcatWatcher.diagnostics()).append('\n')
                .append("usage=").append(usageAccessSummary()).append('\n')
                .append("alarm=").append(alarmState()).append('\n')
                .append("override=").append(overrideContentionSummary()).append('\n')
                .append("last_home=").append(Guard.lastHomeOutcome()).append('\n')
                .append("home_details=").append(Guard.homeDiagnostics()).append('\n')
                .append("latency=").append(homeLatencySummary()).append(" | mean=").append(homeAverageSummary()).append('\n')
                .append("auto_ram=").append(autoCleanupStatus(true)).append('\n')
                .append("recent=").append(RamGuardian.recentDisplay(this)).append('\n')
                .append("last_ram=").append(RamGuardian.getLastAutoActionSummary(this)).append('\n')
                .append("ram_decisions=").append(RamGuardian.decisionSummary()).append('\n')
                .append("ram_follow_up=").append(RamGuardian.followUpSummary()).append('\n')
                .append("benchmark=").append(history.getString("last_benchmark", "Nenhum")).append('\n')
                .append("\n=== HISTÓRICO LOCAL ===\n");
        try {
            JSONArray events = new JSONArray(history.getString("events", "[]"));
            for (int i = 0; i < events.length(); i++) {
                JSONObject item = events.getJSONObject(i);
                report.append(item.optString("time")).append(" | ").append(item.optString("message")).append('\n');
            }
        } catch (Exception unavailable) { report.append("Histórico indisponível.\n"); }
        report.append("\n=== EVENTOS HOME/RAM DA SESSÃO (epoch ms | elapsed ms) ===\n")
                .append(DiagnosticJournal.snapshot());
        final String snapshot = report.toString();
        setGlobalNotice("Exportando registros…");
        Thread writer = new Thread(() -> {
            String result;
            try { result = "Registros exportados: " + DiagnosticExport.write(app, uri, snapshot); }
            catch (Exception unavailable) { result = "Não foi possível exportar. Confira o armazenamento ou use Salvar como."; }
            final String message = result;
            main.post(() -> {
                exportInProgress = false;
                if (!isDestroyed() && !isFinishing()) setGlobalNotice(message);
            });
        }, "fhb-diagnostic-export");
        writer.start();
    }

    private String safe(String value) { return value == null || value.trim().isEmpty() ? "—" : value; }

    private String packageVersion(String pkg) {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(pkg, 0);
            return safe(info.versionName) + " (" + info.versionCode + ")";
        } catch (Exception e) { return "Não instalado"; }
    }

    private String mechanismName() {
        int api = Build.VERSION.SDK_INT;
        if (api >= 25 && api <= 27) return "Fire OS 6 · Keeper (API " + api + ")";
        if (api == 28) return "Fire OS 7 · Guard";
        if (api == 29 || api == 30) return "Fire OS 8 · Guard (API " + api + ")";
        if (api >= 31 && api <= 34) return "Fire OS 14 · Guard (API " + api + ")";
        if (api == 35 || api == 36) return "Fire OS 16 · Guard (API " + api + ")";
        return "Android/Fire OS API " + api + " · Guard";
    }

    private String usageAccessSummary() {
        if (RamGuardian.hasUsageAccess(this)) return "Permitido";
        return Build.VERSION.SDK_INT < 28
                ? "Não permitido"
                : "Não permitido";
    }

    private String autoCleanupStatus(boolean includeDetails) {
        if (BridgeState.isPaused(this)) return "Pausada";
        if (!RamCleanupPolicy.supportsCrossAppBackgroundCleanup(Build.VERSION.SDK_INT)) {
            return "Somente monitoramento (Android 14+)";
        }
        if (!RamGuardian.isAutoEnabled(this)) return "Desativada";
        if (!RamGuardian.hasUsageAccess(this)) return "Aguardando permissão de uso";
        return includeDetails
                ? "Ativa · protege apps recentes e serviços"
                : "Ativa";
    }

    private String alarmState() {
        String detail = AlarmTuning.describe(this);
        if (Build.VERSION.SDK_INT != 28 || !Guard.isConnected()) return detail;
        return detail + (Guard.observesAlarm() ? " · observação ativa" : " · verificação pontual");
    }

    private String watcherState(SharedPreferences controls) {
        if (Guard.controllerActive()) return "HOME via ADB ativo · leitor em espera";
        if (Build.VERSION.SDK_INT < 28) return "Não aplicável";
        if (!BridgeState.homeEnabled(this)) return "Pausado";
        if (!controls.getBoolean(HomeLogcatWatcher.KEY_WATCH_ENABLED, true)) return "Desativado";
        if (!Guard.isConnected()) return "Aguardando conexão do Guard";
        if (checkSelfPermission("android.permission.READ_LOGS") != PackageManager.PERMISSION_GRANTED) {
            return "Sem READ_LOGS · usando acessibilidade";
        }
        if (!Guard.readerAvailable()) return "Receptor interno indisponível";
        return HomeLogcatWatcher.status();
    }

    private boolean isGuardServiceEnabled() {
        if (Build.VERSION.SDK_INT < 28) return false;
        try {
            String enabled = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            int master = Settings.Secure.getInt(getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 0);
            if (master != 1 || enabled == null) return false;
            android.content.ComponentName guard = new android.content.ComponentName(this, Guard.class);
            for (String item : enabled.split(":")) {
                if (guard.equals(android.content.ComponentName.unflattenFromString(item))) return true;
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private String homeEngineState() {
        if (!BridgeState.homeEnabled(this)) return "Pausado";
        if (Build.VERSION.SDK_INT >= 28) {
            if (Guard.isConnected()) return "Guard conectado";
            return isGuardServiceEnabled() ? "Aguardando conexão" : "Acessibilidade desativada";
        }
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED ? "Usage Access permitido" : "Usage Access não permitido";
        } catch (Throwable ignored) { return "Usage Access indisponível"; }
    }

    private static String systemRevision() {
        return Build.VERSION.SDK_INT + "/" + Build.DISPLAY + "/" + Build.VERSION.INCREMENTAL;
    }

    private String overrideContentionSummary() {
        if (Build.VERSION.SDK_INT < 28) return "Não aplicável no Keeper";
        LauncherCatalog.Target active = LauncherController.getActiveTarget(this);
        return Guard.hasCompetingAccessibilityOverride(this)
                ? "Confira a substituição interna no " + active.label
                : "Sem serviço concorrente detectado";
    }

    private String homeLatencySummary() {
        if (Build.VERSION.SDK_INT < 28) return "Não disponível no Keeper (API " + Build.VERSION.SDK_INT + ")";
        SharedPreferences perf = getSharedPreferences("home_performance", MODE_PRIVATE);
        long millis = perf.getLong("last_ms", -1L);
        long wall = perf.getLong("last_wall_ms", 0L);
        if (millis < 0L || wall <= 0L) return "Aguardando primeira medição";
        return String.format(Locale.forLanguageTag("pt-BR"), "%.2f s", millis / 1000.0)
                + " · " + DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(wall));
    }

    private String homeAverageSummary() {
        if (Build.VERSION.SDK_INT < 28) return "Não disponível no Keeper (API " + Build.VERSION.SDK_INT + ")";
        SharedPreferences perf = getSharedPreferences("home_performance", MODE_PRIVATE);
        int samples = perf.getInt("samples", 0);
        long average = perf.getLong("average_ms", -1L);
        if (samples <= 0 || average < 0L) return "Aguardando medições";
        return String.format(Locale.forLanguageTag("pt-BR"), "%.2f s (%d amostra(s))", average / 1000.0, samples);
    }

    private String ownMemorySummary() {
        Runtime r = Runtime.getRuntime();
        long used = r.totalMemory() - r.freeMemory();
        return formatBytes(used) + " / " + formatBytes(r.maxMemory());
    }

    private String signedBytes(long n) {
        return RamGuardian.signedBytes(n);
    }

    private String formatBytes(long n) {
        return RamGuardian.formatBytes(n);
    }

    private void openActiveLauncher() {
        try {
            LauncherCatalog.Target target = LauncherController.resolveActiveOrFallback(this);
            if (target == null) {
                setGlobalNotice("Nenhum launcher disponível. Abra a aba Launchers.");
                return;
            }
            Intent intent = LauncherController.buildLaunchIntent(this, target);
            logEvent("Launcher aberto pelo gerenciador: " + target.label);
            startActivity(intent);
            overridePendingTransition(0, 0);
        } catch (Exception e) {
            setGlobalNotice("Falha ao abrir launcher: " + e.getMessage());
        }
    }

    private void openSettings(String action) {
        try { startActivity(new Intent(action)); }
        catch (Exception e) {
            setGlobalNotice("Configuração indisponível neste Fire OS.");
        }
    }

    private void logEvent(String message) {
        RamGuardian.appendHistory(this, message);
    }

    private boolean canInstallUnknownSources() {
        if (Build.VERSION.SDK_INT < 26) return true;
        try {
            Method method = PackageManager.class.getMethod("canRequestPackageInstalls");
            return Boolean.TRUE.equals(method.invoke(getPackageManager()));
        } catch (Throwable t) { return false; }
    }

    private void startInstaller() {
        if (packageBusy() || !resumed) return;
        pendingApk = InstallerCache.restore(this);
        if (pendingApk == null) {
            setGlobalNotice("APK temporário não encontrado ou inválido.");
            return;
        }
        String notice = reconcilePackages(false);
        if (notice != null) {
            showPage("LAUNCHERS");
            setGlobalNotice(notice);
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !canInstallUnknownSources()) {
            waitingForInstallPermission = true;
            setGlobalNotice("Autorize a instalação de apps desconhecidos para Fire Home Bridge e retorne.");
            try {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.fromParts("package", getPackageName(), null)));
                } catch (android.content.ActivityNotFoundException missing) {
                    startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
                }
            }
            catch (Exception e) {
                waitingForInstallPermission = false;
                setGlobalNotice("Abra as permissões de instalação nas configurações do Fire OS.");
            }
            return;
        }
        try {
            Uri uri = Uri.parse("content://" + getPackageName() + ".apkprovider/" + Uri.encode(pendingApk.file.getName()));
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.setClipData(android.content.ClipData.newRawUri("APK", uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.putExtra(Intent.EXTRA_RETURN_RESULT, true);
            installerOpen = true;
            try {
                startActivityForResult(intent, REQ_INSTALL);
            } catch (android.content.ActivityNotFoundException unavailable) {
                intent.setAction(Intent.ACTION_INSTALL_PACKAGE);
                intent.setData(uri);
                startActivityForResult(intent, REQ_INSTALL);
            }
            logEvent("Instalador do Fire OS aberto para " + pendingApk.pkg);
            setGlobalNotice("Instalador aberto. Confirme a instalação na TV.");
        } catch (Exception e) {
            installerOpen = false;
            setGlobalNotice("Não foi possível abrir o instalador: " + e.getMessage());
        }
    }
}
