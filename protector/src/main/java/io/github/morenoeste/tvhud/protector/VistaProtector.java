package io.github.morenoeste.tvhud.protector;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import io.github.morenoeste.tvhud.comun.Clima;
import io.github.morenoeste.tvhud.comun.FondoClimaView;
import io.github.morenoeste.tvhud.comun.Hud;
import io.github.morenoeste.tvhud.comun.Notas;
import io.github.morenoeste.tvhud.comun.Registro;
import io.github.morenoeste.tvhud.comun.Tema;

/**
 * HUD del protector: reloj, clima y notas a la izquierda; portada de cómic al centro; a la derecha
 * los controles (retroceder, pausa/continuar, avanzar) y debajo el resumen de esa portada en
 * tarjetas apiladas (files/portadas.txt, ver {@link Resumenes}).
 * Las portadas se leen de /sdcard/Android/data/&lt;paquete&gt;/files/comic/ (jpg, png, webp),
 * en orden alfabético. No van en el repositorio: se suben desde el PC.
 */
public class VistaProtector extends FrameLayout {

    /** 40 s por portada: da tiempo a leer las tarjetas y cada cambio (decodificar + fundido) cuesta CPU. */
    private static final long CADA_PAGINA = 40_000;
    /**
     * Fondo del protector quieto (se redibuja cada minuto): con 4-6 fps el emulador marcó 5-38 %
     * de CPU. Lo que se mueve es la página de cómic (cada 25 s) y el HUD (anti-quemado, cada minuto).
     */
    static final int FPS_FONDO = 0;
    private static final long CADA_CLIMA = 20 * 60_000;
    private static final long CADA_NOTA = 15_000;
    private static final long CADA_DESPLAZAR = 60_000; // contra quemado de pantalla

    private final Handler h = new Handler(Looper.getMainLooper());
    private final FondoClimaView fondo;
    private final LinearLayout hud;
    private final TextView tHora, tFecha, tTemp, tDesc, tNota, tPagina;
    private final TextView cAtras, cPausa, cAdelante, tTitulo;
    private final LinearLayout pilaTarjetas;
    private final TextView[] tarjetas = new TextView[Resumenes.MAX_TARJETAS];
    private java.util.Map<Integer, Resumenes.Ficha> fichas = new java.util.HashMap<>();
    private boolean pausado = false;
    private final ImageView[] paginas = new ImageView[2];
    private int visible = 0;
    private final FrameLayout marco;

    private List<File> archivos = new ArrayList<>();
    private int indice = -1;
    private List<String> notas = new ArrayList<>();
    private int indiceNota = -1;
    private int paso = 0;

    private final Runnable relojTic = new Runnable() {
        @Override public void run() { pintarReloj(); h.postDelayed(this, Hud.hastaProximoMinuto()); }
    };
    private final Runnable climaTic = new Runnable() {
        @Override public void run() { Clima.actualizar(getContext(), VistaProtector.this::pintarClima); h.postDelayed(this, CADA_CLIMA); }
    };
    private final Runnable paginaTic = new Runnable() {
        @Override public void run() { mostrarPagina(indice + 1); h.postDelayed(this, CADA_PAGINA); }
    };
    private final Runnable notaTic = new Runnable() {
        @Override public void run() { siguienteNota(); h.postDelayed(this, CADA_NOTA); }
    };
    private final Runnable desplazarTic = new Runnable() {
        @Override public void run() {
            paso = (paso + 1) % 4;
            int d = Hud.dp(getContext(), 6);
            hud.setTranslationX((paso == 1 || paso == 2) ? d : -d);
            hud.setTranslationY(paso >= 2 ? d : -d);
            h.postDelayed(this, CADA_DESPLAZAR);
        }
    };

