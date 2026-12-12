package io.github.morenoeste.tvhud.comun;

import android.content.Context;
import android.graphics.Color;

/**
 * Temas del HUD: "cristal claro" (paneles esmerilados claros) y "rojo cómic"
 * (paneles rojos con borde negro grueso, acento amarillo y trama de puntos).
 * Sin logotipos ni imágenes: solo colores y formas.
 */
public enum Tema {
    CRISTAL_CLARO("cristal_claro", "Cristal claro",
            Color.argb(64, 255, 255, 255), Color.argb(110, 255, 255, 255), 1,
            Color.argb(150, 127, 227, 255), Color.WHITE, 3,
            Color.parseColor("#F7FAFF"), Color.parseColor("#D3DDEE"),
            Color.parseColor("#7FE3FF"), Color.parseColor("#E23636"), false),
    ROJO_COMIC("rojo_comic", "Rojo cómic",
            Color.argb(200, 178, 18, 30), Color.parseColor("#0A0A0A"), 3,
            Color.argb(235, 255, 214, 0), Color.parseColor("#0A0A0A"), 4,
            Color.WHITE, Color.parseColor("#FFE9A8"),
            Color.parseColor("#FFD600"), Color.parseColor("#2B6CFF"), true);

    public final String clave, nombre;
    public final int panel, panelBorde, panelBordeDp, foco, focoBorde, focoBordeDp;
    public final int texto, textoSuave, acento, acento2;
    /** Trama de puntos estilo cómic sobre el fondo y texto oscuro en el foco. */
    public final boolean comic;

    Tema(String clave, String nombre, int panel, int panelBorde, int panelBordeDp, int foco, int focoBorde,
         int focoBordeDp, int texto, int textoSuave, int acento, int acento2, boolean comic) {
        this.clave = clave;
        this.nombre = nombre;
        this.panel = panel;
        this.panelBorde = panelBorde;
        this.panelBordeDp = panelBordeDp;
        this.foco = foco;
        this.focoBorde = focoBorde;
        this.focoBordeDp = focoBordeDp;
        this.texto = texto;
        this.textoSuave = textoSuave;
        this.acento = acento;
        this.acento2 = acento2;
        this.comic = comic;
    }

    /** Color del texto sobre una baldosa enfocada (amarillo en cómic → texto negro). */
    public int textoEnFoco() { return comic ? Color.parseColor("#0A0A0A") : texto; }

    public Tema siguiente() { return values()[(ordinal() + 1) % values().length]; }

    public static Tema desdeClave(String clave) {
        for (Tema t : values()) if (t.clave.equals(clave)) return t;
        return CRISTAL_CLARO;
    }

    // Tema activo de la app (cada app guarda el suyo; el inicio se lo pasa a ¿Qué ver?).
    private static Tema actual = CRISTAL_CLARO;

    public static Tema actual() { return actual; }

    public static Tema cargar(Context ctx) {
        actual = desdeClave(ctx.getSharedPreferences("tema", Context.MODE_PRIVATE).getString("tema", CRISTAL_CLARO.clave));
        return actual;
    }

    public static void guardar(Context ctx, Tema t) {
        actual = t;
        ctx.getSharedPreferences("tema", Context.MODE_PRIVATE).edit().putString("tema", t.clave).apply();
    }
}
