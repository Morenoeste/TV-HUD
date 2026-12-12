package io.github.morenoeste.tvhud.quever;

import android.app.Activity;
import android.app.SearchManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import io.github.morenoeste.tvhud.comun.Clima;
import io.github.morenoeste.tvhud.comun.FondoClimaView;
import io.github.morenoeste.tvhud.comun.Hud;
import io.github.morenoeste.tvhud.comun.Registro;

/**
 * Pregunta con quién, cuánto tiempo y qué ánimo, y recomienda 3 títulos de un
 * catálogo local (texto, sin portadas). Al elegir uno lo busca en Google TV.
 */
public class QueVerActivity extends Activity {

    static final class Titulo {
        String nombre, tipo, donde;
        int minutos, anio;
        Set<String> animos = new HashSet<>(), publico = new HashSet<>();
        int puntos;
    }

    private static final String[][] PUBLICO = {
            {"solo", "Solo"}, {"pareja", "En pareja"}, {"familia", "En familia"}, {"amigos", "Con amigos"}};
    private static final String[][] TIEMPO = {
            {"corto", "Algo corto (< 30 min)"}, {"medio", "Un rato (30–60 min)"},
            {"pelicula", "Una película"}, {"maraton", "Maratón de serie"}};
    private static final String[][] ANIMO = {
            {"reir", "Reír"}, {"accion", "Acción"}, {"suspenso", "Suspenso"}, {"pensar", "Pensar"},
            {"relajar", "Relajarme"}, {"miedo", "Miedo"}, {"emocion", "Emocionarme"}};

    private final List<Titulo> catalogo = new ArrayList<>();
    private final Set<String> mostrados = new HashSet<>();
    private final Random azar = new Random();
    private String publico, tiempo, animo;

