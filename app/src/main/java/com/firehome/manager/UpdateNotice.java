package com.firehome.manager;

import android.content.Context;
import android.content.SharedPreferences;

/** Persistent foreground-only check cache; no service, polling or notifications. */
final class UpdateNotice {
    static final long SUCCESS_INTERVAL = 6L * 60 * 60 * 1000;
    static final long FAILURE_INTERVAL = 15L * 60 * 1000;
    private UpdateNotice() { }
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("update_notice",Context.MODE_PRIVATE);
    }
    static boolean due(Context c, long now) {
        SharedPreferences p=prefs(c);
        return !ProductIdentity.VERSION.equals(p.getString("checked_for",""))
                || due(now,p.getLong("attempt",0),p.getBoolean("success",false));
    }
    static boolean due(long now, long last, boolean success) {
        return last<=0 || now<last || now-last >= (success?SUCCESS_INTERVAL:FAILURE_INTERVAL);
    }
    static void started(Context c,long now) {
        prefs(c).edit().putString("checked_for",ProductIdentity.VERSION).putLong("attempt",now)
                .putBoolean("success",false).apply();
    }
    static void completed(Context c, SelfUpdatePolicy.Release r) {
        SharedPreferences.Editor e=prefs(c).edit().putBoolean("success",true);
        if(r==null) e.remove("tag").remove("url").remove("digest").remove("size").remove("preview");
        else e.putString("tag",r.tag).putString("url",r.url).putString("digest",r.digest)
                .putLong("size",r.size).putBoolean("preview",r.preview);
        e.apply();
    }
    static SelfUpdatePolicy.Release cached(Context c) {
        SharedPreferences p=prefs(c);
        String tag=p.getString("tag",null), version=SelfUpdatePolicy.versionOfTag(tag);
        if(version==null || SelfUpdatePolicy.compareVersions(version,ProductIdentity.VERSION)<=0) return null;
        return SelfUpdatePolicy.candidate(tag,p.getBoolean("preview",false),false,"FireHomeBridge-"+version+".apk",
            p.getString("url",""),p.getString("digest",""),p.getLong("size",-1));
    }
}
