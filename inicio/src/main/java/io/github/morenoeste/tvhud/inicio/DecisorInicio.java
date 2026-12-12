package io.github.morenoeste.tvhud.inicio;

import java.util.Set;

/** Lógica pura de la opción B: ¿hay que poner Inicio HUD encima de lo que acaba de aparecer? */
final class DecisorInicio {
    private DecisorInicio() {}

    /** Tras abrir "Inicio original" desde el HUD, se respeta el inicio de Google TV este tiempo. */
    static final long GRACIA_ORIGINAL_MS = 30 * 60_000L;
    /** Evita lanzar el HUD dos veces seguidas por eventos repetidos. */
    static final long ANTIRREBOTE_MS = 1_500L;

    /**
     * @param paquete      paquete de la ventana que pasó a primer plano
     * @param inicios      paquetes con actividad HOME en el TV (sin contar Inicio HUD)
     * @param propio       paquete de Inicio HUD
     * @param originalHasta hasta cuándo se permite el inicio original (0 = nunca)
     * @param ultimoLanzamiento cuándo se lanzó el HUD por última vez
     */
    static boolean abrirHud(String paquete, Set<String> inicios, String propio,
                            long originalHasta, long ultimoLanzamiento, long ahora) {
        if (paquete == null || paquete.equals(propio)) return false;
        if (!inicios.contains(paquete)) return false;
        if (ahora < originalHasta) return false;
        return ahora - ultimoLanzamiento >= ANTIRREBOTE_MS;
    }
}
