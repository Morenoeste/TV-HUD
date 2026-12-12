package io.github.morenoeste.tvhud.comun;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Crea las carpetas /sdcard/Android/data/&lt;paquete&gt;/files(/comic). En Android 11 adb no puede
 * crearlas por su cuenta ("Permission denied"); scripts/subir-contenido envía esta difusión
 * explícita antes de copiar las notas y el cómic.
 */
public class ReceptorPreparar extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        ctx.getExternalFilesDir(null);
        ctx.getExternalFilesDir("comic");
        //noinspection ResultOfMethodCallIgnored
        new java.io.File(ctx.getFilesDir(), "comic").mkdirs();
        Registro.info(ctx, "Carpetas preparadas para subir contenido");
    }
}
