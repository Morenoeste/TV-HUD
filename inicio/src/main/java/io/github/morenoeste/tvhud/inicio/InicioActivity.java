package io.github.morenoeste.tvhud.inicio;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.morenoeste.tvhud.comun.Clima;
import io.github.morenoeste.tvhud.comun.FondoClimaView;
import io.github.morenoeste.tvhud.comun.Hud;
import io.github.morenoeste.tvhud.comun.Notas;
import io.github.morenoeste.tvhud.comun.Registro;

/** Pantalla de inicio HUD: hora, clima de La Ceja de fondo, favoritas, apps y notas. */
public class InicioActivity extends Activity {

    static final String PAQ_QUEVER = "io.github.morenoeste.tvhud.quever";
    static final String PAQ_PROTECTOR = "io.github.morenoeste.tvhud.protector";
    /** Launchers de fábrica conocidos (Google TV y Android TV clásico). */
    static final String[] LAUNCHERS_ORIGINALES = {
            "com.google.android.apps.tv.launcherx",
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher",
    };
    /** Orden preferido de favoritas si están instaladas. */
    static final String[] FAVORITAS = {
            PAQ_QUEVER,
            "com.netflix.ninja",
            "com.google.android.youtube.tv",
            "com.disney.disneyplus",
            "com.amazon.amazonvideo.livingroom",
            "com.hbo.hbonow", "com.wbd.stream",
            "com.apple.atve.androidtv.appletv",
            "com.spotify.tv.android",
            "com.google.android.youtube.tvmusic",
            "com.plexapp.android",
            "org.videolan.vlc",
    };

    private static final long CADA_RELOJ = 10_000;
    private static final long CADA_CLIMA = 15 * 60_000;
    private static final long CADA_NOTA = 12_000;

    private final Handler h = new Handler(Looper.getMainLooper());
    private FondoClimaView fondo;
    private TextView tHora, tFecha, tSaludo, tTemp, tDesc, tResumen, tNota;
    private GridLayout gFavoritas, gApps;
    private List<String> notas = new ArrayList<>();
    private int indiceNota = 0;
    private BroadcastReceiver receptorPaquetes;

