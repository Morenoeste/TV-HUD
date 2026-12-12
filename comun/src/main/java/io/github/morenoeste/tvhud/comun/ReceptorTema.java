package io.github.morenoeste.tvhud.comun;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Recibe el tema elegido en el Inicio HUD para que ¿Qué ver? y el protector usen el mismo.
 * Se declara en el manifiesto de cada app que lo necesita.
 */
public class ReceptorTema extends BroadcastReceiver {
    public static final String ACCION = "io.github.morenoeste.tvhud.TEMA";
    public static final String EXTRA = "tema";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String clave = intent.getStringExtra(EXTRA);
        if (clave != null) Tema.guardar(ctx, Tema.desdeClave(clave));
    }

    /** Envía el tema a las otras apps de TV-HUD (difusión explícita, permitida en Android 8+). */
    public static void difundir(Context ctx, Tema t) {
        for (String paq : new String[]{"io.github.morenoeste.tvhud.quever", "io.github.morenoeste.tvhud.protector"}) {
            Intent i = new Intent(ACCION).setClassName(paq, ReceptorTema.class.getName()).putExtra(EXTRA, t.clave);
            ctx.sendBroadcast(i);
        }
    }
}
