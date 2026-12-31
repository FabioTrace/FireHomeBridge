package com.firehome.manager;

import android.app.ActivityManager;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Debug;
import android.os.SystemClock;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** On-demand export. No raw system logs, network data, or automatic upload. */
final class DiagnosticExport {
    static final String FILE_NAME = "FireHomeBridge-registros.txt";
    private DiagnosticExport() { }

    static String write(Context context, Uri uri, String snapshot) throws IOException {
        byte[] bytes = (snapshot + "\n=== RAM NO MOMENTO DA EXPORTAÇÃO ===\n" + memory(context))
                .getBytes(StandardCharsets.UTF_8);
        if (uri != null) {
            try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("Destino indisponível");
                out.write(bytes);
            }
            return "Documento TXT selecionado";
        }
        File dir = context.getExternalFilesDir(null);
        if (dir == null) throw new IOException("Armazenamento indisponível; use Salvar como");
        File target = new File(dir, FILE_NAME);
        AtomicFile atomic = new AtomicFile(target);
        FileOutputStream out = null;
        try {
            out = atomic.startWrite();
            out.write(bytes);
            atomic.finishWrite(out);
        } catch (IOException | RuntimeException error) {
            if (out != null) atomic.failWrite(out);
            throw error;
        }
        return target.getAbsolutePath();
    }

    private static String memory(Context context) {
        StringBuilder result = new StringBuilder();
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return "ActivityManager indisponível\n";
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(info);
            result.append("elapsed_ms=").append(SystemClock.elapsedRealtime()).append('\n')
                    .append("total_bytes=").append(info.totalMem).append('\n')
                    .append("available_bytes=").append(info.availMem).append('\n')
                    .append("threshold_bytes=").append(info.threshold).append('\n')
                    .append("low_memory=").append(info.lowMemory).append('\n')
                    .append("pressure_floor_bytes=").append(RamCleanupPolicy.computePressureFloorBytes(info.totalMem, info.threshold)).append('\n');
            Debug.MemoryInfo own = new Debug.MemoryInfo();
            Debug.getMemoryInfo(own);
            result.append("bridge_pss_kib=").append(own.getTotalPss()).append('\n');
            if (Build.VERSION.SDK_INT > 28) return result.append("PSS de outros apps não confiável nesta API.\n").toString();
            List<ActivityManager.RunningAppProcessInfo> running = am.getRunningAppProcesses();
            if (running == null) return result.append("Processos indisponíveis.\n").toString();
            // Bound the single on-demand measurement and omit ambiguous shared processes.
            List<ActivityManager.RunningAppProcessInfo> sample = new ArrayList<>();
            for (ActivityManager.RunningAppProcessInfo proc : running) {
                if (proc == null || proc.pid <= 0 || proc.pkgList == null || proc.pkgList.length != 1) continue;
                sample.add(proc);
                if (sample.size() == 96) break;
            }
            int[] pids = new int[sample.size()];
            for (int i = 0; i < pids.length; i++) pids[i] = sample.get(i).pid;
            if (pids.length == 0) return result.append("Nenhum processo mensurável.\n").toString();
            Debug.MemoryInfo[] measured = am.getProcessMemoryInfo(pids);
            if (measured == null || measured.length != pids.length) return result.append("PSS indisponível.\n").toString();
            Map<String, Long> total = new HashMap<>();
            for (int i = 0; i < pids.length; i++) {
                if (measured[i] == null || measured[i].getTotalPss() <= 0) continue;
                String pkg = sample.get(i).pkgList[0];
                total.put(pkg, total.getOrDefault(pkg, 0L) + measured[i].getTotalPss());
            }
            List<Map.Entry<String, Long>> sorted = new ArrayList<>(total.entrySet());
            sorted.sort((a,b) -> Long.compare(b.getValue(), a.getValue()));
            result.append("PSS por pacote (KiB; amostra limitada, não representa toda a RAM):\n");
            for (int i = 0; i < Math.min(20, sorted.size()); i++) {
                Map.Entry<String, Long> entry = sorted.get(i);
                result.append(entry.getKey()).append(" | ").append(entry.getValue()).append('\n');
            }
        } catch (RuntimeException unavailable) {
            result.append("Amostra parcial: dados do sistema indisponíveis.\n");
        }
        return result.toString();
    }
}
