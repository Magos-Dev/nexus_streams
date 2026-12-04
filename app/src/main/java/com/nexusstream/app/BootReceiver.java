package com.nexusstream.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Abre o app sozinho quando o aparelho termina de ligar. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        // shortcut: Android 10+ bloqueia abrir tela em segundo plano; vale para TV box com Android 9 ou menor.
        c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
