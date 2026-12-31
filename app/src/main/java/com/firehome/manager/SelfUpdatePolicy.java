package com.firehome.manager;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Selection and validation rules independent of Android and the launcher catalog. */
final class SelfUpdatePolicy {
    static final String REPO = "FabioTrace/FireHomeBridge";
    static final String API = "https://api.github.com/repos/" + REPO + "/releases?per_page=30";
    static final String CERT = "ff38e3f36cffa3498d47a8b881cb0b6cd725ac832cbcaa5f55dfb6b022d34d68";
    static final long MAX_BYTES = 16L * 1024 * 1024;
    static final long SUCCESS_INTERVAL = 6L * 60 * 60 * 1000;
    static final long FAILURE_INTERVAL = 15L * 60 * 1000;
    static boolean checkDue(long now, long last, boolean success) {
        return last <= 0 || now < last || now - last >= (success ? SUCCESS_INTERVAL : FAILURE_INTERVAL);
    }
    private static final Pattern TAG = Pattern.compile("v(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})(?:-build\\.([1-9][0-9]{0,8}))?");
    private static final Pattern VERSION = Pattern.compile("(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})");
    private static final Pattern DIGEST = Pattern.compile("sha256:[0-9a-f]{64}");
    private SelfUpdatePolicy() { }

    static final class Release {
        final String version, tag, digest, url;
        final long size;
        final int build;
        final boolean preview;
        Release(String version, String tag, int build, boolean preview, String url, String digest, long size) {
            this.version = version; this.tag = tag; this.build = build; this.preview = preview;
            this.url = url; this.digest = digest; this.size = size;
        }
    }

    static String versionOfTag(String tag) {
        if (tag == null) return null;
        Matcher m = TAG.matcher(tag);
        return m.matches() ? m.group(1) + "." + m.group(2) + "." + m.group(3) : null;
    }

    static int compareVersions(String left, String right) {
        if (left == null || right == null || !VERSION.matcher(left).matches() || !VERSION.matcher(right).matches())
            throw new IllegalArgumentException("Versão inválida");
        String[] a = left.split("\\."), b = right.split("\\.");
        for (int i = 0; i < 3; i++) {
            int cmp = Integer.compare(Integer.parseInt(a[i]), Integer.parseInt(b[i]));
            if (cmp != 0) return cmp;
        }
        return 0;
    }

    static Release candidate(String tag, boolean preview, boolean draft, String asset, String url,
                             String digest, long size) {
        String version = versionOfTag(tag);
        if (draft || version == null || !("FireHomeBridge-" + version + ".apk").equals(asset)
                || !("https://github.com/" + REPO + "/releases/download/" + tag + "/" + asset).equals(url)
                || !validDigest(digest) || size <= 0 || size > MAX_BYTES) return null;
        Matcher m = TAG.matcher(tag);
        if (!m.matches()) return null;
        int build = m.group(4) == null ? 0 : Integer.parseInt(m.group(4));
        return new Release(version, tag, build, preview, url, digest, size);
    }

    static boolean validDigest(String digest) {
        return digest != null && DIGEST.matcher(digest).matches();
    }

    static Release newer(Release a, Release b) {
        if (a == null) return b;
        if (b == null) return a;
        int cmp = compareVersions(a.version, b.version);
        if (cmp != 0) return cmp > 0 ? a : b;
        if (a.preview != b.preview) return a.preview ? b : a;
        return a.build >= b.build ? a : b;
    }

    static boolean allowedDownload(URL url) {
        if (url == null || !"https".equals(url.getProtocol()) || url.getUserInfo() != null
                || (url.getPort() != -1 && url.getPort() != 443)) return false;
        String host = url.getHost().toLowerCase(Locale.US);
        return "github.com".equals(host) || "release-assets.githubusercontent.com".equals(host)
                || "objects.githubusercontent.com".equals(host) || "github-releases.githubusercontent.com".equals(host);
    }

    static void validateArchive(String pkg, String actualVersion, long code, String expectedVersion,
                                long installedCode, int minSdk, int sdk, String[] installedSigners,
                                String[] apkSigners) throws IOException {
        if (!ProductIdentity.ANDROID_APPLICATION_ID.equals(pkg) || !expectedVersion.equals(actualVersion)
                || code <= installedCode || minSdk > sdk) throw new IOException("APK incompatível ou versão não superior.");
        if (!originalSigner(installedSigners) || !originalSigner(apkSigners))
            throw new IOException("Certificado de assinatura diferente do original.");
    }

    // Missing platform metadata is not a mismatch. Contradictory evidence is.
    static String[] platformSigners(String[] modern, String[] legacy) throws IOException {
        boolean hasModern = modern != null && modern.length > 0;
        boolean hasLegacy = legacy != null && legacy.length > 0;
        if (hasModern && hasLegacy && (!originalSigner(modern) || !originalSigner(legacy)))
            throw new IOException("Certificados divergentes na leitura do Android.");
        return hasModern ? modern : hasLegacy ? legacy : null;
    }

    static boolean originalSigner(String[] digests) {
        return digests != null && digests.length == 1 && CERT.equals(digests[0]);
    }

    static String hex(byte[] bytes) {
        char[] chars = new char[bytes.length * 2];
        String digits = "0123456789abcdef";
        for (int i=0; i<bytes.length; i++) {
            int n=bytes[i]&255; chars[i*2]=digits.charAt(n>>>4); chars[i*2+1]=digits.charAt(n&15);
        }
        return new String(chars);
    }

    static void copyVerified(InputStream in, OutputStream out, long size, String digest) throws Exception {
        if (in == null || size <= 0 || size > MAX_BYTES || !validDigest(digest))
            throw new IOException("Metadados de integridade inválidos.");
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        byte[] buf = new byte[16384]; long total = 0; int n;
        while ((n=in.read(buf)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Operação interrompida.");
            if (n == 0) continue;
            total += n;
            if (total > size) throw new IOException("Arquivo maior que o publicado.");
            sha.update(buf,0,n);
            if (out != null) out.write(buf,0,n);
        }
        if (total != size || !digest.equals("sha256:" + hex(sha.digest())))
            throw new IOException("Arquivo incompleto ou SHA-256 divergente.");
    }
}
