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
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import io.github.morenoeste.tvhud.comun.Clima;
import io.github.morenoeste.tvhud.comun.FondoClimaView;
import io.github.morenoeste.tvhud.comun.Hud;
import io.github.morenoeste.tvhud.comun.Notas;
import io.github.morenoeste.tvhud.comun.Registro;

/**
 * HUD del protector: reloj y clima a la izquierda, página de cómic a la derecha
 * (desplazamiento lento de arriba abajo en páginas altas) y notas abajo.
 * Las páginas se leen de /sdcard/Android/data/&lt;paquete&gt;/files/comic/ (jpg, png, webp),
 * en orden alfabético. No van en el repositorio: se suben desde el PC.
 */
public class VistaProtector extends FrameLayout {

    private static final long CADA_PAGINA = 25_000;
    private static final long CADA_RELOJ = 10_000;
    private static final long CADA_CLIMA = 20 * 60_000;
    private static final long CADA_NOTA = 15_000;
    private static final long CADA_DESPLAZAR = 60_000; // contra quemado de pantalla

    private final Handler h = new Handler(Looper.getMainLooper());
    private final FondoClimaView fondo;
    private final LinearLayout hud;
    private final TextView tHora, tFecha, tTemp, tDesc, tNota, tPagina;
    private final ImageView[] paginas = new ImageView[2];
    private int visible = 0;
    private final FrameLayout marco;

    private List<File> archivos = new ArrayList<>();
    private int indice = -1;
    private List<String> notas = new ArrayList<>();
    private int indiceNota = -1;
    private int paso = 0;
    private android.animation.ValueAnimator paneo;