    public VistaProtector(Context c) {
        super(c);
        Tema.cargar(c);
        setBackgroundColor(Color.BLACK);
        fondo = new FondoClimaView(c);
        addView(fondo, new LayoutParams(-1, -1));

        int m = Hud.dp(c, 40);
        hud = new LinearLayout(c);
        hud.setOrientation(LinearLayout.HORIZONTAL);
        hud.setPadding(m, m, m, m);
        addView(hud, new LayoutParams(-1, -1));

        // Columna izquierda: reloj, clima y notas.
        LinearLayout izq = new LinearLayout(c);
        izq.setOrientation(LinearLayout.VERTICAL);
        izq.setGravity(Gravity.BOTTOM);
        hud.addView(izq, new LinearLayout.LayoutParams(0, -1, 1f));

        tHora = Hud.texto(c, 80, Tema.actual().texto, true);
        tFecha = Hud.texto(c, 22, Tema.actual().texto, false);
        izq.addView(tHora);
        izq.addView(tFecha);

        LinearLayout clima = new LinearLayout(c);
        clima.setOrientation(LinearLayout.HORIZONTAL);
        clima.setGravity(Gravity.CENTER_VERTICAL);
        clima.setBackground(Hud.panel(c));
        int p = Hud.dp(c, 14);
        clima.setPadding(p + p, p, p + p, p);
        tTemp = Hud.texto(c, 40, Tema.actual().texto, true);
        tDesc = Hud.texto(c, 15, Tema.actual().textoSuave, false);
        tDesc.setPadding(p, 0, 0, 0);
        clima.addView(tTemp);
        clima.addView(tDesc);
        LinearLayout.LayoutParams lpC = new LinearLayout.LayoutParams(-2, -2);
        lpC.topMargin = Hud.dp(c, 16);
        izq.addView(clima, lpC);

        LinearLayout notasPanel = new LinearLayout(c);
        notasPanel.setOrientation(LinearLayout.VERTICAL);
        notasPanel.setBackground(Hud.panel(c));
        notasPanel.setPadding(p + p, p, p + p, p);
        TextView et = Hud.texto(c, 12, Tema.actual().acento, true);
        et.setText("NOTAS");
        et.setLetterSpacing(0.2f);
        tNota = Hud.texto(c, 18, Tema.actual().texto, false);
        tNota.setMaxLines(3);
        tNota.setEllipsize(TextUtils.TruncateAt.END);
        notasPanel.addView(et);
        notasPanel.addView(tNota);
        LinearLayout.LayoutParams lpN = new LinearLayout.LayoutParams(-1, -2);
        lpN.topMargin = Hud.dp(c, 12);
        lpN.rightMargin = Hud.dp(c, 32);
        izq.addView(notasPanel, lpN);

        // Centro: portada de cómic dentro de un marco de cristal.
        marco = new FrameLayout(c);
        marco.setBackground(Hud.panel(c, Color.argb(110, 5, 8, 20), Tema.actual().panelBorde, Tema.actual().comic ? 4 : 2));
        int pm = Hud.dp(c, 8);
        marco.setPadding(pm, pm, pm, pm);
        marco.setClipToPadding(true);
        marco.setClipChildren(true);
        // Marco con proporción de página de cómic (~2:3) a todo lo alto.
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int anchoMarco = Math.round((dm.heightPixels - 2f * m) * 0.68f);
        LinearLayout.LayoutParams lpM = new LinearLayout.LayoutParams(anchoMarco, -1);
        lpM.rightMargin = Hud.dp(c, 24);
        hud.addView(marco, lpM);
        for (int i = 0; i < 2; i++) {
            ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setAlpha(0f);
            marco.addView(iv, new LayoutParams(-1, -1));
            paginas[i] = iv;
        }
        tPagina = Hud.texto(c, 15, Tema.actual().textoSuave, false);
        tPagina.setGravity(Gravity.CENTER);
        tPagina.setPadding(p, p, p, p);
        marco.addView(tPagina, new LayoutParams(-1, -2, Gravity.BOTTOM));

        // Derecha: controles y, debajo, el resumen de la portada en tarjetas apiladas.
        LinearLayout der = new LinearLayout(c);
        der.setOrientation(LinearLayout.VERTICAL);
        hud.addView(der, new LinearLayout.LayoutParams(0, -1, 1.15f));

        LinearLayout controles = new LinearLayout(c);
        controles.setOrientation(LinearLayout.HORIZONTAL);
        controles.setGravity(Gravity.CENTER);
        controles.setBackground(Hud.panelDenso(c));
        int pc = Hud.dp(c, 10);
        controles.setPadding(pc, pc, pc, pc);
        cAtras = control(c, "\u25C0\u25C0  Atrás");
        cPausa = control(c, "");
        cAdelante = control(c, "Siguiente  \u25B6\u25B6");
        controles.addView(cAtras, new LinearLayout.LayoutParams(0, -2, 1f));
        controles.addView(cPausa, new LinearLayout.LayoutParams(0, -2, 1f));
        controles.addView(cAdelante, new LinearLayout.LayoutParams(0, -2, 1f));
        der.addView(controles, new LinearLayout.LayoutParams(-1, -2));

        tTitulo = Hud.texto(c, 20, Tema.actual().acento, true);
        tTitulo.setMaxLines(2);
        tTitulo.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lpT = new LinearLayout.LayoutParams(-1, -2);
        lpT.topMargin = Hud.dp(c, 14);
        lpT.bottomMargin = Hud.dp(c, 4);
        der.addView(tTitulo, lpT);

        pilaTarjetas = new LinearLayout(c);
        pilaTarjetas.setOrientation(LinearLayout.VERTICAL);
        der.addView(pilaTarjetas, new LinearLayout.LayoutParams(-1, 0, 1f));
        for (int i = 0; i < tarjetas.length; i++) {
            TextView t = Hud.texto(c, 15, Tema.actual().texto, false);
            t.setMaxLines(3);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setBackground(Hud.panel(c));
            int pt = Hud.dp(c, 12);
            t.setPadding(pt + Hud.dp(c, 4), pt, pt, pt);
            t.setVisibility(GONE);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Hud.dp(c, 8);
            pilaTarjetas.addView(t, lp);
            tarjetas[i] = t;
        }
        pintarPausa();
    }

