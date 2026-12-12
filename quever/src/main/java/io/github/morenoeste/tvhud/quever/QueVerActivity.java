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

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import io.github.morenoeste.tvhud.comun.Clima;
import io.github.morenoeste.tvhud.comun.FondoClimaView;
import io.github.morenoeste.tvhud.comun.Hud;
import io.github.morenoeste.tvhud.comun.Registro;
import io.github.morenoeste.tvhud.comun.Tema;

/**
 * Pregunta con quién, cuánto tiempo y qué ánimo, y recomienda 3 títulos de un
 * catálogo local (texto, sin portadas). Al elegir uno lo busca en Google TV.
 */
public class QueVerActivity extends Activity {

    private static final String[][] PUBLICO = {
            {"solo", "Solo"}, {"pareja", "En pareja"}, {"familia", "En familia"}, {"amigos", "Con amigos"}};
    private static final String[][] TIEMPO = {
            {"corto", "Algo corto (< 30 min)"}, {"medio", "Un rato (30–60 min)"},
            {"pelicula", "Una película"}, {"maraton", "Maratón de serie"}};
    private static final String[][] ANIMO = {
            {"reir", "Reír"}, {"accion", "Acción"}, {"suspenso", "Suspenso"}, {"pensar", "Pensar"},
            {"relajar", "Relajarme"}, {"miedo", "Miedo"}, {"emocion", "Emocionarme"}};

    private Recomendador recomendador = new Recomendador(new ArrayList<>(), new Random());
    private final Set<String> mostrados = new HashSet<>();
    private String publico, tiempo, animo;

    private LinearLayout contenido;
    private TextView pregunta, ayuda;
    private FondoClimaView fondo;
    private int paso = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Registro.instalarCapturador(this);
        String tema = getIntent().getStringExtra("tema");
        if (tema != null) Tema.guardar(this, Tema.desdeClave(tema));
        else Tema.cargar(this);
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
        panel.setBackground(Hud.panelDenso(this));
        int p = Hud.dp(this, 28);
        panel.setPadding(p, p, p, p);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Hud.dp(this, 760), -2, Gravity.CENTER);
        raiz.addView(panel, lp);

        TextView marca = Hud.texto(this, 13, Tema.actual().acento, true);
        marca.setText("¿QUÉ VER?");
        marca.setLetterSpacing(0.25f);
        panel.addView(marca);
        pregunta = Hud.texto(this, 30, Tema.actual().texto, true);
        pregunta.setGravity(Gravity.CENTER);
        pregunta.setPadding(0, Hud.dp(this, 6), 0, Hud.dp(this, 4));
        panel.addView(pregunta);
        ayuda = Hud.texto(this, 14, Tema.actual().textoSuave, false);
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
        TextView b = Hud.texto(this, 17, Tema.actual().texto, true);
        b.setText(texto);
        b.setTextColor(Hud.colorTextoBaldosa());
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
        List<Recomendador.Titulo> elegidos = elegir(3);
        pregunta.setText("Te recomiendo…");
        ayuda.setText(resumenRespuestas());
        if (elegidos.isEmpty()) {
            TextView t = Hud.texto(this, 18, Tema.actual().texto, false);
            t.setText("No encontré más opciones con esas respuestas.");
            contenido.addView(t);
        }
        for (Recomendador.Titulo t : elegidos) {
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

    private View tarjeta(Recomendador.Titulo t) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setFocusable(true);
        c.setClickable(true);
        c.setBackground(Hud.baldosa(this));
        int p = Hud.dp(this, 12);
        c.setPadding(p + p, p, p + p, p);
        TextView n = Hud.texto(this, 20, Tema.actual().texto, true);
        n.setText(t.nombre);
        n.setTextColor(Hud.colorTextoBaldosa());
        n.setDuplicateParentStateEnabled(true);
        TextView d = Hud.texto(this, 14, Tema.actual().textoSuave, false);
        d.setTextColor(Hud.colorTextoBaldosa());
        d.setDuplicateParentStateEnabled(true);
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

    List<Recomendador.Titulo> elegir(int cuantos) {
        return recomendador.elegir(publico, tiempo, animo, mostrados, recientes(), cuantos);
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
            recomendador = new Recomendador(Recomendador.leer(json), new Random());
        } catch (Exception e) {
            Registro.error(this, "No se pudo leer catalogo.json", e);
        }
    }
}
