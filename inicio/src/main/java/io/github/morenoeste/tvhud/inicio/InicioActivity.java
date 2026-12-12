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
import android.media.session.MediaSessionManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.morenoeste.tvhud.comun.Clima;
import io.github.morenoeste.tvhud.comun.FondoClimaView;
import io.github.morenoeste.tvhud.comun.Hud;
import io.github.morenoeste.tvhud.comun.Notas;
import io.github.morenoeste.tvhud.comun.ReceptorTema;
import io.github.morenoeste.tvhud.comun.Registro;
import io.github.morenoeste.tvhud.comun.Tema;

/**
 * Pantalla de inicio HUD: hora, clima de La Ceja de fondo, "Continuar viendo", favoritas,
 * apps, notas y selector de tema. Para ahorrar CPU el fondo se anima solo mientras se usa el
 * control; tras {@link #REPOSO_MS} sin teclas queda estático.
 */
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
            "com.wbd.stream", "com.hbo.hbonow",
            "com.spotify.tv.android",
            "com.amazon.amazonvideo.livingroom",
            "com.apple.atve.androidtv.appletv",
            "com.google.android.youtube.tvmusic",
            "com.plexapp.android",
            "org.videolan.vlc",
    };

    static final long REPOSO_MS = 45_000;
    static final int FPS_ACTIVO = 20;
    private static final long CADA_CLIMA = 15 * 60_000;
    private static final long CADA_NOTA = 12_000;
    private static final long CADA_CONTINUAR = 5 * 60_000;

    private final Handler h = new Handler(Looper.getMainLooper());
    private FondoClimaView fondo;
    private ScrollView scroll;
    private TextView tHora, tFecha, tSaludo, tTemp, tDesc, tResumen, tNota, tAvisoContinuar;
    private LinearLayout gContinuar; // cinta horizontal dentro de un HorizontalScrollView
    private GridLayout gFavoritas, gApps;
    private List<String> notas = new ArrayList<>();
    private int indiceNota = 0;
    private BroadcastReceiver receptorPaquetes;
    private MediaSessionManager.OnActiveSessionsChangedListener oyenteSesiones;
    private final Map<String, ActivityInfo> lanzables = new LinkedHashMap<>();
    private final Set<String> conBanner = new HashSet<>();
    private long ultimaTecla = 0;
    private volatile int generacionContinuar = 0;

    private final Runnable relojTic = new Runnable() {
        @Override public void run() { pintarReloj(); h.postDelayed(this, Hud.hastaProximoMinuto()); }
    };
    private final Runnable climaTic = new Runnable() {
        @Override public void run() { pedirClima(); h.postDelayed(this, CADA_CLIMA); }
    };
    private final Runnable notaTic = new Runnable() {
        @Override public void run() { siguienteNota(); h.postDelayed(this, CADA_NOTA); }
    };
    private final Runnable continuarTic = new Runnable() {
        @Override public void run() { cargarContinuar(); h.postDelayed(this, CADA_CONTINUAR); }
    };
    private final Runnable reposo = () -> fondo.setFps(0);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Registro.instalarCapturador(this);
        Tema.cargar(this);
        aplicarTemaDeIntent(getIntent());
        setContentView(construir());
        pintarClima(Clima.guardado(this));
        registrarPaquetes();
        Registro.info(this, "Inicio HUD abierto (tema " + Tema.actual().clave + ")");
    }

    @Override
    protected void onResume() {
        super.onResume();
        cargarApps();
        notas = Notas.leer(this);
        indiceNota = -1;
        h.post(relojTic);
        h.post(notaTic);
        h.post(continuarTic);
        // Clima: solo si el dato guardado tiene más de 10 minutos.
        long edad = System.currentTimeMillis() - Clima.guardado(this).hora;
        h.postDelayed(climaTic, edad > 10 * 60_000 ? 0 : CADA_CLIMA - Math.max(0, edad));
        fondo.setAnimar(true);
        actividad();
        escucharSesiones(true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacksAndMessages(null);
        fondo.setAnimar(false);
        escucharSesiones(false);
    }

    @Override
    protected void onDestroy() {
        if (receptorPaquetes != null) unregisterReceiver(receptorPaquetes);
        super.onDestroy();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        actividad();
        return super.dispatchKeyEvent(event);
    }

    /** Hubo uso del control: animar el fondo y programar el reposo. */
    private void actividad() {
        ultimaTecla = SystemClock.uptimeMillis();
        fondo.setFps(FPS_ACTIVO);
        h.removeCallbacks(reposo);
        h.postDelayed(reposo, REPOSO_MS);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // Atrás en el inicio no debe cerrar el inicio: vuelve al principio.
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            enfocarPrimero();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (aplicarTemaDeIntent(intent)) {
            recreate();
            return;
        }
        enfocarPrimero(); // al pulsar Inicio estando ya aquí
    }

    /** Permite fijar el tema desde adb: am start -n …/.InicioActivity --es tema rojo_comic */
    private boolean aplicarTemaDeIntent(Intent i) {
        String clave = i != null ? i.getStringExtra("tema") : null;
        if (clave == null || clave.equals(Tema.actual().clave)) return false;
        Tema t = Tema.desdeClave(clave);
        Tema.guardar(this, t);
        ReceptorTema.difundir(this, t);
        return true;
    }

    private void enfocarPrimero() {
        for (ViewGroup g : new ViewGroup[]{gContinuar, gFavoritas}) {
            if (g != null && g.getChildCount() > 0) {
                g.getChildAt(0).requestFocus();
                return;
            }
        }
    }

    // ---------------------------------------------------------------- interfaz

    private View construir() {
        Tema t = Tema.actual();
        FrameLayout raiz = new FrameLayout(this);
        fondo = new FondoClimaView(this);
        raiz.addView(fondo, new FrameLayout.LayoutParams(-1, -1));

        int m = Hud.dp(this, 36);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(m, Hud.dp(this, 20), m, Hud.dp(this, 18));
        raiz.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // Cabecera: reloj a la izquierda, clima a la derecha.
        LinearLayout cab = new LinearLayout(this);
        cab.setOrientation(LinearLayout.HORIZONTAL);
        cab.setGravity(Gravity.CENTER_VERTICAL);
        col.addView(cab, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout reloj = new LinearLayout(this);
        reloj.setOrientation(LinearLayout.VERTICAL);
        tHora = Hud.texto(this, 56, t.texto, true);
        tFecha = Hud.texto(this, 19, t.texto, false);
        tSaludo = Hud.texto(this, 15, t.acento, false);
        reloj.addView(tHora);
        reloj.addView(tFecha);
        reloj.addView(tSaludo);
        cab.addView(reloj, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout clima = new LinearLayout(this);
        clima.setOrientation(LinearLayout.VERTICAL);
        clima.setGravity(Gravity.END);
        clima.setBackground(Hud.panel(this));
        int p = Hud.dp(this, 14);
        clima.setPadding(p + p, p, p + p, p);
        TextView lugar = Hud.texto(this, 13, t.acento, true);
        lugar.setText(Clima.LUGAR.toUpperCase(Hud.ES) + " · ANTIOQUIA");
        lugar.setLetterSpacing(0.15f);
        tTemp = Hud.texto(this, 42, t.texto, true);
        tDesc = Hud.texto(this, 17, t.texto, false);
        tResumen = Hud.texto(this, 13, t.textoSuave, false);
        clima.addView(lugar);
        clima.addView(tTemp);
        clima.addView(tDesc);
        clima.addView(tResumen);
        cab.addView(clima, new LinearLayout.LayoutParams(-2, -2));

        // Cuerpo desplazable: continuar viendo, favoritas y apps.
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setSmoothScrollingEnabled(true);
        LinearLayout cuerpo = new LinearLayout(this);
        cuerpo.setOrientation(LinearLayout.VERTICAL);
        int margenFoco = Hud.dp(this, 10); // que la baldosa ampliada no se recorte
        cuerpo.setPadding(margenFoco, Hud.dp(this, 4), margenFoco, Hud.dp(this, 12));
        cuerpo.setClipChildren(false);
        cuerpo.setClipToPadding(false);
        scroll.addView(cuerpo);
        LinearLayout.LayoutParams lpScroll = new LinearLayout.LayoutParams(-1, 0, 1f);
        lpScroll.topMargin = Hud.dp(this, 6);
        col.addView(scroll, lpScroll);

        cuerpo.addView(titulo("CONTINUAR VIENDO"));
        // Cinta lateral (como la del TV): caben hasta 10 tarjetas y se desplaza con ← →.
        HorizontalScrollView cinta = new HorizontalScrollView(this);
        cinta.setHorizontalScrollBarEnabled(false);
        cinta.setClipChildren(false);
        cinta.setClipToPadding(false);
        cinta.setSmoothScrollingEnabled(true);
        cinta.setFadingEdgeLength(Hud.dp(this, 36));
        cinta.setHorizontalFadingEdgeEnabled(true);
        gContinuar = new LinearLayout(this);
        gContinuar.setOrientation(LinearLayout.HORIZONTAL);
        gContinuar.setClipChildren(false);
        gContinuar.setClipToPadding(false);
        int margenCinta = Hud.dp(this, 8); // que la tarjeta ampliada no se recorte en los extremos
        gContinuar.setPadding(margenCinta, 0, margenCinta, 0);
        cinta.addView(gContinuar);
        cuerpo.addView(cinta, new LinearLayout.LayoutParams(-1, -2));
        tAvisoContinuar = Hud.texto(this, 13, t.textoSuave, false);
        tAvisoContinuar.setPadding(Hud.dp(this, 6), 0, 0, 0);
        tAvisoContinuar.setVisibility(View.GONE);
        cuerpo.addView(tAvisoContinuar);
        cuerpo.addView(titulo("FAVORITAS"));
        gFavoritas = rejilla(6);
        cuerpo.addView(gFavoritas);
        cuerpo.addView(titulo("APLICACIONES"));
        gApps = rejilla(6);
        cuerpo.addView(gApps);

        // Pie: notas rotativas.
        LinearLayout pie = new LinearLayout(this);
        pie.setOrientation(LinearLayout.HORIZONTAL);
        pie.setGravity(Gravity.CENTER_VERTICAL);
        pie.setBackground(Hud.panel(this));
        pie.setPadding(p, Hud.dp(this, 9), p, Hud.dp(this, 9));
        TextView etiqueta = Hud.texto(this, 13, t.acento, true);
        etiqueta.setText("NOTAS  ");
        etiqueta.setLetterSpacing(0.15f);
        tNota = Hud.texto(this, 16, t.texto, false);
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
        TextView t = Hud.texto(this, 13, Tema.actual().acento, true);
        t.setText(s);
        t.setLetterSpacing(0.2f);
        t.setPadding(Hud.dp(this, 4), Hud.dp(this, 12), 0, Hud.dp(this, 4));
        return t;
    }

    private GridLayout rejilla(int columnas) {
        GridLayout g = new GridLayout(this);
        g.setColumnCount(columnas);
        g.setUseDefaultMargins(false);
        g.setClipChildren(false);
        g.setClipToPadding(false);
        return g;
    }

    private View baldosa(CharSequence nombre, CharSequence detalle, Drawable imagen, boolean esBanner,
                         int anchoDp, View.OnClickListener accion) {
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
        int alto = detalle != null ? Hud.dp(this, 58) : (esBanner ? Hud.dp(this, 66) : Hud.dp(this, 50));
        b.addView(iv, new LinearLayout.LayoutParams(esBanner ? -1 : alto, alto));

        TextView t = Hud.texto(this, 12, Tema.actual().texto, detalle != null);
        t.setTextColor(Hud.colorTextoBaldosa());
        t.setDuplicateParentStateEnabled(true);
        if (Tema.actual().comic) t.setShadowLayer(0, 0, 0, 0);
        t.setText(nombre);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Hud.dp(this, 3), 0, 0);
        b.addView(t, new LinearLayout.LayoutParams(-1, -2));
        if (detalle != null) {
            TextView d = Hud.texto(this, 11, Tema.actual().textoSuave, false);
            d.setTextColor(Hud.colorTextoBaldosa());
            d.setDuplicateParentStateEnabled(true);
            if (Tema.actual().comic) d.setShadowLayer(0, 0, 0, 0);
            d.setAlpha(0.85f);
            d.setText(detalle);
            d.setSingleLine(true);
            d.setEllipsize(TextUtils.TruncateAt.END);
            d.setGravity(Gravity.CENTER);
            b.addView(d, new LinearLayout.LayoutParams(-1, -2));
        }

        b.setOnClickListener(accion);
        b.setOnFocusChangeListener((v, foco) -> {
            v.animate().scaleX(foco ? 1.07f : 1f).scaleY(foco ? 1.07f : 1f).setDuration(130).start();
            v.setElevation(foco ? Hud.dp(this, 8) : 0);
            v.setZ(foco ? 1 : 0);
            // En las dos primeras filas, mostrar desde arriba (que no se oculte "Continuar viendo").
            if (foco && scroll != null && (v.getParent() == gContinuar || v.getParent() == gFavoritas)) {
                scroll.smoothScrollTo(0, 0);
            }
        });

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = Hud.dp(this, anchoDp);
        lp.height = detalle != null ? Hud.dp(this, 112) : Hud.dp(this, 100);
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
        tNota.setText(notas.get(indiceNota));
        if (fondo.getFps() > 0) { // transición solo con uso; en reposo, cambio directo (1 cuadro)
            tNota.setAlpha(0f);
            tNota.animate().alpha(1f).setDuration(400).start();
        }
    }

    private void cargarApps() {
        PackageManager pm = getPackageManager();
        lanzables.clear();
        conBanner.clear();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                ActivityInfo ai = ri.activityInfo;
                if (ai.packageName.equals(getPackageName())) continue;
                if (!lanzables.containsKey(ai.packageName)) {
                    lanzables.put(ai.packageName, ai);
                    if (cat.equals(Intent.CATEGORY_LEANBACK_LAUNCHER)) conBanner.add(ai.packageName);
                }
            }
        }

        View foco = getCurrentFocus();
        Object tagFoco = foco != null ? foco.getTag() : null;

        gFavoritas.removeAllViews();
        gApps.removeAllViews();

        for (String paq : FAVORITAS) {
            ActivityInfo ai = lanzables.get(paq);
            if (ai != null) gFavoritas.addView(baldosaApp(pm, ai));
        }
        Tema t = Tema.actual();
        gFavoritas.addView(utilidad("Tema: " + t.nombre, "tema", v -> cambiarTema()));
        gFavoritas.addView(utilidad("Protector ahora", PAQ_PROTECTOR, v -> iniciarProtector()));
        gFavoritas.addView(utilidad("Ajustes", "ajustes", v -> abrir(new Intent(Settings.ACTION_SETTINGS))));
        String original = launcherOriginal(pm);
        if (original != null) {
            gFavoritas.addView(utilidad("Inicio original", "original", v -> {
                Intent i = pm.getLaunchIntentForPackage(original);
                if (i == null) i = pm.getLeanbackLaunchIntentForPackage(original);
                if (i == null) i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(original);
                ServicioInicio.permitirOriginal(this); // opción B: que el servicio no lo tape enseguida
                abrir(i);
            }));
        }

        List<ActivityInfo> resto = new ArrayList<>();
        Set<String> fav = new HashSet<>(Arrays.asList(FAVORITAS));
        for (ActivityInfo ai : lanzables.values()) if (!fav.contains(ai.packageName)) resto.add(ai);
        Collator col = Collator.getInstance(Hud.ES);
        Map<ActivityInfo, String> etiquetas = new HashMap<>();
        for (ActivityInfo ai : resto) etiquetas.put(ai, String.valueOf(ai.loadLabel(pm)));
        resto.sort((a, b) -> col.compare(etiquetas.get(a), etiquetas.get(b)));
        for (ActivityInfo ai : resto) gApps.addView(baldosaApp(pm, ai));

        View restaurar = tagFoco != null ? buscarPorEtiqueta(tagFoco) : null;
        if (restaurar != null) restaurar.requestFocus();
        else enfocarPrimero();
    }

    private View buscarPorEtiqueta(Object tag) {
        for (ViewGroup g : new ViewGroup[]{gContinuar, gFavoritas, gApps}) {
            for (int i = 0; i < g.getChildCount(); i++) {
                if (tag.equals(g.getChildAt(i).getTag())) return g.getChildAt(i);
            }
        }
        return null;
    }

    private Drawable imagenApp(PackageManager pm, ActivityInfo ai, boolean[] esBanner) {
        Drawable banner = null;
        if (conBanner.contains(ai.packageName)) {
            banner = ai.loadBanner(pm);
            if (banner == null) banner = ai.applicationInfo.loadBanner(pm);
        }
        esBanner[0] = banner != null;
        return banner != null ? banner : ai.loadIcon(pm);
    }

    private Intent intentApp(ActivityInfo ai) {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .addCategory(conBanner.contains(ai.packageName) ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(ai.packageName, ai.name))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        if (PAQ_QUEVER.equals(ai.packageName)) i.putExtra("tema", Tema.actual().clave);
        return i;
    }

    private View baldosaApp(PackageManager pm, ActivityInfo ai) {
        boolean[] esBanner = new boolean[1];
        Drawable img = imagenApp(pm, ai, esBanner);
        Intent abrir = intentApp(ai);
        View v = baldosa(ai.loadLabel(pm), null, img, esBanner[0], 132, x -> abrir(abrir));
        v.setTag(ai.packageName);
        return v;
    }

    private View utilidad(String nombre, String tag, View.OnClickListener accion) {
        View v = baldosa(nombre, null, getDrawable(R.drawable.icono), false, 132, accion);
        v.setTag(tag);
        return v;
    }

    private void cambiarTema() {
        Tema nuevo = Tema.actual().siguiente();
        Tema.guardar(this, nuevo);
        ReceptorTema.difundir(this, nuevo);
        Registro.info(this, "Tema cambiado a " + nuevo.clave);
        recreate();
    }

    // ------------------------------------------------------- continuar viendo

    private void cargarContinuar() {
        final int gen = ++generacionContinuar;
        final Set<String> paquetes = new HashSet<>(lanzables.keySet());
        final Context app = getApplicationContext();
        new Thread(() -> {
            ContinuarViendo.Estado est = ContinuarViendo.estado(app);
            List<ContinuarViendo.Entrada> lista = ContinuarViendo.leer(app, paquetes,
                    ContinuarViendo.excluidosPorDefecto(getPackageName()), est);
            h.post(() -> {
                if (gen == generacionContinuar && !isFinishing()) pintarContinuar(lista, est);
            });
        }, "continuar").start();
    }

    private void pintarContinuar(List<ContinuarViendo.Entrada> lista, ContinuarViendo.Estado est) {
        View foco = getCurrentFocus();
        boolean focoAqui = foco != null && foco.getParent() == gContinuar;
        int indiceFoco = focoAqui ? gContinuar.indexOfChild(foco) : -1;
        gContinuar.removeAllViews();
        PackageManager pm = getPackageManager();
        for (ContinuarViendo.Entrada e : lista) {
            ActivityInfo ai = lanzables.get(e.paquete);
            if (ai == null) continue;
            boolean[] esBanner = new boolean[1];
            Drawable img = imagenApp(pm, ai, esBanner);
            String nombreApp = String.valueOf(ai.loadLabel(pm));
            String titulo = e.titulo != null ? e.titulo : nombreApp;
            String detalle = e.titulo != null ? nombreApp + (e.subtitulo != null ? " · " + e.subtitulo : "")
                    : "Abrir donde quedaste";
            View v = baldosa(titulo, detalle, img, esBanner[0], 162, x -> abrirEntrada(e, ai));
            v.setTag("continuar:" + e.paquete);
            gContinuar.addView(v);
        }
        android.util.Log.i("TV-HUD", "Continuar viendo: " + gContinuar.getChildCount() + " tarjetas");
        List<String> faltan = new ArrayList<>();
        if (!est.usoPermitido) faltan.add("acceso al uso");
        if (!est.mediosPermitidos) faltan.add("acceso a notificaciones (multimedia)");
        if (gContinuar.getChildCount() == 0 || !faltan.isEmpty()) {
            tAvisoContinuar.setVisibility(View.VISIBLE);
            tAvisoContinuar.setText(faltan.isEmpty()
                    ? "Aquí aparecerán las últimas apps y lo que estés reproduciendo."
                    : "Falta permiso de " + TextUtils.join(" y ", faltan) + ": corre scripts/instalar desde el PC.");
        } else {
            tAvisoContinuar.setVisibility(View.GONE);
        }
        if (focoAqui && gContinuar.getChildCount() > 0) {
            gContinuar.getChildAt(Math.min(indiceFoco, gContinuar.getChildCount() - 1)).requestFocus();
        } else if (getCurrentFocus() == null) {
            enfocarPrimero();
        }
    }

    private void abrirEntrada(ContinuarViendo.Entrada e, ActivityInfo ai) {
        try {
            if (e.pendiente != null) {
                e.pendiente.send();
                return;
            }
        } catch (Exception ex) {
            Registro.error(this, "No se pudo abrir la sesión de " + e.paquete, ex);
        }
        if (e.intent != null) {
            try {
                startActivity(new Intent(e.intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (Exception ex) {
                Registro.error(this, "No se pudo abrir el programa de " + e.paquete, ex);
            }
        }
        abrir(intentApp(ai));
    }

    private void escucharSesiones(boolean activar) {
        try {
            MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (activar && oyenteSesiones == null) {
                oyenteSesiones = controles -> {
                    h.removeCallbacks(continuarTic);
                    h.postDelayed(continuarTic, 1500);
                };
                msm.addOnActiveSessionsChangedListener(oyenteSesiones, new ComponentName(this, OyenteMedios.class), h);
            } else if (!activar && oyenteSesiones != null) {
                msm.removeOnActiveSessionsChangedListener(oyenteSesiones);
                oyenteSesiones = null;
            }
        } catch (SecurityException se) {
            oyenteSesiones = null; // sin permiso: se refresca por tiempo
        } catch (Exception ex) {
            oyenteSesiones = null;
            Registro.error(this, "Escucha de sesiones multimedia", ex);
        }
    }

    // ---------------------------------------------------------------- utilidades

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
            @Override public void onReceive(Context c, Intent i) {
                // Varias apps pueden actualizarse seguidas: recarga una sola vez.
                h.removeCallbacks(recargar);
                h.postDelayed(recargar, 1500);
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(receptorPaquetes, f);
    }

    private final Runnable recargar = this::cargarApps;
}
