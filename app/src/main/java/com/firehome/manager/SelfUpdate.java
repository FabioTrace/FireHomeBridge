package com.firehome.manager;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Manual HTTPS update, separate private cache, and original signer validation. */
final class SelfUpdate {
    private static final String PREFS = "self_update";
    private static final int METADATA_LIMIT = 2 * 1024 * 1024;
    private SelfUpdate() { }

    static final class Pending {
        final File file;
        final String version, digest;
        final long size, code;
        Pending(File file, String version, long code, long size, String digest) {
            this.file=file; this.version=version; this.code=code; this.size=size; this.digest=digest;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
    private static File dir(Context context) { return new File(context.getCacheDir(), "self-update"); }
    private static boolean safeName(String name) {
        return LauncherCatalog.isSafeApkFilename(name) && name.startsWith("self-");
    }

    static synchronized Pending restore(Context context) {
        SharedPreferences p=prefs(context);
        String name=p.getString("file", "");
        if (!safeName(name)) return null;
        File file=new File(dir(context), name);
        long code=p.getLong("code", -1), size=p.getLong("size", -1);
        String version=p.getString("version", ""), digest=p.getString("digest", "");
        boolean valid;
        try {
            valid=code>ProductIdentity.VERSION_CODE && size>0 && size<=SelfUpdatePolicy.MAX_BYTES
                && file.isFile() && file.length()==size && SelfUpdatePolicy.validDigest(digest)
                && SelfUpdatePolicy.compareVersions(version,ProductIdentity.VERSION)>0
                && file.getCanonicalFile().getParentFile().equals(dir(context).getCanonicalFile());
        } catch (Exception bad) { valid=false; }
        if (!valid) { discard(context); return null; }
        return new Pending(file, version, code, size, digest);
    }

    static synchronized void discard(Context context) {
        String name=prefs(context).getString("file", "");
        prefs(context).edit().clear().commit();
        if (safeName(name)) new File(dir(context),name).delete();
    }

    static synchronized File servedFile(Context context, String name) {
        Pending p=restore(context);
        if (p==null || !p.file.getName().equals(name)) throw new IllegalArgumentException("Atualização desconhecida");
        return p.file;
    }

    static SelfUpdatePolicy.Release check() throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(SelfUpdatePolicy.API).openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000); c.setReadTimeout(20000);
            c.setRequestProperty("Accept","application/vnd.github+json");
            c.setRequestProperty("User-Agent",ProductIdentity.USER_AGENT);
            int status=c.getResponseCode();
            if (status!=200) throw new IOException("Consulta GitHub HTTP "+status);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()) {
                byte[] buf=new byte[8192]; int n;
                while ((n=in.read(buf))!=-1) {
                    if (Thread.currentThread().isInterrupted() || out.size()+n>METADATA_LIMIT)
                        throw new IOException("Consulta interrompida ou excessiva.");
                    out.write(buf,0,n);
                }
            }
            JSONArray releases=new JSONArray(new String(out.toByteArray(),StandardCharsets.UTF_8));
            SelfUpdatePolicy.Release best=null;
            String newest=null;
            for (int i=0;i<releases.length();i++) {
                JSONObject release=releases.getJSONObject(i);
                if (release.optBoolean("draft",true)) continue;
                String tag=release.optString("tag_name","");
                String version=SelfUpdatePolicy.versionOfTag(tag);
                if (version==null || SelfUpdatePolicy.compareVersions(version,ProductIdentity.VERSION)<=0) continue;
                if (newest==null || SelfUpdatePolicy.compareVersions(version,newest)>0) newest=version;
                JSONArray assets=release.optJSONArray("assets");
                if (assets==null) continue;
                for (int j=0;j<assets.length();j++) {
                    JSONObject asset=assets.getJSONObject(j);
                    SelfUpdatePolicy.Release candidate=SelfUpdatePolicy.candidate(tag,
                        release.optBoolean("prerelease",false),false,asset.optString("name",""),
                        asset.optString("browser_download_url",""),asset.optString("digest",""),asset.optLong("size",-1));
                    best=SelfUpdatePolicy.newer(best,candidate);
                }
            }
            if (newest!=null && (best==null || SelfUpdatePolicy.compareVersions(newest,best.version)>0))
                throw new IOException("A versão mais recente ainda não tem APK oficial com SHA-256.");
            return best;
        } finally { c.disconnect(); }
    }

    static HttpURLConnection downloadConnection(String address) throws Exception {
        URL url=new URL(address);
        for (int redirect=0;redirect<=5;redirect++) {
            if (!SelfUpdatePolicy.allowedDownload(url)) throw new IOException("Destino de download não autorizado.");
            HttpURLConnection c=(HttpURLConnection)url.openConnection();
            c.setConnectTimeout(20000); c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent",ProductIdentity.USER_AGENT);
            c.setRequestProperty("Accept-Encoding","identity");
            boolean keep=false;
            try {
                int status=c.getResponseCode();
                if (status==200) { keep=true; return c; }
                if (status==301 || status==302 || status==303 || status==307 || status==308) {
                    String location=c.getHeaderField("Location");
                    if (location==null || location.length()>16384) throw new IOException("Redirecionamento inválido.");
                    url=new URL(url,location);
                } else throw new IOException("Download HTTP "+status);
            } finally { if(!keep) c.disconnect(); }
        }
        throw new IOException("Muitos redirecionamentos.");
    }

    static Pending download(Context context, SelfUpdatePolicy.Release release) throws Exception {
        File root=dir(context);
        if(!root.isDirectory() && !root.mkdirs()) throw new IOException("Cache indisponível.");
        File file=File.createTempFile("self-", ".apk",root);
        boolean saved=false;
        try {
            HttpURLConnection c=downloadConnection(release.url);
            try {
                long reported=c.getContentLengthLong();
                if(reported>=0 && reported!=release.size) throw new IOException("Tamanho publicado divergente.");
                try(InputStream in=c.getInputStream(); FileOutputStream out=new FileOutputStream(file)) {
                    SelfUpdatePolicy.copyVerified(in,out,release.size,release.digest);
                    out.getFD().sync();
                }
            } finally { c.disconnect(); }
            long code=validate(context,file,release.version);
            Pending p=new Pending(file,release.version,code,release.size,release.digest);
            synchronized(SelfUpdate.class) {
                String previous=prefs(context).getString("file","");
                if(!prefs(context).edit().putString("file",file.getName()).putString("version",p.version)
                    .putLong("code",p.code).putLong("size",p.size).putString("digest",p.digest).commit())
                    throw new IOException("Não foi possível guardar a atualização.");
                saved=true;
                if(safeName(previous) && !previous.equals(file.getName())) new File(root,previous).delete();
            }
            return p;
        } finally { if(!saved) file.delete(); }
    }

    static Pending revalidate(Context context) throws Exception {
        Pending p=restore(context);
        if(p==null) throw new IOException("Atualização não disponível.");
        try {
            try(InputStream in=new FileInputStream(p.file)) {
                SelfUpdatePolicy.copyVerified(in,null,p.size,p.digest);
            }
            if(validate(context,p.file,p.version)!=p.code) throw new IOException("Código de versão divergente.");
            return p;
        } catch(Exception invalid) { discard(context); throw invalid; }
    }

    @SuppressWarnings("deprecation")
    private static long validate(Context context, File file, String version) throws Exception {
        PackageManager pm=context.getPackageManager();
        PackageInfo apk=pm.getPackageArchiveInfo(file.getAbsolutePath(),0);
        PackageInfo installed=pm.getPackageInfo(context.getPackageName(),0);
        if(apk==null || apk.applicationInfo==null || installed.applicationInfo==null
                || (apk.splitNames!=null && apk.splitNames.length!=0))
            throw new IOException("APK universal inválido.");
        long code=InstallerCache.versionOf(apk);
        // Some API 28 implementations omit SigningInfo for a local archive.
        // Read metadata separately, then fall back only when evidence is absent.
        String[] installedSigners = readSigners(pm, context.getPackageName(),
                new File(installed.applicationInfo.sourceDir), false);
        String[] archiveSigners = readSigners(pm, context.getPackageName(), file, true);
        if (!SelfUpdatePolicy.originalSigner(installedSigners))
            throw new IOException("O Bridge instalado tem certificado diferente do oficial.");
        if (!SelfUpdatePolicy.originalSigner(archiveSigners))
            throw new IOException("O APK baixado tem certificado diferente do oficial.");
        SelfUpdatePolicy.validateArchive(apk.packageName,apk.versionName,code,version,
            InstallerCache.versionOf(installed),apk.applicationInfo.minSdkVersion,Build.VERSION.SDK_INT,
            installedSigners,archiveSigners);
        return code;
    }

    @SuppressWarnings("deprecation")
    private static String[] readSigners(PackageManager pm, String pkg, File file, boolean archive) throws Exception {
        String[] modern = null, legacy = null;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                PackageInfo info = archive
                        ? pm.getPackageArchiveInfo(file.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES)
                        : pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
                if (info != null && info.signingInfo != null)
                    modern = fingerprints(info.signingInfo.getApkContentsSigners());
            } catch (RuntimeException unavailable) { /* OEM missing metadata */ }
        }
        if (Build.VERSION.SDK_INT <= 28 || modern == null) {
            try {
                PackageInfo info = archive
                        ? pm.getPackageArchiveInfo(file.getAbsolutePath(), PackageManager.GET_SIGNATURES)
                        : pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
                if (info != null) legacy = fingerprints(info.signatures);
            } catch (RuntimeException unavailable) { /* verify original v1 signature below */ }
        }
        String[] selected = SelfUpdatePolicy.platformSigners(modern, legacy);
        String method = modern != null ? "SigningInfo" : legacy != null ? "GET_SIGNATURES" : "APK v1 verificado";
        if (selected == null) {
            try { selected = VerifiedApkSigner.read(file); }
            catch (Exception unavailable) {
                throw new IOException("Não foi possível verificar o certificado " + (archive ? "do APK" : "instalado") + ": " + unavailable.getMessage(), unavailable);
            }
        }
        DiagnosticJournal.record(System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime(),
                "UPDATE", (archive ? "APK: " : "Instalado: ") + method
                    + " | certificado original=" + SelfUpdatePolicy.originalSigner(selected));
        return selected;
    }

    private static String[] fingerprints(Signature[] signatures) throws Exception {
        if (signatures == null || signatures.length == 0) return null;
        String[] result = new String[signatures.length];
        for (int i=0;i<signatures.length;i++)
            result[i] = SelfUpdatePolicy.hex(MessageDigest.getInstance("SHA-256").digest(signatures[i].toByteArray()));
        return result;
    }
}
