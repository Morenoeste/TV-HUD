package io.github.morenoeste.tvhud.inicio;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashSet;
import java.util.Set;

import io.github.morenoeste.tvhud.comun.Registro;

/**
 * Opción B de instalación: sin desactivar el inicio de Google TV, el botón Inicio del control abre
 * Inicio HUD. Dos caminos: la tecla Inicio (si el sistema la pasa a los servicios de accesibilidad)
 * y, si no, cuando el inicio de fábrica aparece en pantalla se abre el HUD encima.
 * No lee el contenido de la pantalla: solo el nombre del paquete que pasa a primer plano.
 * Se activa con adb (scripts/instalar) y se quita con scripts/restaurar.
 */
public class ServicioInicio extends AccessibilityService {

    static final String PREFS = "servicio_inicio";
    static final String ORIGINAL_HASTA = "original_hasta";

    private final Set<String> inicios = new HashSet<>();
    private long ultimoLanzamiento = 0;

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
    }

    private void cargarInicios() {
        inicios.clear();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo ri : getPackageManager().queryIntentActivities(home, PackageManager.MATCH_ALL)) {
            String p = ri.activityInfo.packageName;
            // "android" es el selector del sistema y "com.android.settings" el FallbackHome del arranque.
            if (!p.equals(getPackageName()) && !p.equals("android") && !p.equals("com.android.settings")) inicios.add(p);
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
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (DecisorInicio.abrirHud(e.getPackageName().toString(), inicios, getPackageName(),
                sp.getLong(ORIGINAL_HASTA, 0), ultimoLanzamiento, ahora())) {
            abrirHud("apareció " + e.getPackageName());
        }
    }

    private long ahora() { return System.currentTimeMillis(); }

    private void abrirHud(String motivo) {
        ultimoLanzamiento = ahora();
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
        try { unregisterReceiver(cambiosApps); } catch (Exception ignorado) { }
        super.onDestroy();
    }
}