    private TextView control(Context c, String texto) {
        TextView t = Hud.texto(c, 14, Tema.actual().textoSuave, true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setText(texto);
        return t;
    }

    private void pintarPausa() {
        cPausa.setText(pausado ? "\u25B6  Continuar" : "\u2016  Pausa");
        cPausa.setTextColor(pausado ? Tema.actual().acento : Tema.actual().textoSuave);
    }

    /** Pausa o reanuda el paso automático de portadas. */
    public void alternarPausa() {
        pausado = !pausado;
        h.removeCallbacks(paginaTic);
        if (!pausado) h.postDelayed(paginaTic, CADA_PAGINA);
        pintarPausa();
        Registro.info(getContext(), "Protector: " + (pausado ? "pausa" : "continuar"));
    }

    public boolean estaPausado() { return pausado; }

    /** Título y tarjetas de la portada actual; la pila entra con un fundido corto (una vez por portada). */
    private void pintarResumen(File portada) {
        int n = Resumenes.numeroDe(portada.getName());
        Resumenes.Ficha f = fichas.get(n);
        String base = portada.getName().replaceFirst("\\.[^.]+$", "");
        if (f == null) {
            tTitulo.setText(n >= 0 ? "#" + n : base);
        } else {
            tTitulo.setText("#" + f.numero + (f.titulo.isEmpty() ? "" : "  \u00B7  " + f.titulo));
        }
        List<String> lineas = f != null && !f.tarjetas.isEmpty() ? f.tarjetas
                : java.util.Collections.singletonList("Sin resumen para esta portada. Escríbelo en portadas.txt (en el PC) y súbelo con subir-contenido.");
        // Las tarjetas se crean una vez y se reutilizan: crear y medir vistas nuevas en cada portada
        // llevó el protector real a 5,6 % de CPU en el emulador.
        for (int i = 0; i < tarjetas.length; i++) {
            if (i < lineas.size()) { tarjetas[i].setText(lineas.get(i)); tarjetas[i].setVisibility(VISIBLE); }
            else tarjetas[i].setVisibility(GONE);
        }
        pilaTarjetas.animate().cancel();
        pilaTarjetas.setAlpha(0f);
        pilaTarjetas.animate().alpha(1f).setDuration(300).withLayer().start();
    }

    public void iniciar() {
        pintarClima(Clima.guardado(getContext()));
        archivos = listarPaginas();
        notas = Notas.leer(getContext());
        fichas = Resumenes.leer(getContext());
        fondo.setFps(FPS_FONDO);
        fondo.setAnimar(true);
        h.post(relojTic);
        h.post(climaTic);
        mostrarPagina(0);
        if (!pausado) h.postDelayed(paginaTic, CADA_PAGINA);
        h.post(notaTic);
        h.postDelayed(desplazarTic, CADA_DESPLAZAR);
    }

    public void detener() {
        h.removeCallbacksAndMessages(null);
        fondo.setAnimar(false);
        for (ImageView iv : paginas) {
            iv.animate().cancel();
            iv.setImageDrawable(null);
        }
    }

    public void siguientePagina() { h.removeCallbacks(paginaTic); mostrarPagina(indice + 1); if (!pausado) h.postDelayed(paginaTic, CADA_PAGINA); }

    public void paginaAnterior() { h.removeCallbacks(paginaTic); mostrarPagina(indice - 1); if (!pausado) h.postDelayed(paginaTic, CADA_PAGINA); }

    /** Páginas de la carpeta externa y de la interna (plan B de subir-contenido), sin repetir nombres. */
    private List<File> listarPaginas() {
        java.util.TreeMap<String, File> porNombre = new java.util.TreeMap<>();
        for (File dir : new File[]{getContext().getExternalFilesDir("comic"), new File(getContext().getFilesDir(), "comic")}) {
            File[] fs = dir == null ? null : dir.listFiles();
            if (fs == null) continue;
            for (File f : fs) {
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (f.isFile() && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp"))) {
                    porNombre.put(f.getName(), f);
                }
            }
        }
        return new ArrayList<>(porNombre.values());
    }

    private void mostrarPagina(int nuevo) {
        if (archivos.isEmpty()) {
            tPagina.setText("Sin portadas.\nSúbelas desde el PC con scripts/subir-contenido");
            tTitulo.setText("");
            for (TextView t : tarjetas) t.setVisibility(GONE);
            return;
        }
        indice = ((nuevo % archivos.size()) + archivos.size()) % archivos.size();
        int ancho = marco.getWidth() - marco.getPaddingLeft() - marco.getPaddingRight();
        int alto = marco.getHeight() - marco.getPaddingTop() - marco.getPaddingBottom();
        if (ancho <= 0 || alto <= 0) { // aún sin medir
            h.postDelayed(() -> mostrarPagina(indice), 300);
            return;
        }
        Bitmap bmp = decodificar(archivos.get(indice), ancho, alto);
        if (bmp == null) { // archivo dañado: se quita de la lista y se sigue
            archivos.remove(indice);
            if (!archivos.isEmpty()) mostrarPagina(indice);
            return;
        }
        tPagina.setText(archivos.size() > 1 ? (indice + 1) + " / " + archivos.size() : "");
        pintarResumen(archivos.get(indice));

        ImageView sale = paginas[visible];
        visible = 1 - visible;
        ImageView entra = paginas[visible];
        entra.animate().cancel();
        entra.setImageBitmap(bmp);

        // Página completa ajustada al marco (proporción de página de cómic: sin paneo, menos CPU).
        entra.animate().alpha(1f).setDuration(450).withLayer().start();
        sale.animate().alpha(0f).setDuration(450).withLayer().withEndAction(() -> sale.setImageDrawable(null)).start();
    }

    private Bitmap decodificar(File f, int anchoObjetivo, int altoObjetivo) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int muestra = 1;
            if (o.outWidth <= 0 || o.outHeight <= 0) throw new IllegalArgumentException("imagen inválida");
            while (o.outWidth / (muestra * 2) >= anchoObjetivo && o.outHeight / (muestra * 2) >= altoObjetivo) muestra *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = muestra;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        } catch (Throwable t) {
            Registro.error(getContext(), "No se pudo abrir la página " + f.getName(), t);
            return null;
        }
    }

    private void pintarReloj() {
        Date d = new Date();
        tHora.setText(Hud.hora(d));
        tFecha.setText(Hud.fecha(d));
    }

    private void pintarClima(Clima.Datos d) {
        fondo.setClima(d);
        tTemp.setText(d.temperaturaTexto());
        tDesc.setText(Clima.LUGAR + "\n" + (d.valido() ? d.resumen() : "sin datos del clima"));
    }

    private void siguienteNota() {
        if (notas.isEmpty()) return;
        indiceNota = (indiceNota + 1) % notas.size();
        tNota.setText(notas.get(indiceNota));
    }
}
