package io.github.morenoeste.tvhud.comun;

import android.content.Context;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Notas en texto plano: /sdcard/Android/data/&lt;paquete&gt;/files/notas.txt
 * (una nota por línea; las líneas que empiezan con # se ignoran).
 * Se suben desde el PC con scripts/subir-contenido.
 */
public final class Notas {
    private Notas() {}

    public static File archivo(Context ctx) {
        File dir = ctx.getExternalFilesDir(null);
        return dir == null ? null : new File(dir, "notas.txt");
    }

    public static List<String> leer(Context ctx) {
        List<String> notas = new ArrayList<>();
        File f = archivo(ctx);
        if (f != null && f.isFile()) {
            try {
                for (String linea : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                    String l = linea.trim();
                    if (!l.isEmpty() && !l.startsWith("#")) notas.add(l);
                }
            } catch (Exception e) {
                Registro.error(ctx, "Notas: no se pudieron leer", e);
            }
        }
        if (notas.isEmpty()) {
            notas.add("Sin notas todavía. Súbelas desde el PC con scripts/subir-contenido.");
        }
        return notas;
    }
}
