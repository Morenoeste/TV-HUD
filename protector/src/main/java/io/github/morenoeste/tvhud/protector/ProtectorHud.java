package io.github.morenoeste.tvhud.protector;

import android.service.dreams.DreamService;

import io.github.morenoeste.tvhud.comun.Registro;

/** Protector de pantalla (DreamService) con clima, notas y páginas de cómic. */
public class ProtectorHud extends DreamService {
    private VistaProtector vista;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        Registro.instalarCapturador(this);
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(true);
        vista = new VistaProtector(this);
        setContentView(vista);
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
