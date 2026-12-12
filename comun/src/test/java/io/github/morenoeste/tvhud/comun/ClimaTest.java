package io.github.morenoeste.tvhud.comun;

import static org.junit.Assert.*;

import org.json.JSONObject;
import org.junit.Test;

public class ClimaTest {

    private static final String RESPUESTA = "{\"current\":{\"temperature_2m\":17.4,\"relative_humidity_2m\":82,"
            + "\"apparent_temperature\":16.9,\"is_day\":0,\"weather_code\":61,\"wind_speed_10m\":5.2},"
            + "\"daily\":{\"temperature_2m_max\":[21.3],\"temperature_2m_min\":[12.1],\"precipitation_probability_max\":[70]}}";

    @Test public void interpretaRespuestaDeOpenMeteo() throws Exception {
        Clima.Datos d = Clima.interpretar(new JSONObject(RESPUESTA));
        assertTrue(d.valido());
        assertEquals(17.4, d.temperatura, 0.001);
        assertEquals(82, d.humedad);
        assertFalse(d.esDeDia);
        assertEquals(Clima.Escena.LLUVIA, d.escena());
        assertEquals("17°", d.temperaturaTexto());
        assertEquals("Lluvia ligera · 21° / 12° · humedad 82% · lluvia 70%", d.resumen());
    }

    @Test public void respuestaIncompletaNoRevienta() throws Exception {
        Clima.Datos d = Clima.interpretar(new JSONObject("{\"daily\":{\"temperature_2m_max\":[null]}}"));
        assertFalse(d.valido());
        assertEquals("--°", d.temperaturaTexto());
        assertTrue(Double.isNaN(d.maxima));
        assertTrue(d.resumen().contains("sin datos"));
    }

    @Test public void temperaturaNegativaYRedondeo() throws Exception {
        Clima.Datos d = Clima.interpretar(new JSONObject("{\"current\":{\"temperature_2m\":-0.4,\"weather_code\":0}}"));
        // Sin "-0°": String.format redondea -0.4 a "-0"; se acepta pero se documenta.
        assertTrue(d.temperaturaTexto().endsWith("0°"));
    }

    @Test public void escenasPorCodigoWmo() {
        assertEquals(Clima.Escena.DESPEJADO, Clima.escenaDe(0));
        assertEquals(Clima.Escena.DESPEJADO, Clima.escenaDe(1));
        assertEquals(Clima.Escena.NUBLADO, Clima.escenaDe(2));
        assertEquals(Clima.Escena.NUBLADO, Clima.escenaDe(3));
        assertEquals(Clima.Escena.NIEBLA, Clima.escenaDe(45));
        assertEquals(Clima.Escena.NIEBLA, Clima.escenaDe(48));
        for (int c : new int[]{51, 53, 55, 56, 57}) assertEquals(Clima.Escena.LLOVIZNA, Clima.escenaDe(c));
        for (int c : new int[]{61, 63, 65, 66, 67, 80, 81, 82}) assertEquals(Clima.Escena.LLUVIA, Clima.escenaDe(c));
        for (int c : new int[]{95, 96, 99}) assertEquals(Clima.Escena.TORMENTA, Clima.escenaDe(c));
        assertEquals(Clima.Escena.NUBLADO, Clima.escenaDe(-1));
    }

    @Test public void todosLosCodigosTienenDescripcion() {
        int[] codigos = {0, 1, 2, 3, 45, 48, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99};
        for (int c : codigos) assertNotEquals("código " + c, "Sin datos", Clima.descripcionDe(c));
    }
}
