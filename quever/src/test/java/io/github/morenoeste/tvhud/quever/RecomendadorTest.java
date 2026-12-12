package io.github.morenoeste.tvhud.quever;

import static org.junit.Assert.*;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.BeforeClass;
import org.junit.Test;

public class RecomendadorTest {

    static final List<String> PUBLICOS = Arrays.asList("solo", "pareja", "familia", "amigos");
    static final List<String> TIEMPOS = Arrays.asList("corto", "medio", "pelicula", "maraton");
    static final List<String> ANIMOS = Arrays.asList("reir", "accion", "suspenso", "pensar", "relajar", "miedo", "emocion");
    static List<Recomendador.Titulo> catalogo;

    @BeforeClass public static void cargar() throws Exception {
        File f = new File("src/main/assets/catalogo.json");
        if (!f.exists()) f = new File("quever/src/main/assets/catalogo.json");
        catalogo = Recomendador.leer(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
    }

    @Test public void catalogoValido() {
        assertTrue("catálogo muy pequeño", catalogo.size() >= 40);
        Set<String> nombres = new HashSet<>();
        for (Recomendador.Titulo t : catalogo) {
            assertTrue("repetido: " + t.nombre, nombres.add(t.nombre));
            assertTrue(t.nombre, Arrays.asList("pelicula", "serie", "corto").contains(t.tipo));
            assertTrue(t.nombre, t.minutos > 0 && t.minutos < 300);
            assertFalse(t.nombre + " sin ánimos", t.animos.isEmpty());
            assertFalse(t.nombre + " sin público", t.publico.isEmpty());
            assertTrue(t.nombre + " ánimo desconocido " + t.animos, ANIMOS.containsAll(t.animos));
            assertTrue(t.nombre + " público desconocido " + t.publico, PUBLICOS.containsAll(t.publico));
        }
    }

    @Test public void todasLasCombinacionesDanAlgo() {
        Recomendador r = new Recomendador(catalogo, new Random(1));
        StringBuilder vacias = new StringBuilder();
        for (String p : PUBLICOS) for (String t : TIEMPOS) for (String a : ANIMOS) {
            List<Recomendador.Titulo> l = r.elegir(p, t, a, Collections.emptySet(), Collections.emptySet(), 3);
            if (l.isEmpty()) vacias.append(p).append('/').append(t).append('/').append(a).append(' ');
            Set<String> vistos = new HashSet<>();
            for (Recomendador.Titulo x : l) {
                assertTrue("duplicado " + x.nombre, vistos.add(x.nombre));
                if (p.equals("familia")) assertTrue(x.nombre + " no es para familia", x.publico.contains("familia"));
            }
        }
        // Se permiten pocas combinaciones raras sin resultado (p. ej. familia + miedo).
        long n = vacias.length() == 0 ? 0 : vacias.toString().trim().split(" ").length;
        assertTrue("demasiadas combinaciones sin recomendación: " + vacias, n <= 6);
    }

    @Test public void cortoSoloDevuelveCosasCortasCuandoHay() {
        Recomendador r = new Recomendador(catalogo, new Random(2));
        for (Recomendador.Titulo t : r.elegir("solo", "corto", "relajar", null, null, 3)) {
            assertTrue(t.nombre + " dura " + t.minutos, t.minutos <= 30);
        }
    }

    @Test public void otrasTresNoRepite() {
        Recomendador r = new Recomendador(catalogo, new Random(3));
        Set<String> mostrados = new HashSet<>();
        for (int ronda = 0; ronda < 4; ronda++) {
            for (Recomendador.Titulo t : r.elegir("amigos", "pelicula", "accion", mostrados, null, 3)) {
                assertTrue("repitió " + t.nombre, mostrados.add(t.nombre));
            }
        }
    }

    @Test public void recientesBajanEnLaLista() {
        Recomendador r = new Recomendador(catalogo, new Random(4));
        String primero = r.elegir("pareja", "pelicula", "suspenso", null, null, 1).get(0).nombre;
        List<Recomendador.Titulo> l = new Recomendador(catalogo, new Random(4))
                .elegir("pareja", "pelicula", "suspenso", null, Collections.singleton(primero), 1);
        assertNotEquals(primero, l.get(0).nombre);
    }
}
