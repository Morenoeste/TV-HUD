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

    public static final int ROJO = Color.parseColor("#E23636");
    public static final int AZUL = Color.parseColor("#2B6CFF");
    public static final int CIAN = Color.parseColor("#7FE3FF");
    public static final int TEXTO = Color.parseColor("#F4F7FF");
    public static final int TEXTO_SUAVE = Color.parseColor("#B9C4DC");
    public static final int CRISTAL = Color.argb(70, 20, 30, 60);
    public static final int CRISTAL_FOCO = Color.argb(140, 43, 108, 255);
    public static final int BORDE = Color.argb(90, 255, 255, 255);

    private Hud() {}

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    /** Panel de cristal: fondo translúcido, borde fino y esquinas redondeadas. */
    public static GradientDrawable panel(Context c) {
        return panel(c, CRISTAL, BORDE, 1);
    }

    public static GradientDrawable panel(Context c, int relleno, int borde, int grosorDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(relleno);
        g.setCornerRadius(dp(c, 18));
        g.setStroke(dp(c, grosorDp), borde);
        return g;
    }

    /** Fondo de baldosa con estado de foco (para el control remoto). */
    public static StateListDrawable baldosa(Context c) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, panel(c, CRISTAL_FOCO, ROJO, 3));
        s.addState(new int[]{android.R.attr.state_pressed}, panel(c, CRISTAL_FOCO, ROJO, 3));
        s.addState(new int[]{}, panel(c));
        return s;
    }

    public static TextView texto(Context c, float sp, int color, boolean negrita) {
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setShadowLayer(8f, 0f, 2f, Color.argb(160, 0, 0, 0));
        if (negrita) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        else t.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        return t;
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
        if (h < 12) return "Buenos días";
        if (h < 19) return "Buenas tardes";
        return "Buenas noches";
    }
}
