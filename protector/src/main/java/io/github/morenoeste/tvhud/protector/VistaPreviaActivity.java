package io.github.morenoeste.tvhud.protector;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;

import io.github.morenoeste.tvhud.comun.Registro;
import io.github.morenoeste.tvhud.comun.Tema;

/** Muestra el protector como app: ←/→ páginas, ↑/↓ tema, cualquier otra tecla sale. */
public class VistaPreviaActivity extends Activity {
    private VistaProtector vista;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Registro.instalarCapturador(this);
        vista = new VistaProtector(this);
        setContentView(vista);
    }

    @Override protected void onResume() { super.onResume(); vista.iniciar(); }

    @Override protected void onPause() { vista.detener(); super.onPause(); }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) { vista.siguientePagina(); return true; }
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) { vista.paginaAnterior(); return true; }
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            Tema.guardar(this, Tema.cargar(this).siguiente()); // cambia el tema y redibuja
            recreate();
            return true;
        }
        finish();
        return true;
    }
}