    private final Runnable relojTic = new Runnable() {
        @Override public void run() { pintarReloj(); h.postDelayed(this, CADA_RELOJ); }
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

        tHora = Hud.texto(c, 96, Hud.TEXTO, true);
        tFecha = Hud.texto(c, 22, Hud.TEXTO, false);
        izq.addView(tHora);
        izq.addView(tFecha);

        LinearLayout clima = new LinearLayout(c);
        clima.setOrientation(LinearLayout.HORIZONTAL);
        clima.setGravity(Gravity.CENTER_VERTICAL);
        clima.setBackground(Hud.panel(c));
        int p = Hud.dp(c, 14);
        clima.setPadding(p + p, p, p + p, p);
        tTemp = Hud.texto(c, 40, Hud.TEXTO, true);
        tDesc = Hud.texto(c, 15, Hud.TEXTO_SUAVE, false);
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
        TextView et = Hud.texto(c, 12, Hud.ROJO, true);
        et.setText("NOTAS");
        et.setLetterSpacing(0.2f);
        tNota = Hud.texto(c, 18, Hud.TEXTO, false);
        tNota.setMaxLines(3);
        tNota.setEllipsize(TextUtils.TruncateAt.END);
        notasPanel.addView(et);
        notasPanel.addView(tNota);
        LinearLayout.LayoutParams lpN = new LinearLayout.LayoutParams(-1, -2);
        lpN.topMargin = Hud.dp(c, 12);
        lpN.rightMargin = Hud.dp(c, 32);
        izq.addView(notasPanel, lpN);

        // Columna derecha: página de cómic dentro de un marco de cristal.
        marco = new FrameLayout(c);
        marco.setBackground(Hud.panel(c, Color.argb(110, 5, 8, 20), Hud.BORDE, 2));
        int pm = Hud.dp(c, 8);
        marco.setPadding(pm, pm, pm, pm);
        marco.setClipToPadding(true);
        marco.setClipChildren(true);
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int anchoMarco = Math.round(dm.widthPixels * 0.36f);
        hud.addView(marco, new LinearLayout.LayoutParams(anchoMarco, -1));
        for (int i = 0; i < 2; i++) {
            ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.MATRIX);
            iv.setAlpha(0f);
            marco.addView(iv, new LayoutParams(-1, -1));
            paginas[i] = iv;
        }
        tPagina = Hud.texto(c, 15, Hud.TEXTO_SUAVE, false);
        tPagina.setGravity(Gravity.CENTER);
        tPagina.setPadding(p, p, p, p);
        marco.addView(tPagina, new LayoutParams(-1, -2, Gravity.BOTTOM));
    }

    public void iniciar() {
        pintarClima(Clima.guardado(getContext()));
        archivos = listarPaginas();
        notas = Notas.leer(getContext());
        fondo.setAnimar(true);
        h.post(relojTic);
        h.post(climaTic);
        h.post(paginaTic);
        h.post(notaTic);
        h.postDelayed(desplazarTic, CADA_DESPLAZAR);
    }

    public void detener() {
        h.removeCallbacksAndMessages(null);
        fondo.setAnimar(false);
        if (paneo != null) paneo.cancel();
        for (ImageView iv : paginas) {
            iv.animate().cancel();
            iv.setImageDrawable(null);
        }
    }

    public void siguientePagina() { h.removeCallbacks(paginaTic); mostrarPagina(indice + 1); h.postDelayed(paginaTic, CADA_PAGINA); }

    public void paginaAnterior() { h.removeCallbacks(paginaTic); mostrarPagina(indice - 1); h.postDelayed(paginaTic, CADA_PAGINA); }

    private List<File> listarPaginas() {
        List<File> lista = new ArrayList<>();
        File dir = getContext().getExternalFilesDir("comic");
        File[] fs = dir == null ? null : dir.listFiles();
        if (fs != null) {
            Arrays.sort(fs);
            for (File f : fs) {
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (f.isFile() && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp"))) lista.add(f);
            }
        }
        return lista;
    }

    private void mostrarPagina(int nuevo) {
        if (archivos.isEmpty()) {
            tPagina.setText("Sin páginas de cómic.\nSúbelas desde el PC con scripts/subir-contenido");
            return;
        }
        indice = ((nuevo % archivos.size()) + archivos.size()) % archivos.size();
        int ancho = marco.getWidth() - marco.getPaddingLeft() - marco.getPaddingRight();
        int alto = marco.getHeight() - marco.getPaddingTop() - marco.getPaddingBottom();
        if (ancho <= 0 || alto <= 0) { // aún sin medir
            h.postDelayed(() -> mostrarPagina(indice), 300);
            return;
        }
        Bitmap bmp = decodificar(archivos.get(indice), ancho);
        if (bmp == null) return;
        tPagina.setText(archivos.size() > 1 ? (indice + 1) + " / " + archivos.size() : "");

        ImageView sale = paginas[visible];
        visible = 1 - visible;
        ImageView entra = paginas[visible];
        entra.animate().cancel();
        entra.setImageBitmap(bmp);

        // Escala al ancho del marco; si la página es más alta, se desplaza despacio hacia abajo.
        float escala = (float) ancho / bmp.getWidth();
        float altoEsc = bmp.getHeight() * escala;
        android.graphics.Matrix mx = new android.graphics.Matrix();
        mx.setScale(escala, escala);
        float y0 = altoEsc < alto ? (alto - altoEsc) / 2f : 0f;
        mx.postTranslate(0, y0);
        entra.setImageMatrix(mx);
        entra.animate().alpha(1f).setDuration(900).start();
        if (paneo != null) paneo.cancel();
        paneo = null;
        if (altoEsc > alto) {
            // Paneo vertical animando la matriz (mover la vista recortaría la imagen).
            final float recorrido = altoEsc - alto;
            paneo = android.animation.ValueAnimator.ofFloat(0f, -recorrido);
            paneo.setDuration(CADA_PAGINA - 2500);
            paneo.setStartDelay(1500);
            paneo.setInterpolator(new android.view.animation.LinearInterpolator());
            paneo.addUpdateListener(a -> {
                android.graphics.Matrix m2 = new android.graphics.Matrix();
                m2.setScale(escala, escala);
                m2.postTranslate(0, (float) a.getAnimatedValue());
                entra.setImageMatrix(m2);
            });
            paneo.start();
        }
        sale.animate().alpha(0f).setDuration(900).withEndAction(() -> sale.setImageDrawable(null)).start();
    }

    private Bitmap decodificar(File f, int anchoObjetivo) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int muestra = 1;
            while (o.outWidth / (muestra * 2) >= anchoObjetivo) muestra *= 2;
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
        tNota.setAlpha(0f);
        tNota.setText(notas.get(indiceNota));
        tNota.animate().alpha(1f).setDuration(500).start();
    }
}
