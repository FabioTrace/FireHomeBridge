package com.firehome.manager;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.os.SystemClock;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;

/** System-owned staging and explicit confirmation for an already verified self update. */
final class SelfUpdateSession {
    static final String ACTION = ProductIdentity.ANDROID_APPLICATION_ID + ".action.UPDATE_RESULT";
    private static final String PREFS = "self_update_session";
    private static WeakReference<ManagerActivity> visible = new WeakReference<>(null);
    // Accessed only by the main thread (activity and broadcast receiver).
    private static Intent confirmation;
    private static int confirmationId = -1;
    private SelfUpdateSession() { }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
    }
    private static PackageInstaller installer(Context c) {
        return c.getPackageManager().getPackageInstaller();
    }
    private static int savedId(Context c) { return prefs(c).getInt("id",-1); }

    static boolean active(Context c) {
        int id=savedId(c);
        if(id<0) return false;
        try {
            if(installer(c).getSessionInfo(id)!=null) return true;
        } catch(RuntimeException unknown) { return true; }
        // A session may have finished while the process was dead.
        prefs(c).edit().remove("id").apply();
        return false;
    }

    static void stage(Context context, SelfUpdate.Pending p) throws Exception {
        if(active(context)) throw new IOException("Já existe uma instalação em andamento.");
        PackageInstaller pi=installer(context);
        PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        params.setSize(p.size);
        if(Build.VERSION.SDK_INT>=31)
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        int id=pi.createSession(params);
        boolean submitted=false;
        try {
            if(!prefs(context).edit().putInt("id",id).remove("result").commit())
                throw new IOException("Não foi possível registrar a instalação.");
            try(PackageInstaller.Session session=pi.openSession(id)) {
                try(FileInputStream in=new FileInputStream(p.file);
                        OutputStream out=session.openWrite("base.apk",0,p.size)) {
                    // Hash the bytes actually given to the installer, not just the cache.
                    SelfUpdatePolicy.copyVerified(in,out,p.size,p.digest);
                    session.fsync(out);
                }
                Intent callback=new Intent(context,SelfUpdateReceiver.class).setAction(ACTION);
                callback.putExtra("bridge_session_id",id);
                int flags=PendingIntent.FLAG_UPDATE_CURRENT;
                if(Build.VERSION.SDK_INT>=31) flags|=PendingIntent.FLAG_MUTABLE;
                PendingIntent token=PendingIntent.getBroadcast(context,id,callback,flags);
                session.commit(token.getIntentSender());
                submitted=true;
            }
        } finally {
            if(!submitted) {
                try { pi.abandonSession(id); } catch(RuntimeException ignored) { }
                if(savedId(context)==id) prefs(context).edit().remove("id").apply();
            }
        }
    }

    static void attach(ManagerActivity activity) {
        visible=new WeakReference<>(activity);
    }

    static void detach(ManagerActivity activity) {
        if(visible.get()==activity) visible.clear();
    }

    static Intent takeConfirmation(Context context) {
        if(confirmationId!=savedId(context) || confirmation==null) return null;
        Intent intent=confirmation;
        confirmation=null;
        confirmationId=-1;
        return intent;
    }

    static void cancel(Context context) throws IOException {
        int id=savedId(context);
        if(id<0) return;
        try { installer(context).abandonSession(id); }
        catch(RuntimeException failure) {
            if(active(context)) throw new IOException("O instalador ainda está em uso.",failure);
        }
        if(savedId(context)==id) prefs(context).edit().remove("id").apply();
        confirmation=null;
        confirmationId=-1;
    }

    static String takeResult(Context context) {
        String result=prefs(context).getString("result",null);
        if(result!=null) prefs(context).edit().remove("result").apply();
        return result;
    }

    @SuppressWarnings("deprecation")
    static void receive(Context context, Intent intent) {
        if(intent==null || !ACTION.equals(intent.getAction())) return;
        int id=intent.getIntExtra("bridge_session_id",-1);
        if(id<0 || savedId(context)!=id
                || intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,id)!=id) return;
        int status=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        String message;
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION) {
            confirmation=intent.getParcelableExtra(Intent.EXTRA_INTENT);
            confirmationId=id;
            message=confirmation!=null ? "Confirme a atualização no Fire OS."
                    : "Confirmação indisponível. Cancele a instalação e tente novamente.";
        } else {
            confirmation=null;
            confirmationId=-1;
            String detail=intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            if(detail!=null && detail.length()>240) detail=detail.substring(0,240);
            message=status==PackageInstaller.STATUS_SUCCESS ? "Atualização instalada."
                    : status==PackageInstaller.STATUS_FAILURE_ABORTED ? "Instalação cancelada."
                    : "Instalação não concluída ("+status+")."+(detail==null?"":" "+detail);
            prefs(context).edit().remove("id").putString("result",message).apply();
        }
        DiagnosticJournal.record(System.currentTimeMillis(),SystemClock.elapsedRealtime(),"UPDATE",
                "PackageInstaller "+status+" | "+message);
        ManagerActivity activity=visible.get();
        if(activity!=null) activity.onSelfUpdateSessionChanged();
    }
}
