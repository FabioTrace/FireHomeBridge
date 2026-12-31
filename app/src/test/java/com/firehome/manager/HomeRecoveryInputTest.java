package com.firehome.manager;

import static com.firehome.manager.HomeTransaction.Top.*;
import static com.firehome.manager.HomeRequestGate.SignalKind.*;

public final class HomeRecoveryInputTest {
    public static void main(String[] args) {
        HomeForegroundMemo memo = new HomeForegroundMemo();
        assert !memo.checkClock(50000, 1000);
        assert memo.record(LAUNCHER, 50000);
        assert memo.launcherSince(49999) && !memo.launcherSince(50001);
        assert memo.record(AMAZON_HOME, 50200);
        assert !memo.record(LAUNCHER, 50199); // late UsageEvents must not hide Amazon
        assert !memo.record(UNKNOWN, 50300);
        assert memo.amazon();
        assert HomeInputRecovery.replace(true,true,true,false,false,true);
        assert HomeInputRecovery.replace(true,false,true,false,false,true);
        assert !HomeInputRecovery.replace(false,false,true,false,true,true);
        assert !HomeInputRecovery.replace(true,true,true,false,true,false);
        assert !HomeInputRecovery.replace(true,true,true,true,true,true);
        assert HomeInputRecovery.replace(true,true,false,false,true,true);
        assert !HomeInputRecovery.replace(true,false,false,false,true,true);
        assert !HomeInputRecovery.replace(true,true,false,false,false,true);
        HomeRetryEvidence evidence = new HomeRetryEvidence();
        evidence.attempted(1000, 50000);
        assert !evidence.newInput(50050, 1400, 50400);
        assert !evidence.newInput(50349, 1400, 50400);
        assert evidence.newInput(50350, 1400, 50400);
        assert !evidence.newInput(50350, 1400, 60400);
        assert !evidence.newInput(50401, 1400, 50400);
        assert !evidence.newInput(50350, 5000, 54000);
        // Automatic recovery limit is separate from a genuine new key.
        HomeTransaction h = new HomeTransaction();
        for (long now : new long[]{1000, 1500, 2000}) {
            assert h.start(now, 49000+now, RECOVERY, false);
            h.interrupt();
        }
        assert !h.start(2500, 51500, RECOVERY, false);
        assert h.request(2501, 51501, EARLY, false, true);
        h.interrupt();
        assert memo.record(LAUNCHER, 50600);
        assert !memo.amazon();
        assert !memo.record(AMAZON_HOME, 50600);
        assert memo.record(OTHER, 50700) && !memo.amazon();
        assert !memo.checkClock(51000, 2000);
        assert memo.checkClock(41000, 3000); // backward wall clock change
        assert memo.top() == UNKNOWN && memo.record(AMAZON_HOME, 41000);
        assert !memo.checkClock(41100, 3100);
        memo.reset();
        assert memo.top() == UNKNOWN && memo.wall() == -1;
        System.out.println("HomeRecoveryInputTest: OK");
    }
}
