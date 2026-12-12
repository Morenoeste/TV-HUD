package io.github.morenoeste.tvhud.protector;

import android.view.KeyEvent;

/** Teclas del control remoto para pasar portadas: igual en la vista previa y en el protector real. */
final class Controles {
    private Controles() {}

    /** ¿La tecla es de portadas (no cierra el protector)? */
    static boolean esControl(int tecla) {
        switch (tecla) {
            case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_MEDIA_NEXT: case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_MEDIA_PREVIOUS: case KeyEvent.KEYCODE_MEDIA_REWIND:
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE:
                return true;
            default:
                return false;
        }
    }

    /** @return true si la tecla manejó las portadas; false si debe cerrar el protector. */
    static boolean manejar(VistaProtector v, int tecla) {
        switch (tecla) {
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                v.siguientePagina();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                v.paginaAnterior();
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                if (tecla == KeyEvent.KEYCODE_MEDIA_PLAY && !v.estaPausado()) return true;
                if (tecla == KeyEvent.KEYCODE_MEDIA_PAUSE && v.estaPausado()) return true;
                v.alternarPausa();
                return true;
            default:
                return false;
        }
    }
}
