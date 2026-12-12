package io.github.morenoeste.tvhud.protector;

import android.content.Context;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.morenoeste.tvhud.comun.Registro;

/**
 * Resúmenes de cada portada (texto propio, sin imágenes), en files/portadas.txt:
 * <pre>
 * # comentario
 * ## 1 | Título del número
 * Primera tarjeta (una línea = una tarjeta)
 * Segunda tarjeta
 * </pre>
 * La portada se empareja por el primer número de su nombre de archivo: "001.jpg", "asm-1.png", "ASM 001.webp" → 1.
 */
public final class Resumenes {
    private Resumenes() {}

    /** Máximo de tarjetas que se apilan bajo los controles. */
    public static final int MAX_TARJETAS = 5;

    public static final class Ficha {
        public final int numero;
        public final String titulo;
        public final List<String> tarjetas;
        Ficha(int numero, String titulo, List<String> tarjetas) {
            this.numero = numero; this.titulo = titulo; this.tarjetas = Collections.unmodifiableList(tarjetas);
        }
    }

    private static final Pattern CABECERA = Pattern.compile("^##\\s*#?(\\d+)\\s*(?:[|:\\-–—]\\s*(.*))?$");
    private static final Pattern NUMERO = Pattern.compile("(\\d+)");

    public static Map<Integer, Ficha> parsear(List<String> lineas) {
        Map<Integer, Ficha> fichas = new HashMap<>();
        int numero = -1;
        String titulo = "";
        List<String> tarjetas = new ArrayList<>();
        for (String bruta : lineas) {
            String l = bruta.replace("﻿", "").trim();
            Matcher m = CABECERA.matcher(l);
            if (m.matches()) {
                if (numero >= 0) fichas.put(numero, new Ficha(numero, titulo, tarjetas));
                numero = Integer.parseInt(m.group(1));
                titulo = m.group(2) == null ? "" : m.group(2).trim();
                tarjetas = new ArrayList<>();
            } else if (!l.isEmpty() && !l.startsWith("#") && numero >= 0 && tarjetas.size() < MAX_TARJETAS) {
                tarjetas.add(l);
            }
        }
        if (numero >= 0) fichas.put(numero, new Ficha(numero, titulo, tarjetas));
        return fichas;
    }

    /** Primer número del nombre de archivo, o -1. */
    public static int numeroDe(String nombreArchivo) {
        Matcher m = NUMERO.matcher(nombreArchivo);
        if (!m.find()) return -1;
        try { return Integer.parseInt(m.group(1)); } catch (NumberFormatException e) { return -1; }
    }

    /** portadas.txt externo o interno (plan B de subir-contenido); gana el más reciente. */
    static File archivo(Context ctx) {
        File ext = ctx.getExternalFilesDir(null) == null ? null : new File(ctx.getExternalFilesDir(null), "portadas.txt");
        File in = new File(ctx.getFilesDir(), "portadas.txt");
        if (ext != null && ext.isFile() && (!in.isFile() || ext.lastModified() >= in.lastModified())) return ext;
        return in.isFile() ? in : null;
    }

    public static Map<Integer, Ficha> leer(Context ctx) {
        File f = archivo(ctx);
        if (f == null) return new HashMap<>();
        try {
            return parsear(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            try { return parsear(Files.readAllLines(f.toPath(), StandardCharsets.ISO_8859_1)); }
            catch (Exception e2) { Registro.error(ctx, "Resúmenes de portadas: no se pudieron leer", e2); return new HashMap<>(); }
        }
    }
}
