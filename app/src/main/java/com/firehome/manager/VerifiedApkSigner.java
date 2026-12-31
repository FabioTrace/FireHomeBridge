package com.firehome.manager;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Locale;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** Android 9 firmware fallback: verify every payload entry of the original v1-signed APK. */
final class VerifiedApkSigner {
    private VerifiedApkSigner() { }

    static String[] read(File apk) throws Exception {
        if (apk == null || !apk.isFile() || apk.length() <= 0 || apk.length() > SelfUpdatePolicy.MAX_BYTES)
            throw new IOException("APK indisponível para verificação de assinatura.");
        long bytes = 0;
        int entries = 0, signed = 0;
        boolean manifest = false, dex = false;
        HashSet<String> names = new HashSet<>();
        byte[] buffer = new byte[16384];
        try (JarFile jar = new JarFile(apk, true)) {
            Enumeration<JarEntry> it = jar.entries();
            while (it.hasMoreElements()) {
                JarEntry entry = it.nextElement();
                String name = entry.getName();
                if (++entries > 4096 || !names.add(name))
                    throw new IOException("Estrutura de APK inválida.");
                if (entry.isDirectory() || signatureMetadata(name)) continue;
                try (InputStream in = jar.getInputStream(entry)) {
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        bytes += n;
                        if (bytes > 64L * 1024 * 1024 || Thread.currentThread().isInterrupted())
                            throw new IOException("Verificação de assinatura interrompida.");
                    }
                }
                Certificate[] certs = entry.getCertificates();
                if (certs == null || certs.length != 1) throw new IOException("Entrada sem assinatura original.");
                String cert = SelfUpdatePolicy.hex(MessageDigest.getInstance("SHA-256").digest(certs[0].getEncoded()));
                if (!SelfUpdatePolicy.CERT.equals(cert)) throw new IOException("Certificado v1 diferente do original.");
                signed++;
                manifest |= "AndroidManifest.xml".equals(name);
                dex |= "classes.dex".equals(name);
            }
        } catch (SecurityException invalid) { throw new IOException("Assinatura v1 inválida.", invalid); }
        if (signed == 0 || !manifest || !dex) throw new IOException("APK incompleto ou sem assinatura verificável.");
        return new String[]{SelfUpdatePolicy.CERT};
    }

    private static boolean signatureMetadata(String name) {
        String upper = name.toUpperCase(Locale.US);
        if ("META-INF/MANIFEST.MF".equals(upper)) return true;
        if (!upper.startsWith("META-INF/") || upper.substring(9).contains("/")) return false;
        return upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC");
    }
}
