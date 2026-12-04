package com.nexusstream.app;

import android.app.Application;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

/**
 * Roda antes de qualquer tela. Se o app cair, abre a tela de erro (outro processo) com o motivo,
 * para o cliente tirar uma foto e mandar: aparelho de TV quase nunca tem adb.
 */
public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                String text = "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ") "
                        + Build.MODEL + "\n\n" + Log.getStackTraceString(e);
                startActivity(new Intent(this, CrashActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra("text", text.length() > 3000 ? text.substring(0, 3000) : text));
            } catch (Throwable ignored) {
                // sem a tela de erro, o app fecha do mesmo jeito
            }
            if (old != null) old.uncaughtException(t, e);
        });
    }
}
