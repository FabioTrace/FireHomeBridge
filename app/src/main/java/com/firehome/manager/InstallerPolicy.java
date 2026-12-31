package com.firehome.manager;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.Locale;

/** File integrity is independent of the version Android actually made available. */
final class InstallerPolicy {
    enum Result { PENDING, INSTALLED, NEWER }

    static Result result(long wanted, long installed) {
        if (installed < 0 || installed < wanted) return Result.PENDING;
        return installed == wanted ? Result.INSTALLED : Result.NEWER;
    }

    static void validate(String self, String expected, String actual, int minSdk, int deviceSdk)
            throws IOException {
        if (!LauncherCatalog.isValidLauncherTarget(self, actual)
                || (expected != null && !expected.equals(actual))) {
            throw new IOException("Pacote inválido, reservado ou diferente do esperado.");
        }
        if (minSdk > deviceSdk) throw new IOException("APK exige API " + minSdk + ". Este aparelho usa API " + deviceSdk + ".");
    }

    static void copy(InputStream in, OutputStream out, long length, String digest) throws Exception {
        if (in == null) throw new IOException("Arquivo indisponível.");
        String expected = digest == null ? "" : digest.trim().toLowerCase(Locale.US);
        MessageDigest sha = expected.isEmpty() ? null : MessageDigest.getInstance("SHA-256");
        byte[] buf = new byte[16384];
        long bytes = 0;
        int n;
        while ((n = in.read(buf)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Operação interrompida.");
            bytes += n;
            if (length >= 0 && bytes > length) throw new IOException("Arquivo maior que o anunciado.");
            out.write(buf, 0, n);
            if (sha != null) sha.update(buf, 0, n);
        }
        if (bytes == 0 || (length >= 0 && bytes != length)) throw new IOException("Arquivo vazio ou incompleto.");
        if (sha != null) {
            StringBuilder hex = new StringBuilder("sha256:");
            for (byte b : sha.digest()) hex.append(String.format(Locale.US, "%02x", b));
            if (!expected.equals(hex.toString())) throw new IOException("SHA-256 divergente ou inválido.");
        }
    }
}
