package io.github.morenoeste.tvhud.inicio;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

import io.github.morenoeste.tvhud.inicio.ContinuarViendo.Entrada;
import io.github.morenoeste.tvhud.inicio.ContinuarViendo.Origen;

public class ContinuarViendoTest {

    private static Entrada e(String p, String t, long cuando, Origen o) { return new Entrada(p, t, null, cuando, o); }

    private static List<String> paquetes(List<Entrada> l) {
        List<String> r = new ArrayList<>();
        for (Entrada x : l) r.add(x.paquete);
        return r;
    }

    @Test public void maximoCincoMasRecientesPrimero() {
        List<Entrada> rec = new ArrayList<>();
        String[] apps = {"netflix", "youtube", "max", "disney", "spotify", "prime", "plex"};
        for (int i = 0; i < apps.length; i++) rec.add(e(apps[i], null, 1000 + i, Origen.RECIENTE));
        List<Entrada> r = ContinuarViendo.combinar(null, null, rec, null, 5);
        assertEquals(Arrays.asList("plex", "prime", "spotify", "disney", "max"), paquetes(r));
    }

    @Test public void cintaAdmiteHastaDiez() {
        List<Entrada> rec = new ArrayList<>();
        for (int i = 0; i < 14; i++) rec.add(e("app" + i, null, 100 + i, Origen.RECIENTE));
        List<Entrada> r = ContinuarViendo.combinar(null, null, rec, null, ContinuarViendo.MAXIMO);
        assertEquals(10, ContinuarViendo.MAXIMO);
        assertEquals(10, r.size());
        assertEquals("app13", r.get(0).paquete);
        assertEquals("app4", r.get(9).paquete);
    }

    @Test public void unaEntradaPorAppYMultimediaConTitulo() {
        List<Entrada> medios = Collections.singletonList(e("spotify", "Canción", 5000, Origen.MEDIO));
        List<Entrada> rec = Arrays.asList(e("spotify", null, 4000, Origen.RECIENTE), e("netflix", null, 4500, Origen.RECIENTE));
        List<Entrada> r = ContinuarViendo.combinar(medios, null, rec, null, 5);
        assertEquals(Arrays.asList("spotify", "netflix"), paquetes(r));
        assertEquals("Canción", r.get(0).titulo);
        assertEquals(Origen.MEDIO, r.get(0).origen);
    }

    @Test public void recienteMasNuevoConservaTituloDeMultimedia() {
        // Se abrió YouTube después de pausar el video: gana el tiempo nuevo pero se queda el título.
        List<Entrada> medios = Collections.singletonList(e("youtube", "Video pausado", 3000, Origen.MEDIO));
        List<Entrada> rec = Collections.singletonList(e("youtube", null, 9000, Origen.RECIENTE));
        List<Entrada> r = ContinuarViendo.combinar(medios, null, rec, null, 5);
        assertEquals(1, r.size());
        assertEquals("Video pausado", r.get(0).titulo);
        assertEquals(9000, r.get(0).cuando);
    }

    @Test public void watchNextAportaTituloSiLlega() {
        List<Entrada> wn = Collections.singletonList(e("max", "La casa del dragón T2E3", 7000, Origen.WATCH_NEXT));
        List<Entrada> rec = Collections.singletonList(e("max", null, 6000, Origen.RECIENTE));
        List<Entrada> r = ContinuarViendo.combinar(null, wn, rec, null, 5);
        assertEquals("La casa del dragón T2E3", r.get(0).titulo);
    }

    @Test public void excluyeLaunchersYAjustes() {
        Set<String> excl = ContinuarViendo.excluidosPorDefecto("io.github.morenoeste.tvhud.inicio");
        List<Entrada> rec = Arrays.asList(
                e("com.google.android.apps.tv.launcherx", null, 9, Origen.RECIENTE),
                e("com.android.tv.settings", null, 8, Origen.RECIENTE),
                e("io.github.morenoeste.tvhud.inicio", null, 7, Origen.RECIENTE),
                e("com.netflix.ninja", null, 1, Origen.RECIENTE));
        assertEquals(Collections.singletonList("com.netflix.ninja"), paquetes(ContinuarViendo.combinar(null, null, rec, excl, 5)));
    }

    @Test public void empateDeTiempoGanaMultimedia() {
        List<Entrada> r = ContinuarViendo.combinar(
                Collections.singletonList(e("a", "medio", 10, Origen.MEDIO)), null,
                Collections.singletonList(e("a", null, 10, Origen.RECIENTE)), new HashSet<>(), 5);
        assertEquals(Origen.MEDIO, r.get(0).origen);
    }

    @Test public void listasVaciasONulasNoRevientan() {
        assertTrue(ContinuarViendo.combinar(null, null, null, null, 5).isEmpty());
        assertTrue(ContinuarViendo.combinar(Collections.singletonList(null), null, null, null, 5).isEmpty());
        assertTrue(ContinuarViendo.combinar(null, null, Collections.singletonList(e("x", null, 1, Origen.RECIENTE)), null, 0).isEmpty());
    }
}