    private final Runnable relojTic = new Runnable() {
        @Override public void run() { pintarReloj(); h.postDelayed(this, CADA_RELOJ); }
    };
    private final Runnable climaTic = new Runnable() {
        @Override public void run() { pedirClima(); h.postDelayed(this, CADA_CLIMA); }
    };
    private final Runnable notaTic = new Runnable() {
        @Override public void run() { siguienteNota(); h.postDelayed(this, CADA_NOTA); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Registro.instalarCapturador(this);
        setContentView(construir());
        Clima.Datos guardado = Clima.guardado(this);
        pintarClima(guardado);
        registrarPaquetes();
        Registro.info(this, "Inicio HUD abierto");
    }

    @Override
    protected void onResume() {
        super.onResume();
        cargarApps();
        notas = Notas.leer(this);
        indiceNota = -1;
        h.post(relojTic);
        h.post(climaTic);
        h.post(notaTic);
        fondo.setAnimar(true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacksAndMessages(null);
        fondo.setAnimar(false);
    }

    @Override
    protected void onDestroy() {
        if (receptorPaquetes != null) unregisterReceiver(receptorPaquetes);
        super.onDestroy();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // Atrás en el inicio no debe cerrar el inicio: vuelve al principio de la lista.
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (gFavoritas.getChildCount() > 0) gFavoritas.getChildAt(0).requestFocus();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Al pulsar Inicio estando ya aquí: foco a la primera favorita.
        if (gFavoritas != null && gFavoritas.getChildCount() > 0) gFavoritas.getChildAt(0).requestFocus();
    }

    // ---------------------------------------------------------------- interfaz

    private View construir() {
        FrameLayout raiz = new FrameLayout(this);
        fondo = new FondoClimaView(this);
        raiz.addView(fondo, new FrameLayout.LayoutParams(-1, -1));

        int m = Hud.dp(this, 36);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(m, Hud.dp(this, 24), m, Hud.dp(this, 20));
        raiz.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // Cabecera: reloj a la izquierda, clima a la derecha.
        LinearLayout cab = new LinearLayout(this);
        cab.setOrientation(LinearLayout.HORIZONTAL);
        cab.setGravity(Gravity.CENTER_VERTICAL);
        col.addView(cab, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout reloj = new LinearLayout(this);
        reloj.setOrientation(LinearLayout.VERTICAL);
        tHora = Hud.texto(this, 64, Hud.TEXTO, true);
        tFecha = Hud.texto(this, 20, Hud.TEXTO, false);
        tSaludo = Hud.texto(this, 16, Hud.CIAN, false);
        reloj.addView(tHora);
        reloj.addView(tFecha);
        reloj.addView(tSaludo);
        cab.addView(reloj, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout clima = new LinearLayout(this);
        clima.setOrientation(LinearLayout.VERTICAL);
        clima.setGravity(Gravity.END);
        clima.setBackground(Hud.panel(this));
        int p = Hud.dp(this, 16);
        clima.setPadding(p + p, p, p + p, p);
        TextView lugar = Hud.texto(this, 14, Hud.CIAN, true);
        lugar.setText(Clima.LUGAR.toUpperCase(Hud.ES) + " · ANTIOQUIA");
        lugar.setLetterSpacing(0.15f);
        tTemp = Hud.texto(this, 48, Hud.TEXTO, true);
        tDesc = Hud.texto(this, 18, Hud.TEXTO, false);
        tResumen = Hud.texto(this, 13, Hud.TEXTO_SUAVE, false);
        clima.addView(lugar);
        clima.addView(tTemp);
        clima.addView(tDesc);
        clima.addView(tResumen);
        cab.addView(clima, new LinearLayout.LayoutParams(-2, -2));

        // Cuerpo desplazable con favoritas y apps.
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        LinearLayout cuerpo = new LinearLayout(this);
        cuerpo.setOrientation(LinearLayout.VERTICAL);
        cuerpo.setPadding(0, Hud.dp(this, 12), 0, Hud.dp(this, 12));
        scroll.addView(cuerpo);
        LinearLayout.LayoutParams lpScroll = new LinearLayout.LayoutParams(-1, 0, 1f);
        lpScroll.topMargin = Hud.dp(this, 12);
        col.addView(scroll, lpScroll);

        cuerpo.addView(titulo("FAVORITAS"));
        gFavoritas = rejilla();
        cuerpo.addView(gFavoritas);
        cuerpo.addView(titulo("APLICACIONES"));
        gApps = rejilla();
        cuerpo.addView(gApps);

        // Pie: notas rotativas.
        LinearLayout pie = new LinearLayout(this);
        pie.setOrientation(LinearLayout.HORIZONTAL);
        pie.setGravity(Gravity.CENTER_VERTICAL);
        pie.setBackground(Hud.panel(this));
        pie.setPadding(p, Hud.dp(this, 10), p, Hud.dp(this, 10));
        TextView etiqueta = Hud.texto(this, 13, Hud.ROJO, true);
        etiqueta.setText("NOTAS  ");
        etiqueta.setLetterSpacing(0.15f);
        tNota = Hud.texto(this, 16, Hud.TEXTO, false);
        tNota.setSingleLine(true);
        tNota.setEllipsize(TextUtils.TruncateAt.END);
        pie.addView(etiqueta);
        pie.addView(tNota, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams lpPie = new LinearLayout.LayoutParams(-1, -2);
        lpPie.topMargin = Hud.dp(this, 8);
        col.addView(pie, lpPie);

        return raiz;
    }

    private TextView titulo(String s) {
        TextView t = Hud.texto(this, 13, Hud.CIAN, true);
        t.setText(s);
        t.setLetterSpacing(0.2f);
        t.setPadding(Hud.dp(this, 4), Hud.dp(this, 14), 0, Hud.dp(this, 6));
        return t;
    }

    private GridLayout rejilla() {
        GridLayout g = new GridLayout(this);
        g.setColumnCount(6);
        g.setUseDefaultMargins(false);
        g.setClipChildren(false);
        g.setClipToPadding(false);
        return g;
    }

    private View baldosa(CharSequence nombre, Drawable imagen, boolean esBanner, View.OnClickListener accion) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.setFocusable(true);
        b.setClickable(true);
        b.setBackground(Hud.baldosa(this));
        int p = Hud.dp(this, 6);
        b.setPadding(p, p, p, p);

        ImageView iv = new ImageView(this);
        iv.setScaleType(esBanner ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
        iv.setImageDrawable(imagen);
        iv.setClipToOutline(true);
        iv.setBackground(Hud.panel(this, 0x00000000, 0x00000000, 0));
        int alto = esBanner ? Hud.dp(this, 70) : Hud.dp(this, 52);
        b.addView(iv, new LinearLayout.LayoutParams(esBanner ? -1 : alto, alto));

        TextView t = Hud.texto(this, 12, Hud.TEXTO, false);
        t.setText(nombre);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Hud.dp(this, 4), 0, 0);
        b.addView(t, new LinearLayout.LayoutParams(-1, -2));

        b.setOnClickListener(accion);
        b.setOnFocusChangeListener((v, foco) -> {
            v.animate().scaleX(foco ? 1.08f : 1f).scaleY(foco ? 1.08f : 1f).setDuration(140).start();
            v.setElevation(foco ? Hud.dp(this, 8) : 0);
        });

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = Hud.dp(this, 138);
        lp.height = Hud.dp(this, 104);
        int mm = Hud.dp(this, 6);
        lp.setMargins(mm, mm, mm, mm);
        b.setLayoutParams(lp);
        return b;
    }

    // ---------------------------------------------------------------- datos

    private void pintarReloj() {
        Date ahora = new Date();
        tHora.setText(Hud.hora(ahora));
        tFecha.setText(Hud.fecha(ahora));
        tSaludo.setText(Hud.saludo(ahora));
    }

    private void pedirClima() {
        Clima.actualizar(this, this::pintarClima);
    }

    private void pintarClima(Clima.Datos d) {
        fondo.setClima(d);
        tTemp.setText(d.temperaturaTexto());
        tDesc.setText(d.valido() ? d.descripcion() : "Sin conexión");
        tResumen.setText(d.valido() ? d.resumen().replace(d.descripcion() + " · ", "") : "Se usará el último dato guardado");
    }

    private void siguienteNota() {
        if (notas.isEmpty()) return;
        indiceNota = (indiceNota + 1) % notas.size();
        tNota.setAlpha(0f);
        tNota.setText(notas.get(indiceNota));
        tNota.animate().alpha(1f).setDuration(400).start();
    }

    private void cargarApps() {
        PackageManager pm = getPackageManager();
        Map<String, ActivityInfo> porPaquete = new LinkedHashMap<>();
        Set<String> conBanner = new HashSet<>();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                ActivityInfo ai = ri.activityInfo;
                if (ai.packageName.equals(getPackageName())) continue;
                if (!porPaquete.containsKey(ai.packageName)) {
                    porPaquete.put(ai.packageName, ai);
                    if (cat.equals(Intent.CATEGORY_LEANBACK_LAUNCHER)) conBanner.add(ai.packageName);
                }
            }
        }

        View foco = getCurrentFocus();
        String paqueteFoco = foco != null ? (String) foco.getTag() : null;

        gFavoritas.removeAllViews();
        gApps.removeAllViews();

        for (String paq : FAVORITAS) {
            ActivityInfo ai = porPaquete.get(paq);
            if (ai != null) gFavoritas.addView(baldosaApp(pm, ai, conBanner.contains(paq)));
        }
        // Utilidades del sistema y vuelta al inicio original.
        gFavoritas.addView(utilidad("Protector ahora", PAQ_PROTECTOR, v -> iniciarProtector()));
        gFavoritas.addView(utilidad("Ajustes", "ajustes", v -> abrir(new Intent(Settings.ACTION_SETTINGS))));
        String original = launcherOriginal(pm);
        if (original != null) {
            gFavoritas.addView(utilidad("Inicio original", "original", v -> abrir(
                    pm.getLaunchIntentForPackage(original) != null
                            ? pm.getLaunchIntentForPackage(original)
                            : new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(original))));
        }

        List<ActivityInfo> resto = new ArrayList<>();
        Set<String> fav = new HashSet<>(java.util.Arrays.asList(FAVORITAS));
        for (ActivityInfo ai : porPaquete.values()) if (!fav.contains(ai.packageName)) resto.add(ai);
        Collator col = Collator.getInstance(Hud.ES);
        resto.sort((a, b) -> col.compare(String.valueOf(a.loadLabel(pm)), String.valueOf(b.loadLabel(pm))));
        for (ActivityInfo ai : resto) gApps.addView(baldosaApp(pm, ai, conBanner.contains(ai.packageName)));

        View restaurar = paqueteFoco != null ? buscarPorEtiqueta(paqueteFoco) : null;
        if (restaurar != null) restaurar.requestFocus();
        else if (gFavoritas.getChildCount() > 0) gFavoritas.getChildAt(0).requestFocus();
    }

    private View buscarPorEtiqueta(String tag) {
        for (ViewGroup g : new ViewGroup[]{gFavoritas, gApps}) {
            for (int i = 0; i < g.getChildCount(); i++) {
                if (tag.equals(g.getChildAt(i).getTag())) return g.getChildAt(i);
            }
        }
        return null;
    }

    private View baldosaApp(PackageManager pm, ActivityInfo ai, boolean leanback) {
        Drawable banner = leanback ? ai.loadBanner(pm) : null;
        if (banner == null && leanback) banner = ai.applicationInfo.loadBanner(pm);
        boolean esBanner = banner != null;
        Drawable img = esBanner ? banner : ai.loadIcon(pm);
        ComponentName cn = new ComponentName(ai.packageName, ai.name);
        Intent abrir = new Intent(Intent.ACTION_MAIN)
                .addCategory(leanback ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER)
                .setComponent(cn)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        View v = baldosa(ai.loadLabel(pm), img, esBanner, x -> abrir(abrir));
        v.setTag(ai.packageName);
        return v;
    }

    private View utilidad(String nombre, String tag, View.OnClickListener accion) {
        View v = baldosa(nombre, getDrawable(R.drawable.icono), false, accion);
        v.setTag(tag);
        return v;
    }

    static String launcherOriginal(PackageManager pm) {
        for (String p : LAUNCHERS_ORIGINALES) {
            try {
                pm.getPackageInfo(p, 0);
                return p;
            } catch (PackageManager.NameNotFoundException ignorado) {
                // siguiente
            }
        }
        return null;
    }

    private void abrir(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Registro.error(this, "No se pudo abrir " + i, e);
            Toast.makeText(this, "No se pudo abrir", Toast.LENGTH_SHORT).show();
        }
    }

    /** Arranca el protector de pantalla ya mismo (Somnambulator de AOSP) o abre sus ajustes. */
    private void iniciarProtector() {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN)
                    .setClassName("com.android.systemui", "com.android.systemui.Somnambulator")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Registro.error(this, "Somnambulator no disponible; abro ajustes del protector", e);
            abrir(new Intent(Settings.ACTION_DREAM_SETTINGS));
        }
    }

    private void registrarPaquetes() {
        receptorPaquetes = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { cargarApps(); }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(receptorPaquetes, f);
    }
}
