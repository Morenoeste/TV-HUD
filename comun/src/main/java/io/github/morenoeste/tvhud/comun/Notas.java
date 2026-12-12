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

    /**
     * notas.txt en la carpeta externa de la app o, si adb no pudo escribir ahí (Android 11),
     * en la interna (scripts/subir-contenido usa run-as como plan B). Gana la más reciente.
     */
    public static File archivo(Context ctx) {
        File externo = ctx.getExternalFilesDir(null) == null ? null : new File(ctx.getExternalFilesDir(null), "notas.txt");
        File interno = new File(ctx.getFilesDir(), "notas.txt");
        if (externo != null && externo.isFile() && (!interno.isFile() || externo.lastModified() >= interno.lastModified())) return externo;
        return interno.isFile() ? interno : externo;
    }

    public static final String SIN_NOTAS = "Sin notas todavía. Súbelas desde el PC con scripts/subir-contenido.";

    public static List<String> leer(Context ctx) {
        List<String> lineas = new ArrayList<>();
        File f = archivo(ctx);
        if (f != null && f.isFile()) {
            try {
                lineas = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                // Archivo guardado en otra codificación (p. ej. Bloc de notas en ANSI): se lee como Latin-1.
                try {
                    lineas = Files.readAllLines(f.toPath(), StandardCharsets.ISO_8859_1);
                } catch (Exception e2) {
                    Registro.error(ctx, "Notas: no se pudieron leer", e2);
                }
            }
        }
        return parsear(lineas);
    }

    /** Una nota por línea; ignora vacías, comentarios (#) y la marca BOM de Windows. */
    public static List<String> parsear(List<String> lineas) {
        List<String> notas = new ArrayList<>();
        for (String linea : lineas) {
            String l = linea.replace("\uFEFF", "").trim();
            if (!l.isEmpty() && !l.startsWith("#")) notas.add(l);
        }
        if (notas.isEmpty()) notas.add(SIN_NOTAS);
        return notas;
    }
}
