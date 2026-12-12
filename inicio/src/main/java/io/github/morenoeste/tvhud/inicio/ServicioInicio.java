package io.github.morenoeste.tvhud.inicio;

import android.accessibilityservice.AccessibilityService;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashSet;
import java.util.Set;

import io.github.morenoeste.tvhud.comun.Registro;

/**
 * Opción B de instalación: sin desactivar el inicio de Google TV, el botón Inicio del control abre
 * Inicio HUD. Tres caminos: al activarse, si lo último al frente era el inicio de fábrica, abre el
 * HUD; cuando el inicio de fábrica pasa a primer plano (botón Inicio desde cualquier app), abre el
 * HUD encima; y la tecla Inicio, si el sistema la pasa a los servicios de accesibilidad (el
 * emulador de Android TV 11 no la pasa).
 * No lee el contenido de la pantalla: solo el nombre del paquete que pasa a primer plano.
 * Se activa con adb (scripts/instalar) y se quita con scripts/restaurar.
 */
public class ServicioInicio extends AccessibilityService {

    static final String PREFS = "servicio_inicio";
    static final String ORIGINAL_HASTA = "original_hasta";

    private final Set<String> inicios = new HashSet<>();
    private long ultimoLanzamiento = 0;
    private String ultimoPaquete = null;
    private final Handler h = new Handler(Looper.getMainLooper());
    /** Si un evento cayó dentro del antirrebote (Inicio pulsado dos veces seguidas), se revisa al terminar. */
    private final Runnable revisar = () -> evaluar("revisión tras pulsación rápida");

    private final BroadcastReceiver cambiosApps = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { cargarInicios(); }
    };

    /** Llamado por "Inicio original" en el HUD: deja usar el inicio de Google TV un rato. */
    static void permitirOriginal(Context c) {
        c.getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putLong(ORIGINAL_HASTA, System.currentTimeMillis() + DecisorInicio.GRACIA_ORIGINAL_MS).apply();
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        cargarInicios();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(cambiosApps, f);
        Registro.info(this, "Servicio del botón Inicio activo; inicios vigilados: " + inicios);
        // Si el inicio de fábrica ya estaba al frente al activarse (justo tras instalar o al
        // encender el TV), no habrá cambio de ventana que avisar: se abre el HUD ya.
        String frente = ultimoAlFrente();
        if (frente == null || inicios.contains(frente)) abrirHud("al activarse (al frente: " + frente + ")");
    }

    private void cargarInicios() {
        inicios.clear();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo ri : getPackageManager().queryIntentActivities(home, PackageManager.MATCH_ALL)) {
            String p = ri.activityInfo.packageName;
            // "android" es el selector del sistema y "com.android.settings" el FallbackHome del arranque.
            // Prioridad negativa = FallbackHome de Ajustes (solo en el arranque): abrir Ajustes no debe tapar nada.
            if (ri.priority < 0 || p.equals(getPackageName()) || p.equals("android")) continue;
            inicios.add(p);
        }
    }

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        if (e.getKeyCode() != KeyEvent.KEYCODE_HOME) return false;
        if (e.getAction() == KeyEvent.ACTION_UP) {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(ORIGINAL_HASTA).apply();
            abrirHud("tecla Inicio");
        }
        return true; // la tecla Inicio la maneja el HUD
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) return;
        ultimoPaquete = e.getPackageName().toString();
        evaluar("apareció " + ultimoPaquete);
    }

    private void evaluar(String motivo) {
        h.removeCallbacks(revisar);
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        long hasta = sp.getLong(ORIGINAL_HASTA, 0);
        long t = ahora();
        if (DecisorInicio.abrirHud(ultimoPaquete, inicios, getPackageName(), hasta, ultimoLanzamiento, t)) {
            abrirHud(motivo);
        } else if (ultimoPaquete != null && inicios.contains(ultimoPaquete) && t >= hasta) {
            // Solo lo frenó el antirrebote: se vuelve a mirar cuando termine.
            h.postDelayed(revisar, DecisorInicio.ANTIRREBOTE_MS - (t - ultimoLanzamiento) + 50);
        }
    }

    /** Paquete que pasó al frente por última vez (permiso de uso, ya concedido por instalar), o null. */
    private String ultimoAlFrente() {
        try {
            UsageStatsManager um = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
            long t = ahora();
            UsageEvents ev = um.queryEvents(t - 6 * 3_600_000L, t);
            UsageEvents.Event e = new UsageEvents.Event();
            String ultimo = null;
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) ultimo = e.getPackageName();
            }
            return ultimo;
        } catch (Exception ex) {
            return null;
        }
    }

    private long ahora() { return System.currentTimeMillis(); }

    private void abrirHud(String motivo) {
        ultimoLanzamiento = ahora();
        ultimoPaquete = getPackageName(); // el HUD pasa al frente
        try {
            Intent i = new Intent(this, InicioActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
            Registro.info(this, "Botón Inicio → Inicio HUD (" + motivo + ")");
        } catch (Exception ex) {
            Registro.error(this, "No se pudo abrir Inicio HUD desde el servicio", ex);
        }
    }

    @Override public void onInterrupt() { }

    @Override
    public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        try { unregisterReceiver(cambiosApps); } catch (Exception ignorado) { }
        super.onDestroy();
    }
}
