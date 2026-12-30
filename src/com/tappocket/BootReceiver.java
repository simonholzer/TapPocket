package com.tappocket;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) { if (new Prefs(c).on()) KnockService.startInBackground(c); }
}
