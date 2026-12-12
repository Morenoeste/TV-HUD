package io.github.morenoeste.tvhud.quever;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Lógica de recomendación (pura, sin vistas): se prueba con test/RecomendadorTest. */
public final class Recomendador {

    public static final class Titulo {
        public String nombre, tipo, donde;
        public int minutos, anio;
        public final Set<String> animos = new HashSet<>(), publico = new HashSet<>();
        int puntos;
    }

    private final List<Titulo> catalogo;
    private final Random azar;

    public Recomendador(List<Titulo> catalogo, Random azar) {
        this.catalogo = catalogo;
        this.azar = azar;
    }

    public List<Titulo> catalogo() { return catalogo; }

    public static List<Titulo> leer(String json) throws org.json.JSONException {
        List<Titulo> lista = new ArrayList<>();
        JSONArray a = new JSONObject(json).getJSONArray("titulos");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Titulo t = new Titulo();
            t.nombre = o.getString("t");
            t.tipo = o.optString("tipo", "pelicula");
            t.minutos = o.optInt("min", 100);
            t.anio = o.optInt("anio", 0);
            t.donde = o.optString("donde", "");
            JSONArray an = o.optJSONArray("animos");
            for (int j = 0; an != null && j < an.length(); j++) t.animos.add(an.getString(j));
            JSONArray pu = o.optJSONArray("publico");
            for (int j = 0; pu != null && j < pu.length(); j++) t.publico.add(pu.getString(j));
            lista.add(t);
        }
        return lista;
    }

    /**
     * Devuelve hasta {@code cuantos} títulos para las respuestas dadas, sin repetir los ya
     * mostrados y bajando los vistos hace poco. Para "familia" solo títulos aptos para familia.
     */
    public List<Titulo> elegir(String publico, String tiempo, String animo, Set<String> mostrados,
                               Set<String> recientes, int cuantos) {
        List<Titulo> candidatos = new ArrayList<>();
        for (Titulo t : catalogo) {
            if (mostrados != null && mostrados.contains(t.nombre)) continue;
            if ("familia".equals(publico) && !t.publico.contains("familia")) continue;
            int pts = 0;
            if (t.animos.contains(animo)) pts += 5;
            if (t.publico.contains(publico)) pts += 3;
            pts += ajusteTiempo(t, tiempo);
            if (recientes != null && recientes.contains(t.nombre)) pts -= 3;
            if (pts <= 2) continue;
            t.puntos = pts * 10 + azar.nextInt(10); // desempate aleatorio
            candidatos.add(t);
        }
        Collections.sort(candidatos, (a, b) -> b.puntos - a.puntos);
        return new ArrayList<>(candidatos.subList(0, Math.min(cuantos, candidatos.size())));
    }

    static int ajusteTiempo(Titulo t, String tiempo) {
        switch (tiempo == null ? "" : tiempo) {
            case "corto": return t.minutos <= 30 ? 3 : -4;
            case "medio": return "serie".equals(t.tipo) && t.minutos <= 60 ? 3 : t.minutos <= 60 ? 2 : -2;
            case "pelicula": return "pelicula".equals(t.tipo) ? 3 : -3;
            case "maraton": return "serie".equals(t.tipo) ? 3 : t.minutos >= 150 ? 1 : -2;
            default: return 0;
        }
    }
}
