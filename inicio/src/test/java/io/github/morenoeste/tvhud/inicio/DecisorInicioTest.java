package io.github.morenoeste.tvhud.inicio;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class DecisorInicioTest {
    private static final String PROPIO = "io.github.morenoeste.tvhud.inicio";
    private static final Set<String> INICIOS = new HashSet<>(Arrays.asList(
            "com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith"));

    @Test public void tapaElInicioDeFabrica() {
        assertTrue(DecisorInicio.abrirHud("com.google.android.apps.tv.launcherx", INICIOS, PROPIO, 0, 0, 100_000));
        assertTrue(DecisorInicio.abrirHud("com.google.android.tungsten.setupwraith", INICIOS, PROPIO, 0, 0, 100_000));
    }

    @Test public void noTocaOtrasApps() {
        assertFalse(DecisorInicio.abrirHud("com.netflix.ninja", INICIOS, PROPIO, 0, 0, 100_000));
        assertFalse(DecisorInicio.abrirHud(PROPIO, INICIOS, PROPIO, 0, 0, 100_000));
        assertFalse(DecisorInicio.abrirHud(null, INICIOS, PROPIO, 0, 0, 100_000));
    }

    @Test public void respetaInicioOriginalElegidoDesdeElHud() {
        assertFalse(DecisorInicio.abrirHud("com.google.android.apps.tv.launcherx", INICIOS, PROPIO, 200_000, 0, 100_000));
        assertTrue(DecisorInicio.abrirHud("com.google.android.apps.tv.launcherx", INICIOS, PROPIO, 50_000, 0, 100_000));
    }

    @Test public void antirrebote() {
        assertFalse(DecisorInicio.abrirHud("com.google.android.apps.tv.launcherx", INICIOS, PROPIO, 0, 99_000, 100_000));
        assertTrue(DecisorInicio.abrirHud("com.google.android.apps.tv.launcherx", INICIOS, PROPIO, 0, 98_000, 100_000));
    }
}
