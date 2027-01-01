package com.firehome.manager;

import static com.firehome.manager.HomeTransaction.Top.*;
import static com.firehome.manager.HomeRequestGate.SignalKind.*;

public final class HomeRecoveryInputTest {
    public static void main(String[] args) {
        String route = "com.amazon.tv.launcher/.ui.HomeActivity_vNext";
        assert HomeInputRecovery.systemHome(28, 1000, route, 50001, 50010, 50000);
        assert !HomeInputRecovery.systemHome(28, 1000, route, 50000, 50010, 50000);
        assert !HomeInputRecovery.systemHome(28, 1000, route, 50001, 50352, 0);
        assert !HomeInputRecovery.systemHome(28, 1000, route, 50001, 50000, 0);
        assert !HomeInputRecovery.systemHome(28, 2000, route, 50001, 50010, 0);
        assert !HomeInputRecovery.systemHome(29, 1000, route, 50001, 50010, 0);
        assert !HomeInputRecovery.systemHome(28, 1000, route + "Settings", 50001, 50010, 0);
        // AFTSSS: Amazon resumed at +83. Another system HOME arrived while
        // Projectivy was still cached as visible. Delivery lag was 88 ms.
        long base = 1798780352706L;
        HomeTransaction passive = new HomeTransaction();
        assert passive.request(1141, base + 141, EARLY, true, false);
        assert passive.checking() && !passive.pending();
        HomeLogParser.Entry event = HomeLogParser.parse("1798780353.077 1000 535 635 I ActivityManager: "
                + "START u0 {act=android.intent.action.MAIN cat=[android.intent.category.HOME] "
                + "flg=0x10200000 cmp=" + route + " (has extras)} from uid 1000");
        assert HomeLogParser.isAmazonHomeStart(event);
        long emitted = Math.round(event.epochSeconds * 1000);
        boolean fast = HomeInputRecovery.systemHome(28, event.callerUid, event.component,
                emitted, base + 459, base - 1);
        assert fast && passive.request(1459, base + 459, EARLY, !fast, false);
        assert passive.pending();
        assert passive.arrived(base + 682);
        // Third signal was delivered only after arrival.
        assert !HomeInputRecovery.systemHome(28, 1000, route, base + 497, base + 1140, base + 682);
        HomeTransaction delayed = new HomeTransaction();
        assert delayed.request(1000, 50000, EARLY, false, false);
        assert !delayed.requireAmazonEvidence(1100);
        assert delayed.arrived(50140);
        assert delayed.requireAmazonEvidence(1594);
        assert delayed.check(UNKNOWN, 1922) == HomeTransaction.Check.AGAIN;
        assert delayed.requireAmazonEvidence(2412);
        assert !delayed.requireAmazonEvidence(2500);
        assert delayed.request(2610, 51610, EARLY, false, false);
        assert !delayed.requireAmazonEvidence(2620);
        // AFTSSS: target resumed at +130 ms, another Amazon START at +164 ms.
        String resume = "1798782179.039 1000 535 624 I am_resume_activity: "
                + "[0,255,49,com.spocky.projengmenu/.ui.home.MainActivity]";
        assert HomeLogParser.projectivyResumed(HomeLogParser.parse(resume));
        assert !HomeLogParser.projectivyResumed(HomeLogParser.parse(resume.replace(" 1000 ", " 2000 ")));
        assert !HomeLogParser.projectivyResumed(HomeLogParser.parse(resume.replace("MainActivity", "Settings")));
        assert !HomeLogParser.projectivyResumed(HomeLogParser.parse(resume.replace("[0,", "[1,")));
        HomeTransaction rapid = new HomeTransaction();
        assert rapid.request(1000, 50000, EARLY, false, false);
        assert !rapid.acceptsResume(49999, 50130);
        assert !rapid.acceptsResume(50130, 51200);
        assert rapid.acceptsResume(50130, 50200);
        assert rapid.arrived(50200);
        assert !rapid.acceptsResume(50130, 50210);
        assert rapid.currentLog(1275, 50164, 1275, 50275);
        assert rapid.request(1275, 50275, EARLY, false, false);
        assert !rapid.acceptsResume(50130, 50276);
        HomeLogParser.ResumeHint hint = new HomeLogParser.ResumeHint();
        String amazon = resume.replace("com.spocky.projengmenu/.ui.home.MainActivity",
                "com.amazon.tv.launcher/.ui.HomeActivity_vNext").replace("2179.039", "2361.160");
        hint.observe(HomeLogParser.parse(amazon));
        assert hint.amazonAfter(1798782361030L, 1798782361482L);
        assert !hint.amazonAfter(1798782361160L, 1798782361482L);
        assert !hint.amazonAfter(1798782361030L, 1798782361159L);
        assert !hint.amazonAfter(1798782361030L, 1798782362661L);
        hint.observe(HomeLogParser.parse(resume.replace("2179.039", "2361.210")));
        assert !hint.amazonAfter(1798782361030L, 1798782361482L);
        // AFTSSS with GET_USAGE_STATS off: late HOME accessibility callback
        // after a completed Projectivy resume, without another system START.
        assert hint.projectivyAfter(1798782361030L, 1798782361610L);
        assert !hint.projectivyAfter(-1L, 1798782361610L);
        assert !hint.projectivyAfter(1798782361210L, 1798782361610L);
        assert !hint.projectivyAfter(1798782361030L, 1798782361209L);
        assert !hint.projectivyAfter(1798782361030L, 1798782362711L);
        hint.observe(HomeLogParser.parse(amazon.replace(" 1000 ", " 2000 ")));
        assert !hint.amazonAfter(1798782361030L, 1798782361482L);
        assert hint.projectivyAfter(1798782361030L, 1798782361482L);
        hint.homeStarted();
        assert !hint.projectivyAfter(1798782361030L, 1798782361482L);
        assert hint.observe(HomeLogParser.parse(resume.replace("2179.039", "2361.210")));
        assert !hint.observe(HomeLogParser.parse(amazon.replace("2361.160", "2361.230")));
        assert !hint.projectivyAfter(1798782361030L, 1798782361482L);
        assert hint.amazonAfter(1798782361030L, 1798782361482L);
        hint.homeStarted();
        assert hint.amazonAfter(1798782361030L, 1798782361482L);
        hint.observe(HomeLogParser.parse(amazon));
        hint.observe(HomeLogParser.parse(resume.replace("2179.039", "2361.240").replace("MainActivity", "Other")));
        assert !hint.amazonAfter(1798782361030L, 1798782361482L);
        HomeTransaction lateWindow = new HomeTransaction();
        assert lateWindow.request(1000, 1798782360934L, EARLY, false, false);
        assert lateWindow.resumeFloor() < 0;
        hint.observe(HomeLogParser.parse(amazon));
        assert lateWindow.arrived(1798782361243L);
        assert !hint.amazonAfter(lateWindow.sinceWall(), 1798782361704L);
        assert hint.amazonAfter(lateWindow.resumeFloor(), 1798782361704L);
        assert lateWindow.navigating(1900, 1798782361834L);
        assert lateWindow.resumeFloor() < 0;
        HomeTransaction burst = new HomeTransaction();
        assert burst.request(1000, 50000, EARLY, false, false);
        assert !burst.request(1090, 50090, EARLY, false, false);
        assert burst.arrived(50100);
        assert burst.request(1400, 50400, EARLY, false, false);
        assert burst.pending();
        assert burst.arrived(50500);
        assert burst.navigating(2000, 51000);
        assert burst.protectNavigation(2723);
        assert !burst.protectNavigation(3500);
        assert burst.request(3501, 52501, EARLY, false, false);
        assert burst.arrived(52600);
        assert burst.navigating(3700, 52700);
        assert burst.protectNavigation(3800);
        assert burst.request(3800, 52800, EARLY, false, false);
        assert !burst.protectNavigation(3801);
        burst.reset();
        assert !burst.protectNavigation(3802);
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
