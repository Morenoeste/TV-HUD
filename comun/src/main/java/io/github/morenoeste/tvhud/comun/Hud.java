package io.github.morenoeste.tvhud.comun;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Estilo HUD de cristal compartido (colores, paneles, textos). */
public final class Hud {
    public static final Locale ES = new Locale("es", "CO");

    /** Rojo y azul fijos (marca del proyecto); el resto de colores sale del tema activo. */
    public static final int ROJO = Color.parseColor("#E23636");
    public static final int AZUL = Color.parseColor("#2B6CFF");

    private Hud() {}

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    /** Panel de cristal: fondo translúcido, borde fino y esquinas redondeadas. */
    public static GradientDrawable panel(Context c) {
        Tema t = Tema.actual();
        return panel(c, t.panel, t.panelBorde, t.panelBordeDp);
    }

    /** Panel grande con más cuerpo (diálogos): en cristal claro oscurece lo de atrás para leer mejor. */
    public static GradientDrawable panelDenso(Context c) {
        Tema t = Tema.actual();
        return t.comic ? panel(c) : panel(c, Color.argb(165, 12, 18, 40), t.panelBorde, t.panelBordeDp);
    }

    public static GradientDrawable panel(Context c, int relleno, int borde, int grosorDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(relleno);
        g.setCornerRadius(dp(c, Tema.actual().comic ? 6 : 18));
        g.setStroke(dp(c, grosorDp), borde);
        return g;
    }

    /** Fondo de baldosa con estado de foco (para el control remoto). */
    public static StateListDrawable baldosa(Context c) {
        StateListDrawable s = new StateListDrawable();
        Tema t = Tema.actual();
        s.addState(new int[]{android.R.attr.state_focused}, panel(c, t.foco, t.focoBorde, t.focoBordeDp));
        s.addState(new int[]{android.R.attr.state_pressed}, panel(c, t.foco, t.focoBorde, t.focoBordeDp));
        s.addState(new int[]{}, panel(c));
        return s;
    }

    /** Texto con un color de rol del tema: usa Tema.actual().texto, .textoSuave, .acento… */
    public static TextView texto(Context c, float sp, int color, boolean negrita) {
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setShadowLayer(8f, 0f, 2f, Color.argb(160, 0, 0, 0));
        if (Tema.actual().comic) {
            t.setTypeface(Typeface.create(negrita ? "sans-serif-condensed" : "sans-serif", negrita ? Typeface.BOLD_ITALIC : Typeface.NORMAL));
            t.setShadowLayer(0.01f, 3f, 3f, Color.BLACK); // sombra dura de cómic
        } else if (negrita) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        else t.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        return t;
    }

    /** Texto que cambia de color al recibir foco su contenedor (amarillo cómic → negro). */
    public static android.content.res.ColorStateList colorTextoBaldosa() {
        Tema t = Tema.actual();
        return new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_focused}, {}},
                new int[]{t.textoEnFoco(), t.texto});
    }

    /** Milisegundos hasta el próximo cambio de minuto (para redibujar el reloj solo entonces). */
    public static long hastaProximoMinuto() {
        long ahora = System.currentTimeMillis();
        return 60_000 - (ahora % 60_000) + 250;
    }

    public static String hora(Date d) {
        return new SimpleDateFormat("HH:mm", ES).format(d);
    }

    public static String fecha(Date d) {
        String s = new SimpleDateFormat("EEEE d 'de' MMMM", ES).format(d);
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    public static String saludo(Date d) {
        int h = Integer.parseInt(new SimpleDateFormat("H", ES).format(d));
        if (h < 5) return "Buenas noches";
        if (h < 12) return "Buenos días";
        if (h < 19) return "Buenas tardes";
        return "Buenas noches";
    }
}
