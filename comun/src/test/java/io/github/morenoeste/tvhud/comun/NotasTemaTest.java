package io.github.morenoeste.tvhud.comun;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class NotasTemaTest {

    @Test public void notasIgnoranComentariosVaciasYBom() {
        // PowerShell 5.1 (Set-Content -Encoding UTF8) escribe BOM al inicio del archivo.
        List<String> n = Notas.parsear(Arrays.asList("﻿# Una nota por línea", "", "  Regar las plantas  ", "#otra", "Pagar el gas"));
        assertEquals(Arrays.asList("Regar las plantas", "Pagar el gas"), n);
    }

    @Test public void sinNotasMuestraAyuda() {
        assertEquals(Collections.singletonList(Notas.SIN_NOTAS), Notas.parsear(Collections.emptyList()));
        assertEquals(Collections.singletonList(Notas.SIN_NOTAS), Notas.parsear(Arrays.asList("# solo comentario", " ")));
    }

    @Test public void temaDesdeClaveYCiclo() {
        assertEquals(Tema.ROJO_COMIC, Tema.desdeClave("rojo_comic"));
        assertEquals(Tema.CRISTAL_CLARO, Tema.desdeClave("cristal_claro"));
        assertEquals(Tema.CRISTAL_CLARO, Tema.desdeClave("desconocido"));
        assertEquals(Tema.ROJO_COMIC, Tema.CRISTAL_CLARO.siguiente());
        assertEquals(Tema.CRISTAL_CLARO, Tema.ROJO_COMIC.siguiente());
    }
}
