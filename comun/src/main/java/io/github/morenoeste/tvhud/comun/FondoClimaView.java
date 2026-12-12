package io.github.morenoeste.tvhud.comun;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

/**
 * Fondo animado dibujado por código (sin imágenes) según el clima de La Ceja:
 * cielo de día/noche, sol o luna con estrellas, nubes, niebla, lluvia y rayos.
 * Lleva una telaraña sutil en la esquina y líneas de HUD.
 */
public class FondoClimaView extends View {

    /** Cuadros por segundo: 0 = estático (se redibuja solo cada minuto o al cambiar el clima). */
    private int fps = 20;
    private static final long REDIBUJO_ESTATICO_MS = 60_000;

    private Clima.Escena escena = Clima.Escena.NUBLADO;
    private boolean deDia = true;
    private boolean animar = true;

    private final Paint pCielo = new Paint();
    private final Paint pAstro = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pNube = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pLluvia = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pEstrella = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pRed = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pHud = new Paint();
    private final Paint pRayo = new Paint();
    private final Paint pNiebla = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pVineta = new Paint();

    private final Random azar = new Random(20);
    private float[] gotas = new float[0];      // x, y, velocidad, largo
    private float[] estrellas = new float[0];  // x, y, radio, fase
    private float[] nubes = new float[0];      // x, y, ancho, velocidad
    private final Path telarana = new Path();

    private long ultimoCuadro = 0;
    private Bitmap capa;
    private final Rect destinoCapa = new Rect();
    private final Paint pCapa = new Paint(Paint.FILTER_BITMAP_FLAG);
    private long finRayo = 0;
    private long proximoRayo = 0;

    public FondoClimaView(Context c) { this(c, null); }

    public FondoClimaView(Context c, AttributeSet a) {
        super(c, a);
        pLluvia.setStrokeWidth(Hud.dp(c, 1.6f));
        pLluvia.setStrokeCap(Paint.Cap.ROUND);
        pRed.setStyle(Paint.Style.STROKE);
        pRed.setStrokeWidth(Hud.dp(c, 1.2f));
        pRed.setColor(Color.argb(38, 255, 255, 255));
        pHud.setColor(Color.argb(10, 127, 227, 255));
        pRayo.setColor(Color.WHITE);
    }

    public void setClima(Clima.Datos d) {
        Clima.Escena nueva = d.valido() ? d.escena() : Clima.Escena.NUBLADO;
        boolean dia = d.valido() ? d.esDeDia : esHoraDeDia();
        if (nueva != escena || dia != deDia) {
            escena = nueva;
            deDia = dia;
            prepararPinturas();
            prepararParticulas();
            invalidate();
        }
    }

    /** Detiene del todo el dibujo periódico (app en segundo plano). */
    public void setAnimar(boolean animar) {
        this.animar = animar;
        removeCallbacks(redibujo);
        if (animar) invalidate();
    }

    /** Fija la animación: 20 fps con uso, pocos o 0 (estático) en reposo para bajar la CPU. */
    public void setFps(int fps) {
        if (this.fps == fps) return;
        this.fps = Math.max(0, fps);
        ultimoCuadro = 0;
        removeCallbacks(redibujo);
        invalidate();
    }

    public int getFps() { return fps; }

    /** Vuelve a pintar las capas fijas (tras cambiar de tema). */
    public void refrescarTema() {
        prepararPinturas();
        prepararCapa();
        invalidate();
    }

    private final Runnable redibujo = this::invalidate;

    private static boolean esHoraDeDia() {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return h >= 6 && h < 18;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        prepararPinturas();
        prepararParticulas();
        prepararTelarana(w, h);
        prepararCapa();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(redibujo);
        super.onDetachedFromWindow();
    }

