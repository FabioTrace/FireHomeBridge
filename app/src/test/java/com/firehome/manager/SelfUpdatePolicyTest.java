package com.firehome.manager;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URL;
import java.security.MessageDigest;
import static com.firehome.manager.SelfUpdatePolicy.*;

public final class SelfUpdatePolicyTest {
    interface Checked { void run() throws Exception; }
    private static void rejects(Checked test) throws Exception {
        try { test.run(); throw new AssertionError("Expected rejection"); }
        catch(IOException expected) { }
    }

    private static Release release(String tag, boolean preview) {
        String name="FireHomeBridge-"+versionOfTag(tag)+".apk";
        return candidate(tag,preview,false,name,"https://github.com/"+REPO+"/releases/download/"+tag+"/"+name,
            "sha256:"+CERT,123456);
    }

    public static void main(String[] args) throws Exception {
        assert "4.0.10".equals(versionOfTag("v4.0.10-build.45"));
        assert versionOfTag("v4.0.10-beta")==null && versionOfTag("v04.0.1")==null;
        assert compareVersions("4.0.10","4.0.9")>0;
        assert compareVersions("4.1.0","4.0.99")>0;
        Release a=release("v4.0.10-build.45",true), b=release("v4.0.9-build.99",true);
        assert newer(a,b)==a;
        assert !newer(a,release("v4.0.10",false)).preview;
        assert newer(a,release("v4.0.10-build.46",true)).build==46;
        String name="FireHomeBridge-4.0.10.apk",tag="v4.0.10-build.45",url="https://github.com/"+REPO+"/releases/download/"+tag+"/"+name;
        assert candidate(tag,true,true,name,url,"sha256:"+CERT,1000)==null;
        assert candidate(tag,true,false,name,url,"",1000)==null;
        assert candidate(tag,true,false,name,url,"sha256:"+CERT,MAX_BYTES+1)==null;
        assert candidate(tag,true,false,name,"https://example.com/"+name,"sha256:"+CERT,1000)==null;
        assert candidate(tag,true,false,"wrong.apk",url,"sha256:"+CERT,1000)==null;
        assert allowedDownload(new URL("https://release-assets.githubusercontent.com/a"));
        assert !allowedDownload(new URL("http://github.com/a"));
        assert !allowedDownload(new URL("https://github.com.example.com/a"));
        assert !allowedDownload(new URL("https://user@github.com/a"));
        String pkg=ProductIdentity.ANDROID_APPLICATION_ID,version="4.0.10";
        String[] correct={CERT},wrong={"0000"};
        validateArchive(pkg,version,55,version,51,25,28,correct,correct);
        rejects(() -> validateArchive(pkg,version,51,version,51,25,28,correct,correct));
        rejects(() -> validateArchive(pkg,version,50,version,51,25,28,correct,correct));
        rejects(() -> validateArchive("com.other.app",version,55,version,51,25,28,correct,correct));
        rejects(() -> validateArchive(pkg,"4.0.9",55,version,51,25,28,correct,correct));
        rejects(() -> validateArchive(pkg,version,55,version,51,29,28,correct,correct));
        rejects(() -> validateArchive(pkg,version,55,version,51,25,28,correct,wrong));
        rejects(() -> validateArchive(pkg,version,55,version,51,25,28,wrong,correct));
        rejects(() -> validateArchive(pkg,version,55,version,51,25,28,correct,new String[]{CERT,CERT}));
        byte[] data={1,2,3,4};
        String hash="sha256:"+hex(MessageDigest.getInstance("SHA-256").digest(data));
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        copyVerified(new ByteArrayInputStream(data),out,data.length,hash);
        assert java.util.Arrays.equals(data,out.toByteArray());
        copyVerified(new ByteArrayInputStream(data),null,data.length,hash);
        rejects(() -> copyVerified(new ByteArrayInputStream(data),null,3,hash));
        rejects(() -> copyVerified(new ByteArrayInputStream(data),null,5,hash));
        rejects(() -> copyVerified(new ByteArrayInputStream(data),null,4,"sha256:"+CERT));
        assert platformSigners(correct,null)==correct;
        assert platformSigners(null,correct)==correct;
        assert platformSigners(new String[0],correct)==correct;
        assert platformSigners(null,null)==null;
        assert platformSigners(wrong,null)==wrong;
        rejects(() -> platformSigners(wrong,correct));
        rejects(() -> platformSigners(correct,wrong));
        rejects(() -> platformSigners(new String[]{CERT,CERT},correct));
        // The independent verifier must never treat an ordinary zip as signed.
        java.io.File invalid=java.io.File.createTempFile("unsigned-", ".apk");
        try {
            try (java.util.zip.ZipOutputStream zip=new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(invalid))) {
                zip.putNextEntry(new java.util.zip.ZipEntry("AndroidManifest.xml"));
                zip.write(data); zip.closeEntry();
                zip.putNextEntry(new java.util.zip.ZipEntry("classes.dex"));
                zip.write(data); zip.closeEntry();
            }
            rejects(() -> VerifiedApkSigner.read(invalid));
        } finally { invalid.delete(); }
        assert checkDue(100,0,true);
        assert !checkDue(100+SUCCESS_INTERVAL-1,100,true);
        assert checkDue(100+SUCCESS_INTERVAL,100,true);
        assert !checkDue(100+FAILURE_INTERVAL-1,100,false);
        assert checkDue(100+FAILURE_INTERVAL,100,false);
        assert checkDue(99,100,true);
        System.out.println("SelfUpdatePolicyTest: OK");
    }
}
