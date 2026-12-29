package com.firehome.manager;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** A single validated, explicitly selected APK. Never infer consent from a directory scan. */
final class InstallerCache {
    final File file;
    final String pkg;
    final long version;
    final boolean external;

    private InstallerCache(File file, String pkg, long version, boolean external) {
        this.file = file;
        this.pkg = pkg;
        this.version = version;
        this.external = external;
    }

    static File directory(Context c) { return new File(c.getCacheDir(), "launcher-install"); }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("launcher_install", Context.MODE_PRIVATE);
    }

    static String currentFile(Context c) { return prefs(c).getString("file", null); }

    static long versionOf(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    static InstallerCache restore(Context c) {
        SharedPreferences p = prefs(c);
        String name = currentFile(c);
        if (!LauncherCatalog.isSafeApkFilename(name)) return null;
        File file = new File(directory(c), name);
        String pkg = p.getString("package", null);
        long version = p.getLong("version", -1);
        if (!file.isFile() || file.length() != p.getLong("size", -1) || version < 0
                || !LauncherCatalog.isValidLauncherTarget(c.getPackageName(), pkg)) {
            p.edit().clear().apply();
            file.delete();
            return null;
        }
        return new InstallerCache(file, pkg, version, p.getBoolean("external", false));
    }

    void remember(Context c) {
        String previous = currentFile(c);
        prefs(c).edit().putString("file", file.getName()).putString("package", pkg)
                .putLong("version", version).putLong("size", file.length())
                .putBoolean("external", external).apply();
        if (LauncherCatalog.isSafeApkFilename(previous) && !previous.equals(file.getName())) {
            new File(directory(c), previous).delete();
        }
    }

    void discard(Context c) {
        if (file.getName().equals(currentFile(c))) prefs(c).edit().clear().apply();
        file.delete();
    }

    InstallerPolicy.Result result(Context c) {
        try {
            PackageInfo info = c.getPackageManager().getPackageInfo(pkg, 0);
            return InstallerPolicy.result(version, versionOf(info));
        } catch (PackageManager.NameNotFoundException missing) {
            return InstallerPolicy.Result.PENDING;
        }
    }

    // Caller owns the input stream. Only a validated cache entry becomes accessible by URI.
    static InstallerCache stage(Context c, InputStream in, long length, String digest, String expected)
            throws Exception {
        File dir = directory(c);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cache indisponível.");
        File file = File.createTempFile("launcher-", ".apk", dir);
        boolean ready = false;
        try {
            try (FileOutputStream out = new FileOutputStream(file)) {
                InstallerPolicy.copy(in, out, length, digest);
            }
            PackageInfo archive = c.getPackageManager().getPackageArchiveInfo(file.getAbsolutePath(), 0);
            if (archive == null || archive.applicationInfo == null) throw new IOException("APK inválido ou corrompido.");
            InstallerPolicy.validate(c.getPackageName(), expected, archive.packageName,
                    archive.applicationInfo.minSdkVersion, Build.VERSION.SDK_INT);
            if (archive.splitNames != null && archive.splitNames.length > 0) {
                throw new IOException("Selecione um APK universal completo.");
            }
            InstallerCache entry = new InstallerCache(file, archive.packageName, versionOf(archive), expected == null);
            ready = true;
            return entry;
        } finally {
            if (!ready) file.delete();
        }
    }
}
