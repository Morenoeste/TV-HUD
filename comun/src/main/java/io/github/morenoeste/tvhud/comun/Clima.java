package io.github.morenoeste.tvhud.comun;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Clima actual de La Ceja (Antioquia, Colombia) desde Open-Meteo (sin clave de API).
 * Guarda la última lectura para mostrar algo aunque no haya internet.
 */
public final class Clima {

    public static final double LATITUD = 6.0306;
    public static final double LONGITUD = -75.4297;
    public static final String LUGAR = "La Ceja";

    private static final String URL_API = "https://api.open-meteo.com/v1/forecast"
            + "?latitude=" + LATITUD + "&longitude=" + LONGITUD
            + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m"
            + "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max"
            + "&timezone=America%2FBogota&forecast_days=1";

    /** Tipo de escena para el fondo animado. */
    public enum Escena { DESPEJADO, NUBLADO, NIEBLA, LLOVIZNA, LLUVIA, TORMENTA }

    public static final class Datos {
        public double temperatura = Double.NaN;
        public double sensacion = Double.NaN;
        public int humedad = -1;
        public double viento = Double.NaN;
        public int codigo = -1;
        public boolean esDeDia = true;
        public double maxima = Double.NaN;
        public double minima = Double.NaN;
        public int probLluvia = -1;
        public long hora = 0L;

        public boolean valido() { return codigo >= 0 && !Double.isNaN(temperatura); }

        public Escena escena() { return escenaDe(codigo); }

        public String descripcion() { return descripcionDe(codigo); }

        public String temperaturaTexto() {
            return Double.isNaN(temperatura) ? "--°" : String.format(Locale.US, "%.0f°", temperatura);
        }

        public String resumen() {
            if (!valido()) return LUGAR + " · sin datos del clima";
            StringBuilder sb = new StringBuilder();
            sb.append(descripcion());
            if (!Double.isNaN(maxima) && !Double.isNaN(minima)) {
                sb.append(String.format(Locale.US, " · %.0f° / %.0f°", maxima, minima));
            }
            if (humedad >= 0) sb.append(" · humedad ").append(humedad).append('%');
            if (probLluvia >= 0) sb.append(" · lluvia ").append(probLluvia).append('%');
            return sb.toString();
        }
    }

    public interface Oyente { void alRecibir(Datos datos); }

    private static final Handler PRINCIPAL = new Handler(Looper.getMainLooper());

    private Clima() {}

    /** Devuelve la última lectura guardada (o datos vacíos). */
    public static Datos guardado(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String json = p.getString("ultimo", null);
        if (json == null) return new Datos();
        try {
            return interpretar(new JSONObject(json));
        } catch (Exception e) {
            return new Datos();
        }
    }

    /** Pide el clima en un hilo aparte y responde en el hilo principal. */
    public static void actualizar(Context ctx, Oyente oyente) {
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            Datos d;
            try {
                String cuerpo = descargar(URL_API);
                JSONObject json = new JSONObject(cuerpo);
                d = interpretar(json);
                prefs(app).edit().putString("ultimo", cuerpo).apply();
            } catch (Exception e) {
                Registro.error(app, "Clima: no se pudo actualizar", e);
                d = guardado(app);
            }
            final Datos fin = d;
            PRINCIPAL.post(() -> oyente.alRecibir(fin));
        }, "clima").start();
    }

    static Datos interpretar(JSONObject json) {
        Datos d = new Datos();
        JSONObject c = json.optJSONObject("current");
        if (c != null) {
            d.temperatura = c.optDouble("temperature_2m", Double.NaN);
            d.sensacion = c.optDouble("apparent_temperature", Double.NaN);
            d.humedad = c.optInt("relative_humidity_2m", -1);
            d.viento = c.optDouble("wind_speed_10m", Double.NaN);
            d.codigo = c.optInt("weather_code", -1);
            d.esDeDia = c.optInt("is_day", 1) == 1;
        }
        JSONObject diario = json.optJSONObject("daily");
        if (diario != null) {
            d.maxima = primero(diario, "temperature_2m_max");
            d.minima = primero(diario, "temperature_2m_min");
            double p = primero(diario, "precipitation_probability_max");
            d.probLluvia = Double.isNaN(p) ? -1 : (int) p;
        }
        d.hora = System.currentTimeMillis();
        return d;
    }

    private static double primero(JSONObject o, String clave) {
        org.json.JSONArray a = o.optJSONArray(clave);
        if (a == null || a.length() == 0 || a.isNull(0)) return Double.NaN;
        return a.optDouble(0, Double.NaN);
    }

    /** Códigos WMO usados por Open-Meteo. */
    public static Escena escenaDe(int codigo) {
        if (codigo < 0) return Escena.NUBLADO;
        if (codigo <= 1) return Escena.DESPEJADO;
        if (codigo <= 3) return Escena.NUBLADO;
        if (codigo == 45 || codigo == 48) return Escena.NIEBLA;
        if (codigo >= 51 && codigo <= 57) return Escena.LLOVIZNA;
        if (codigo >= 95) return Escena.TORMENTA;
        return Escena.LLUVIA; // 61-67, 80-82 y (raro aquí) nieve 71-86
    }

    public static String descripcionDe(int codigo) {
        switch (codigo) {
            case 0: return "Despejado";
            case 1: return "Mayormente despejado";
            case 2: return "Parcialmente nublado";
            case 3: return "Nublado";
            case 45: case 48: return "Niebla";
            case 51: case 53: case 55: return "Llovizna";
            case 56: case 57: return "Llovizna helada";
            case 61: return "Lluvia ligera";
            case 63: return "Lluvia";
            case 65: return "Lluvia fuerte";
            case 66: case 67: return "Lluvia helada";
            case 71: case 73: case 75: case 77: return "Nieve";
            case 80: return "Chubascos";
            case 81: return "Chubascos fuertes";
            case 82: return "Aguacero";
            case 85: case 86: return "Chubascos de nieve";
            case 95: return "Tormenta eléctrica";
            case 96: case 99: return "Tormenta con granizo";
            default: return "Sin datos";
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("clima_la_ceja", Context.MODE_PRIVATE);
    }

    private static String descargar(String direccion) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(direccion).openConnection();
        con.setConnectTimeout(10000);
        con.setReadTimeout(10000);
        con.setRequestProperty("User-Agent", "TV-HUD/1.0");
        try {
            int codigo = con.getResponseCode();
            if (codigo != 200) throw new IllegalStateException("HTTP " + codigo);
            try (InputStream in = con.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } finally {
            con.disconnect();
        }
    }
}
