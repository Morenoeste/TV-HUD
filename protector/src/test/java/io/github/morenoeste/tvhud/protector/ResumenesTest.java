package io.github.morenoeste.tvhud.protector;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Map;

import org.junit.Test;

public class ResumenesTest {

    @Test
    public void numeroDelNombreDeArchivo() {
        assertEquals(1, Resumenes.numeroDe("001.jpg"));
        assertEquals(12, Resumenes.numeroDe("asm-12.png"));
        assertEquals(50, Resumenes.numeroDe("ASM 050 portada.webp"));
        assertEquals(-1, Resumenes.numeroDe("portada.jpg"));
    }

    @Test
    public void parseaCabecerasYTarjetas() {
        Map<Integer, Resumenes.Ficha> f = Resumenes.parsear(Arrays.asList(
                "﻿# comentario", "## 1 | Primero", "Línea A", "", "Línea B",
                "## #2: Segundo", "Una", "## 3", "# nada"));
        assertEquals(3, f.size());
        assertEquals("Primero", f.get(1).titulo);
        assertEquals(Arrays.asList("Línea A", "Línea B"), f.get(1).tarjetas);
        assertEquals("Segundo", f.get(2).titulo);
        assertEquals("", f.get(3).titulo);
        assertTrue(f.get(3).tarjetas.isEmpty());
    }

    @Test
    public void limitaTarjetas() {
        Map<Integer, Resumenes.Ficha> f = Resumenes.parsear(Arrays.asList("## 7 | X", "1", "2", "3", "4", "5", "6", "7"));
        assertEquals(Resumenes.MAX_TARJETAS, f.get(7).tarjetas.size());
    }

    /** El archivo de la tanda 1 que va en el repo: 50 números, cada uno con título y 3-5 tarjetas. */
    @Test
    public void tanda1Completa() throws Exception {
        File a = new File("../contenido/portadas.txt");
        if (!a.isFile()) a = new File("contenido/portadas.txt");
        Map<Integer, Resumenes.Ficha> f = Resumenes.parsear(Files.readAllLines(a.toPath(), StandardCharsets.UTF_8));
        for (int n = 1; n <= 50; n++) {
            Resumenes.Ficha x = f.get(n);
            assertTrue("falta #" + n, x != null);
            assertTrue("sin título #" + n, !x.titulo.isEmpty());
            assertTrue("tarjetas #" + n + ": " + x.tarjetas.size(), x.tarjetas.size() >= 3 && x.tarjetas.size() <= Resumenes.MAX_TARJETAS);
            for (String t : x.tarjetas) assertTrue("tarjeta larga #" + n, t.length() <= 140);
        }
    }
}