    private LinearLayout contenido;
    private TextView pregunta, ayuda;
    private FondoClimaView fondo;
    private int paso = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Registro.instalarCapturador(this);
        cargarCatalogo();
        setContentView(construir());
        fondo.setClima(Clima.guardado(this));
        Clima.actualizar(this, d -> fondo.setClima(d));
        mostrarPaso(0);
    }

    @Override
    protected void onPause() { super.onPause(); fondo.setAnimar(false); }

    @Override
    protected void onResume() { super.onResume(); fondo.setAnimar(true); }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && paso > 0) {
            mostrarPaso(Math.min(paso, 3) - 1);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private View construir() {
        FrameLayout raiz = new FrameLayout(this);
        fondo = new FondoClimaView(this);
        raiz.addView(fondo, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setBackground(Hud.panel(this));
        int p = Hud.dp(this, 28);
        panel.setPadding(p, p, p, p);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Hud.dp(this, 760), -2, Gravity.CENTER);
        raiz.addView(panel, lp);

        TextView marca = Hud.texto(this, 13, Hud.ROJO, true);
        marca.setText("¿QUÉ VER?");
        marca.setLetterSpacing(0.25f);
        panel.addView(marca);
        pregunta = Hud.texto(this, 30, Hud.TEXTO, true);
        pregunta.setGravity(Gravity.CENTER);
        pregunta.setPadding(0, Hud.dp(this, 6), 0, Hud.dp(this, 4));
        panel.addView(pregunta);
        ayuda = Hud.texto(this, 14, Hud.TEXTO_SUAVE, false);
        ayuda.setGravity(Gravity.CENTER);
        panel.addView(ayuda);

        contenido = new LinearLayout(this);
        contenido.setOrientation(LinearLayout.VERTICAL);
        contenido.setGravity(Gravity.CENTER_HORIZONTAL);
        contenido.setPadding(0, Hud.dp(this, 18), 0, 0);
        panel.addView(contenido, new LinearLayout.LayoutParams(-1, -2));
        return raiz;
    }

    private void mostrarPaso(int n) {
        paso = n;
        contenido.removeAllViews();
        switch (n) {
            case 0:
                pregunta.setText("¿Con quién vas a ver?");
                ayuda.setText("Usa las flechas y OK del control");
                opciones(PUBLICO, v -> { publico = (String) v.getTag(); mostrarPaso(1); });
                break;
            case 1:
                pregunta.setText("¿Cuánto tiempo tienes?");
                ayuda.setText("Atrás para cambiar la respuesta anterior");
                opciones(TIEMPO, v -> { tiempo = (String) v.getTag(); mostrarPaso(2); });
                break;
            case 2:
                pregunta.setText("¿Qué te provoca?");
                ayuda.setText("Te propongo tres opciones");
                opciones(ANIMO, v -> { animo = (String) v.getTag(); mostrados.clear(); mostrarPaso(3); });
                break;
            default:
                recomendar();
        }
    }

    private void opciones(String[][] ops, View.OnClickListener al) {
        LinearLayout fila = null;
        for (int i = 0; i < ops.length; i++) {
            if (i % 4 == 0) {
                fila = new LinearLayout(this);
                fila.setOrientation(LinearLayout.HORIZONTAL);
                fila.setGravity(Gravity.CENTER);
                contenido.addView(fila);
            }
            TextView b = boton(ops[i][1]);
            b.setTag(ops[i][0]);
            b.setOnClickListener(al);
            fila.addView(b);
        }
        contenido.getChildAt(0).requestFocus();
        ((LinearLayout) contenido.getChildAt(0)).getChildAt(0).requestFocus();
    }

    private TextView boton(String texto) {
        TextView b = Hud.texto(this, 17, Hud.TEXTO, true);
        b.setText(texto);
        b.setGravity(Gravity.CENTER);
        b.setFocusable(true);
        b.setClickable(true);
        b.setBackground(Hud.baldosa(this));
        int p = Hud.dp(this, 14);
        b.setPadding(p + p / 2, p, p + p / 2, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        int m = Hud.dp(this, 6);
        lp.setMargins(m, m, m, m);
        b.setLayoutParams(lp);
        b.setOnFocusChangeListener((v, f) -> v.animate().scaleX(f ? 1.06f : 1f).scaleY(f ? 1.06f : 1f).setDuration(120).start());
        return b;
    }

    // ------------------------------------------------------------ recomendación

    private void recomendar() {
        List<Titulo> elegidos = elegir(3);
        pregunta.setText("Te recomiendo…");
        ayuda.setText(resumenRespuestas());
        if (elegidos.isEmpty()) {
            TextView t = Hud.texto(this, 18, Hud.TEXTO, false);
            t.setText("No encontré más opciones con esas respuestas.");
            contenido.addView(t);
        }
        for (Titulo t : elegidos) {
            mostrados.add(t.nombre);
            contenido.addView(tarjeta(t));
        }
        LinearLayout fila = new LinearLayout(this);
        fila.setGravity(Gravity.CENTER);
        TextView otra = boton("Otras tres");
        otra.setOnClickListener(v -> mostrarPaso(3));
        TextView reinicio = boton("Empezar de nuevo");
        reinicio.setOnClickListener(v -> { mostrados.clear(); mostrarPaso(0); });
        fila.addView(otra);
        fila.addView(reinicio);
        contenido.addView(fila);
        contenido.getChildAt(0).requestFocus();
    }

    private View tarjeta(Titulo t) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setFocusable(true);
        c.setClickable(true);
        c.setBackground(Hud.baldosa(this));
        int p = Hud.dp(this, 12);
        c.setPadding(p + p, p, p + p, p);
        TextView n = Hud.texto(this, 20, Hud.TEXTO, true);
        n.setText(t.nombre);
        TextView d = Hud.texto(this, 14, Hud.TEXTO_SUAVE, false);
        String tipo = t.tipo.equals("pelicula") ? "Película" : t.tipo.equals("serie") ? "Serie" : "Corto";
        String dur = t.tipo.equals("pelicula") ? t.minutos + " min" : "~" + t.minutos + " min por episodio";
        d.setText(tipo + " · " + t.anio + " · " + dur + " · " + t.donde + "   ▸ OK para buscar");
        c.addView(n);
        c.addView(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        int m = Hud.dp(this, 5);
        lp.setMargins(0, m, 0, m);
        c.setLayoutParams(lp);
        c.setOnFocusChangeListener((v, f) -> v.animate().scaleX(f ? 1.03f : 1f).scaleY(f ? 1.03f : 1f).setDuration(120).start());
        c.setOnClickListener(v -> { recordar(t.nombre); buscar(t.nombre); });
        return c;
    }

    private String resumenRespuestas() {
        return etiqueta(PUBLICO, publico) + " · " + etiqueta(TIEMPO, tiempo) + " · " + etiqueta(ANIMO, animo);
    }

    private static String etiqueta(String[][] ops, String clave) {
        for (String[] o : ops) if (o[0].equals(clave)) return o[1];
        return "";
    }

    List<Titulo> elegir(int cuantos) {
        Set<String> recientes = recientes();
        List<Titulo> candidatos = new ArrayList<>();
        for (Titulo t : catalogo) {
            if (mostrados.contains(t.nombre)) continue;
            int pts = 0;
            if (t.animos.contains(animo)) pts += 5;
            if (t.publico.contains(publico)) pts += 3;
            else if ("familia".equals(publico)) continue; // nada no apto para familia
            pts += ajusteTiempo(t);
            if (recientes.contains(t.nombre)) pts -= 3;
            if (pts <= 2) continue;
            t.puntos = pts * 10 + azar.nextInt(10); // empate aleatorio
            candidatos.add(t);
        }
        Collections.sort(candidatos, (a, b) -> b.puntos - a.puntos);
        return new ArrayList<>(candidatos.subList(0, Math.min(cuantos, candidatos.size())));
    }

    private int ajusteTiempo(Titulo t) {
        switch (tiempo == null ? "" : tiempo) {
            case "corto": return t.minutos <= 30 ? 3 : -4;
            case "medio": return t.tipo.equals("serie") && t.minutos <= 60 ? 3 : t.minutos <= 100 ? 1 : -2;
            case "pelicula": return t.tipo.equals("pelicula") ? (t.minutos <= 140 ? 3 : 2) : -3;
            case "maraton": return t.tipo.equals("serie") ? 3 : t.minutos >= 150 ? 1 : -2;
            default: return 0;
        }
    }

    private SharedPreferences prefs() { return getSharedPreferences("quever", MODE_PRIVATE); }

    private Set<String> recientes() {
        return new HashSet<>(Arrays.asList(prefs().getString("recientes", "").split("\n")));
    }

    private void recordar(String nombre) {
        List<String> lista = new ArrayList<>(Arrays.asList(prefs().getString("recientes", "").split("\n")));
        lista.remove(nombre);
        lista.add(0, nombre);
        while (lista.size() > 15) lista.remove(lista.size() - 1);
        prefs().edit().putString("recientes", String.join("\n", lista)).apply();
    }

    /** Busca el título con la búsqueda de Google TV y, si no existe, en YouTube o la web. */
    private void buscar(String q) {
        Intent[] intentos = {
                new Intent("android.search.action.GLOBAL_SEARCH").putExtra(SearchManager.QUERY, q),
                new Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.katniss").putExtra(SearchManager.QUERY, q),
                new Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.youtube.tv").putExtra(SearchManager.QUERY, q),
                new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q),
        };
        for (Intent i : intentos) {
            try {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return;
            } catch (Exception e) {
                Registro.info(this, "Búsqueda no disponible: " + i.getAction() + " " + i.getPackage());
            }
        }
        Toast.makeText(this, "Busca \"" + q + "\" con el micrófono del control", Toast.LENGTH_LONG).show();
    }

    private void cargarCatalogo() {
        try (InputStream in = getAssets().open("catalogo.json")) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n); // readAllBytes() requiere API 33
            String json = new String(out.toByteArray(), StandardCharsets.UTF_8);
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
                catalogo.add(t);
            }
        } catch (Exception e) {
            Registro.error(this, "No se pudo leer catalogo.json", e);
        }
    }
}