    /**
     * Viñeta, telaraña, líneas de HUD y (tema cómic) trama de puntos se pintan una sola vez
     * en un mapa de bits a media resolución; cada cuadro solo lo copia (menos CPU).
     */
    private void prepararCapa() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        int cw = Math.max(1, w / 2), ch = Math.max(1, h / 2);
        if (capa == null || capa.getWidth() != cw || capa.getHeight() != ch) {
            capa = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
        }
        capa.eraseColor(Color.TRANSPARENT);
        Canvas cc = new Canvas(capa);
        cc.scale(0.5f, 0.5f);
        Tema t = Tema.actual();
        if (t.comic) {
            Paint tinte = new Paint();
            tinte.setColor(Color.argb(70, 200, 20, 30));
            cc.drawRect(0, 0, w, h, tinte);
            Paint punto = new Paint(Paint.ANTI_ALIAS_FLAG);
            punto.setColor(Color.argb(46, 0, 0, 0));
            float paso = Hud.dp(getContext(), 9);
            for (float y = 0, fila = 0; y < h; y += paso, fila++) {
                for (float x = (fila % 2) * paso / 2f; x < w; x += paso) {
                    // Puntos más grandes hacia abajo a la derecha, como trama de imprenta.
                    float r = paso * 0.12f + paso * 0.22f * ((x / w + y / h) / 2f);
                    cc.drawCircle(x, y, r, punto);
                }
            }
            pRed.setColor(Color.argb(150, 10, 10, 10));
            pRed.setStrokeWidth(Hud.dp(getContext(), 2.2f));
        } else {
            cc.drawRect(0, 0, w, h, pVineta);
            pRed.setColor(Color.argb(46, 255, 255, 255));
            pRed.setStrokeWidth(Hud.dp(getContext(), 1.2f));
            int paso = Hud.dp(getContext(), 4);
            for (int y = 0; y < h; y += paso * 2) cc.drawRect(0, y, w, y + 1, pHud);
        }
        cc.drawPath(telarana, pRed);
        destinoCapa.set(0, 0, w, h);
    }

    private void prepararPinturas() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        int arriba, abajo;
        if (deDia) {
            switch (escena) {
                case DESPEJADO: arriba = 0xFF1E5BD8; abajo = 0xFF7EC8F2; break;
                case NUBLADO:   arriba = 0xFF3E5677; abajo = 0xFF8EA3BD; break;
                case NIEBLA:    arriba = 0xFF6F7C8C; abajo = 0xFFB8C2CC; break;
                case LLOVIZNA:  arriba = 0xFF35475F; abajo = 0xFF73869C; break;
                case LLUVIA:    arriba = 0xFF243246; abajo = 0xFF56667A; break;
                default:        arriba = 0xFF141B2A; abajo = 0xFF3A4458; break;
            }
        } else {
            switch (escena) {
                case DESPEJADO: arriba = 0xFF050B1F; abajo = 0xFF1B2A55; break;
                case NUBLADO:   arriba = 0xFF0B1020; abajo = 0xFF262F45; break;
                case NIEBLA:    arriba = 0xFF141A24; abajo = 0xFF39424F; break;
                default:        arriba = 0xFF06080F; abajo = 0xFF1C2230; break;
            }
        }
        pCielo.setShader(new LinearGradient(0, 0, 0, h, arriba, abajo, Shader.TileMode.CLAMP));
        float r = Math.max(w, h) * 0.35f;
        if (deDia) {
            pAstro.setShader(new RadialGradient(w * 0.82f, h * 0.18f, r,
                    new int[]{0xFFFFF4C2, 0x66FFD36B, 0x00FFD36B}, new float[]{0f, 0.25f, 1f},
                    Shader.TileMode.CLAMP));
        } else {
            pAstro.setShader(new RadialGradient(w * 0.82f, h * 0.18f, r * 0.5f,
                    new int[]{0xFFE8EEFF, 0x33AFC3FF, 0x00AFC3FF}, new float[]{0f, 0.12f, 1f},
                    Shader.TileMode.CLAMP));
        }
        // Viñeta roja/azul muy suave a los lados (tema arácnido sin logotipos).
        pVineta.setShader(new LinearGradient(0, 0, w, 0,
                new int[]{Color.argb(70, 226, 54, 54), Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(70, 43, 108, 255)},
                new float[]{0f, 0.25f, 0.75f, 1f}, Shader.TileMode.CLAMP));
        boolean oscura = escena == Clima.Escena.TORMENTA || escena == Clima.Escena.LLUVIA;
        pNube.setFilterBitmap(true);
        pNube.setAlpha(deDia ? 150 : 90);
        pNube.setColorFilter(oscura ? new android.graphics.LightingColorFilter(0x5A6070, 0) : null);
        pNiebla.setColor(Color.argb(deDia ? 60 : 40, 220, 226, 232));
        pLluvia.setColor(Color.argb(deDia ? 150 : 110, 200, 220, 255));
        pEstrella.setColor(Color.WHITE);
    }

    private void prepararParticulas() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        int nGotas;
        switch (escena) {
            case LLOVIZNA: nGotas = 50; break;
            case LLUVIA: nGotas = 110; break;
            case TORMENTA: nGotas = 150; break;
            default: nGotas = 0;
        }
        gotas = new float[nGotas * 4];
        for (int i = 0; i < nGotas; i++) {
            gotas[i * 4] = azar.nextFloat() * w;
            gotas[i * 4 + 1] = azar.nextFloat() * h;
            gotas[i * 4 + 2] = h * (escena == Clima.Escena.LLOVIZNA ? 0.5f : 0.9f) * (0.7f + azar.nextFloat() * 0.6f);
            gotas[i * 4 + 3] = Hud.dp(getContext(), escena == Clima.Escena.LLOVIZNA ? 8 : 18) * (0.6f + azar.nextFloat());
        }
        int nEstrellas = (!deDia && (escena == Clima.Escena.DESPEJADO || escena == Clima.Escena.NUBLADO)) ? 90 : 0;
        estrellas = new float[nEstrellas * 4];
        for (int i = 0; i < nEstrellas; i++) {
            estrellas[i * 4] = azar.nextFloat() * w;
            estrellas[i * 4 + 1] = azar.nextFloat() * h * 0.65f;
            estrellas[i * 4 + 2] = Hud.dp(getContext(), 0.6f + azar.nextFloat() * 1.4f);
            estrellas[i * 4 + 3] = azar.nextFloat() * 6.28f;
        }
        int nNubes;
        switch (escena) {
            case DESPEJADO: nNubes = 2; break;
            case NIEBLA: nNubes = 3; break;
            default: nNubes = 5;
        }
        nubes = new float[nNubes * 4];
        for (int i = 0; i < nNubes; i++) {
            nubes[i * 4] = azar.nextFloat() * w;
            nubes[i * 4 + 1] = h * (0.10f + azar.nextFloat() * 0.30f);
            nubes[i * 4 + 2] = w * (0.18f + azar.nextFloat() * 0.22f);
            nubes[i * 4 + 3] = w * (0.004f + azar.nextFloat() * 0.01f);
        }
    }

    private void prepararTelarana(int w, int h) {
        telarana.reset();
        float cx = 0, cy = 0;
        float radio = Math.min(w, h) * 0.42f;
        int rayos = 7;
        for (int i = 0; i <= rayos; i++) {
            double ang = Math.toRadians(90.0 * i / rayos);
            telarana.moveTo(cx, cy);
            telarana.lineTo(cx + (float) Math.cos(ang) * radio, cy + (float) Math.sin(ang) * radio);
        }
        for (int anillo = 1; anillo <= 6; anillo++) {
            float r = radio * anillo / 6f;
            for (int i = 0; i < rayos; i++) {
                double a1 = Math.toRadians(90.0 * i / rayos), a2 = Math.toRadians(90.0 * (i + 1) / rayos);
                float x1 = (float) Math.cos(a1) * r, y1 = (float) Math.sin(a1) * r;
                float x2 = (float) Math.cos(a2) * r, y2 = (float) Math.sin(a2) * r;
                double am = (a1 + a2) / 2;
                float hund = r * 0.82f;
                if (i == 0) telarana.moveTo(x1, y1);
                telarana.quadTo((float) Math.cos(am) * hund, (float) Math.sin(am) * hund, x2, y2);
            }
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        long ahora = SystemClock.uptimeMillis();
        float dt = ultimoCuadro == 0 ? 0f : Math.min(0.1f, (ahora - ultimoCuadro) / 1000f);
        ultimoCuadro = ahora;
        if (!animar) dt = 0f;

        c.drawRect(0, 0, w, h, pCielo);

        if (escena == Clima.Escena.DESPEJADO || escena == Clima.Escena.NUBLADO) {
            c.drawRect(0, 0, w, h, pAstro);
        }
        for (int i = 0; i < estrellas.length; i += 4) {
            float brillo = 0.5f + 0.5f * (float) Math.sin(ahora / 900.0 + estrellas[i + 3]);
            pEstrella.setAlpha((int) (60 + 180 * brillo));
            c.drawCircle(estrellas[i], estrellas[i + 1], estrellas[i + 2], pEstrella);
        }
        for (int i = 0; i < nubes.length; i += 4) {
            nubes[i] += nubes[i + 3] * dt;
            float ancho = nubes[i + 2];
            if (nubes[i] - ancho > w) nubes[i] = -ancho;
            dibujarNube(c, nubes[i], nubes[i + 1], ancho);
        }
        if (escena == Clima.Escena.NIEBLA) {
            for (int b = 0; b < 4; b++) {
                float y = h * (0.35f + b * 0.16f);
                float desp = (float) Math.sin(ahora / 7000.0 + b) * w * 0.05f;
                c.drawRoundRect(-w * 0.1f + desp, y, w * 1.1f + desp, y + h * 0.12f, h * 0.06f, h * 0.06f, pNiebla);
            }
        }
        for (int i = 0; i < gotas.length; i += 4) {
            gotas[i + 1] += gotas[i + 2] * dt;
            gotas[i] -= gotas[i + 2] * 0.12f * dt;
            if (gotas[i + 1] > h) { gotas[i + 1] = -gotas[i + 3]; gotas[i] = azar.nextFloat() * w * 1.1f; }
            if (gotas[i] < 0) gotas[i] += w;
            float largo = gotas[i + 3];
            c.drawLine(gotas[i], gotas[i + 1], gotas[i] + largo * 0.12f, gotas[i + 1] + largo, pLluvia);
        }
        if (escena == Clima.Escena.TORMENTA && animar && fps > 0) {
            if (ahora > proximoRayo) {
                finRayo = ahora + 120 + azar.nextInt(120);
                proximoRayo = ahora + 6000 + azar.nextInt(9000);
            }
            if (ahora < finRayo) {
                pRayo.setAlpha(70 + azar.nextInt(60));
                c.drawRect(0, 0, w, h, pRayo);
            }
        }

        if (capa != null) c.drawBitmap(capa, null, destinoCapa, pCapa);

        if (animar) {
            removeCallbacks(redibujo);
            if (fps > 0) postDelayed(redibujo, 1000L / fps);
            else postDelayed(redibujo, REDIBUJO_ESTATICO_MS);
        }
    }

    /** Nube de bordes suaves pintada una vez (degradados radiales) y reutilizada escalada. */
    private static Bitmap spriteNube;
    private final android.graphics.RectF rNube = new android.graphics.RectF();

    private static synchronized Bitmap spriteNube() {
        if (spriteNube == null) {
            int w = 384, h = 192;
            spriteNube = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cc = new Canvas(spriteNube);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            // {x, y, radio} relativos al ancho; cada círculo cabe entero (sin bordes rectos recortados).
            float[][] bolas = {{0.25f, 0.55f * h / w, 0.20f}, {0.42f, 0.45f * h / w, 0.22f},
                    {0.58f, 0.45f * h / w, 0.22f}, {0.75f, 0.55f * h / w, 0.20f}};
            for (float[] b : bolas) {
                float cx = b[0] * w, cy = b[1] * w, r = b[2] * w;
                p.setShader(new RadialGradient(cx, cy, r, new int[]{0xB0FFFFFF, 0x60FFFFFF, 0x00FFFFFF},
                        new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                cc.drawCircle(cx, cy, r, p);
            }
        }
        return spriteNube;
    }

    private void dibujarNube(Canvas c, float x, float y, float ancho) {
        float alto = ancho * 0.5f;
        rNube.set(x - ancho * 0.5f, y - alto * 0.5f, x + ancho * 0.5f, y + alto * 0.5f);
        c.drawBitmap(spriteNube(), null, rNube, pNube);
    }
}
