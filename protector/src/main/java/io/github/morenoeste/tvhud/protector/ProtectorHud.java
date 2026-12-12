package io.github.morenoeste.tvhud.protector;

import android.service.dreams.DreamService;
import android.view.KeyEvent;

import io.github.morenoeste.tvhud.comun.Registro;

/**
 * Protector de pantalla (DreamService) con clima, notas y portadas de cómic.
 * Interactivo: ←/→ y ⏮/⏭ pasan portadas, OK o ⏯ pausa/continúa; cualquier otra tecla lo cierra.
 */
public class ProtectorHud extends DreamService {
    private VistaProtector vista;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        Registro.instalarCapturador(this);
        setInteractive(true);
        setFullscreen(true);
        setScreenBright(true);
        vista = new VistaProtector(this);
        setContentView(vista);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (vista != null && Controles.esControl(e.getKeyCode())) {
            // Solo la primera pulsación cuenta; el soltar y la repetición se consumen.
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) Controles.manejar(vista, e.getKeyCode());
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_UP) finish();
        return true;
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        if (vista != null) vista.iniciar();
    }

    @Override
    public void onDreamingStopped() {
        if (vista != null) vista.detener();
        super.onDreamingStopped();
    }
}
