package com.firehome.manager;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import static com.firehome.manager.InstallerPolicy.*;

public final class InstallerPolicyTest {
    private static boolean accepted(byte[] input, long len, String digest) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            copy(new ByteArrayInputStream(input), out, len, digest);
            return java.util.Arrays.equals(input, out.toByteArray());
        } catch (IOException rejected) { return false; }
    }

    public static void main(String[] args) throws Exception {
        byte[] sample = {97, 98, 99};
        String hash = "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        assert accepted(sample, 3, hash) && accepted(sample, -1, null);
        assert !accepted(sample, 4, hash) && !accepted(sample, 3, hash + "1");
        assert !accepted(new byte[0], -1, null) && !accepted(sample, 3, "invalid");
        validate("test.app", null, "external.app", 25, 28);
        validate("test.app", "tv.dumbtv.home", "tv.dumbtv.home", 28, 28);
        for (String pkg : new String[]{"test.app", "com.amazon.tv.launcher", null, "other.app"}) {
            try {
                validate("test.app", "correct.app", pkg, 25, 28);
                throw new AssertionError("Unexpected package");
            } catch (IOException expected) { }
        }
        try {
            validate("test.app", null, "external.app", 29, 28);
            throw new AssertionError("Unsupported SDK");
        } catch (IOException expected) { }
        assert result(47, -1) == Result.PENDING && result(47, 46) == Result.PENDING;
        assert result(47, 47) == Result.INSTALLED && result(47, 48) == Result.NEWER;
        assert result(0x100000001L, 2) == Result.PENDING;
        System.out.println("InstallerPolicyTest: OK");
    }
}
