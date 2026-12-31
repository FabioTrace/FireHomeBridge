package com.firehome.manager;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Non-exported explicit callback from PackageInstaller. */
public final class SelfUpdateReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent) {
        SelfUpdateSession.receive(context,intent);
    }
}
