package io.github.morenoeste.tvhud.comun;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Registro de errores en /sdcard/Android/data/&lt;paquete&gt;/files/registro.txt
 * para traerlo al PC con scripts/traer-registros y corregir después.
 */
public final class Registro {
    private static final String ETIQUETA = "TV-HUD";
    private static final long LIMITE = 256 * 1024;

    private Registro() {}

    public static void info(Context ctx, String mensaje) {
        Log.i(ETIQUETA, mensaje);
        escribir(ctx, "INFO", mensaje, null);
    }

    public static void error(Context ctx, String mensaje, Throwable t) {
        Log.e(ETIQUETA, mensaje, t);
        escribir(ctx, "ERROR", mensaje, t);
    }

    /** Captura los cierres inesperados de la app para dejarlos en el registro. */
    public static void instalarCapturador(Context ctx) {
        final Context app = ctx.getApplicationContext();
        final Thread.UncaughtExceptionHandler previo = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((hilo, t) -> {
            escribir(app, "CIERRE", "Excepción no controlada en " + hilo.getName(), t);
            if (previo != null) previo.uncaughtException(hilo, t);
        });
    }

    private static synchronized void escribir(Context ctx, String nivel, String mensaje, Throwable t) {
        try {
            File dir = ctx.getExternalFilesDir(null);
            if (dir == null) return;
            File f = new File(dir, "registro.txt");
            if (f.length() > LIMITE) {
                File viejo = new File(dir, "registro.anterior.txt");
                //noinspection ResultOfMethodCallIgnored
                viejo.delete();
                //noinspection ResultOfMethodCallIgnored
                f.renameTo(viejo);
            }
            try (FileWriter w = new FileWriter(f, true)) {
                String fecha = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
                w.write(fecha + " [" + nivel + "] " + mensaje + "\n");
                if (t != null) {
                    StringWriter sw = new StringWriter();
                    t.printStackTrace(new PrintWriter(sw));
                    w.write(sw + "\n");
                }
            }
        } catch (Exception ignorado) {
            // Nunca romper la app por fallar al registrar.
        }
    }
}
