package io.github.morenoeste.tvhud.inicio;

import android.app.AppOpsManager;
import android.app.PendingIntent;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.media.tv.TvContract;
import android.os.Process;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.morenoeste.tvhud.comun.Registro;

/**
 * Fila "Continuar viendo": las últimas 10 actividades de todas las apps, combinando tres fuentes
 * que un launcher de terceros SÍ puede leer sin root:
 * <ol>
 *   <li><b>Sesiones multimedia</b> (MediaSession) de lo que suena o está en pausa: Spotify, YouTube,
 *       Netflix, Max, Disney+… mientras la app mantiene su sesión. Requiere el permiso de acceso a
 *       notificaciones (lo concede scripts/instalar con adb).</li>
 *   <li><b>Watch Next</b> de Android TV (TvContract.WatchNextPrograms). En Android 11 el sistema solo
 *       entrega las filas de otras apps a launchers con ACCESS_ALL_EPG_DATA (firma del sistema):
 *       normalmente vendrá vacío; se intenta por si el fabricante lo permite.</li>
 *   <li><b>Apps recientes</b> (UsageStats): la última vez que se abrió cada app. Requiere el permiso de
 *       acceso al uso (lo concede scripts/instalar con adb). Al abrirla, cada app muestra su propio
 *       "seguir viendo" con el título exacto.</li>
 * </ol>
 */
public final class ContinuarViendo {

    public enum Origen { MEDIO, WATCH_NEXT, RECIENTE }

    public static final class Entrada {
        public final String paquete;
        public final String titulo;     // p. ej. nombre del episodio o canción (puede ser null)
        public final String subtitulo;  // p. ej. artista o "Reanudar"
        public final long cuando;
        public final Origen origen;
        public Intent intent;               // abrir directamente
        public PendingIntent pendiente;     // actividad de la sesión multimedia

        public Entrada(String paquete, String titulo, String subtitulo, long cuando, Origen origen) {
            this.paquete = paquete;
            this.titulo = titulo;
            this.subtitulo = subtitulo;
            this.cuando = cuando;
            this.origen = origen;
        }

        @Override public String toString() { return origen + ":" + paquete + ":" + titulo + "@" + cuando; }
    }

    /** Estado de los permisos, para avisar en pantalla qué falta. */
    public static final class Estado {
        public boolean usoPermitido, mediosPermitidos, watchNextLegible;
    }

    /** Hasta 10 tarjetas en una cinta con desplazamiento lateral (antes 5). */
    public static final int MAXIMO = 10;
    private static final long VENTANA_RECIENTES = 14L * 24 * 3600 * 1000;

    private ContinuarViendo() {}

    /**
     * Junta las fuentes: una entrada por app (la más reciente, y a igual tiempo gana
     * multimedia &gt; Watch Next &gt; reciente), sin las apps excluidas, de la más reciente a la más
     * antigua, como máximo {@code max}. Lógica pura: se prueba en test/ sin TV.
     */
    public static List<Entrada> combinar(Collection<Entrada> medios, Collection<Entrada> watchNext,
                                         Collection<Entrada> recientes, Set<String> excluidos, int max) {
        Map<String, Entrada> porPaquete = new HashMap<>();
        List<Entrada> todas = new ArrayList<>();
        if (medios != null) todas.addAll(medios);
        if (watchNext != null) todas.addAll(watchNext);
        if (recientes != null) todas.addAll(recientes);
        for (Entrada e : todas) {
            if (e == null || e.paquete == null || (excluidos != null && excluidos.contains(e.paquete))) continue;
            Entrada previa = porPaquete.get(e.paquete);
            if (previa == null || mejor(e, previa)) {
                // Si la entrada reciente gana por tiempo pero la de multimedia trae título, conserva el título.
                if (previa != null && e.titulo == null && previa.titulo != null) {
                    Entrada fusion = new Entrada(e.paquete, previa.titulo, previa.subtitulo, e.cuando, previa.origen);
                    fusion.intent = previa.intent != null ? previa.intent : e.intent;
                    fusion.pendiente = previa.pendiente;
                    e = fusion;
                }
                porPaquete.put(e.paquete, e);
            } else if (previa.titulo == null && e.titulo != null) {
                Entrada fusion = new Entrada(previa.paquete, e.titulo, e.subtitulo, previa.cuando, e.origen);
                fusion.intent = e.intent != null ? e.intent : previa.intent;
                fusion.pendiente = e.pendiente;
                porPaquete.put(e.paquete, fusion);
            }
        }
        List<Entrada> lista = new ArrayList<>(porPaquete.values());
        Collections.sort(lista, (a, b) -> {
            int c = Long.compare(b.cuando, a.cuando);
            return c != 0 ? c : a.origen.ordinal() - b.origen.ordinal();
        });
        return new ArrayList<>(lista.subList(0, Math.min(Math.max(0, max), lista.size())));
    }

    private static boolean mejor(Entrada a, Entrada b) {
        if (a.cuando != b.cuando) return a.cuando > b.cuando;
        return a.origen.ordinal() < b.origen.ordinal();
    }

    // ------------------------------------------------------------------ lectores (en el TV)

    public static Estado estado(Context ctx) {
        Estado e = new Estado();
        try {
            AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            e.usoPermitido = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(),
                    ctx.getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (Exception ignorado) {
            e.usoPermitido = false;
        }
        String oyentes = android.provider.Settings.Secure.getString(ctx.getContentResolver(), "enabled_notification_listeners");
        e.mediosPermitidos = oyentes != null && oyentes.contains(ctx.getPackageName());
        return e;
    }

    public static List<Entrada> leer(Context ctx, Set<String> lanzables, Set<String> excluidos, Estado estado) {
        List<Entrada> medios = leerMedios(ctx);
        List<Entrada> wn = leerWatchNext(ctx, estado);
        List<Entrada> rec = leerRecientes(ctx, lanzables);
        return combinar(medios, wn, rec, excluidos, MAXIMO);
    }

    static List<Entrada> leerMedios(Context ctx) {
        List<Entrada> lista = new ArrayList<>();
        try {
            MediaSessionManager msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            List<MediaController> ctrls = msm.getActiveSessions(new ComponentName(ctx, OyenteMedios.class));
            long ahora = System.currentTimeMillis();
            for (MediaController mc : ctrls) {
                MediaMetadata md = mc.getMetadata();
                PlaybackState ps = mc.getPlaybackState();
                String titulo = null, sub = null;
                if (md != null) {
                    titulo = primero(md, MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_TITLE);
                    sub = primero(md, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ARTIST,
                            MediaMetadata.METADATA_KEY_ALBUM);
                }
                boolean sonando = ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
                long cuando = sonando ? ahora : (ps != null && ps.getLastPositionUpdateTime() > 0
                        ? ahora - Math.max(0, android.os.SystemClock.elapsedRealtime() - ps.getLastPositionUpdateTime())
                        : ahora - 60_000);
                Entrada e = new Entrada(mc.getPackageName(), titulo, sonando ? "Reproduciendo" + (sub != null ? " · " + sub : "")
                        : (sub != null ? sub : "En pausa"), cuando, Origen.MEDIO);
                e.pendiente = mc.getSessionActivity();
                lista.add(e);
            }
        } catch (SecurityException se) {
            // Sin permiso de notificaciones: se avisa en pantalla.
        } catch (Exception ex) {
            Registro.error(ctx, "Continuar viendo: sesiones multimedia", ex);
        }
        return lista;
    }

    private static String primero(MediaMetadata md, String... claves) {
        for (String k : claves) {
            CharSequence v = md.getText(k);
            if (!TextUtils.isEmpty(v)) return v.toString();
        }
        return null;
    }

    static List<Entrada> leerWatchNext(Context ctx, Estado estado) {
        List<Entrada> lista = new ArrayList<>();
        String[] proy = {
                TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME,
                TvContract.WatchNextPrograms.COLUMN_TITLE,
                TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE,
                TvContract.WatchNextPrograms.COLUMN_INTENT_URI,
                TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,
        };
        try (Cursor c = ctx.getContentResolver().query(TvContract.WatchNextPrograms.CONTENT_URI, proy, null, null,
                TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS + " DESC")) {
            if (estado != null) estado.watchNextLegible = c != null;
            while (c != null && c.moveToNext() && lista.size() < 20) {
                String paq = c.getString(0);
                if (paq == null || paq.equals(ctx.getPackageName())) continue;
                String sub = c.getString(2);
                Entrada e = new Entrada(paq, c.getString(1), TextUtils.isEmpty(sub) ? "Reanudar" : sub, c.getLong(4), Origen.WATCH_NEXT);
                String uri = c.getString(3);
                if (uri != null) {
                    try { e.intent = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME); } catch (Exception ignorado) { /* sin intent */ }
                }
                lista.add(e);
            }
        } catch (Exception ex) {
            // SecurityException / proveedor ausente: es lo normal sin permisos de sistema.
            if (estado != null) estado.watchNextLegible = false;
        }
        return lista;
    }

    static List<Entrada> leerRecientes(Context ctx, Set<String> lanzables) {
        List<Entrada> lista = new ArrayList<>();
        try {
            UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
            long ahora = System.currentTimeMillis();
            UsageEvents ev = usm.queryEvents(ahora - VENTANA_RECIENTES, ahora);
            Map<String, Long> ultimo = new HashMap<>();
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev != null && ev.hasNextEvent()) {
                ev.getNextEvent(e);
                if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                    String p = e.getPackageName();
                    if (lanzables == null || lanzables.contains(p)) ultimo.put(p, e.getTimeStamp());
                }
            }
            for (Map.Entry<String, Long> m : ultimo.entrySet()) {
                lista.add(new Entrada(m.getKey(), null, null, m.getValue(), Origen.RECIENTE));
            }
        } catch (Exception ex) {
            Registro.error(ctx, "Continuar viendo: apps recientes", ex);
        }
        return lista;
    }

    /** Paquetes que nunca van en la fila: este inicio, launchers, ajustes y utilidades del sistema. */
    public static Set<String> excluidosPorDefecto(String propio) {
        Set<String> s = new HashSet<>();
        s.add(propio);
        Collections.addAll(s, InicioActivity.LAUNCHERS_ORIGINALES);
        Collections.addAll(s, "com.android.tv.settings", "com.android.settings", "com.android.systemui",
                "com.google.android.tungsten.setupwraith", "com.google.android.katniss",
                "io.github.morenoeste.tvhud.protector", "com.android.vending", "com.google.android.apps.tv.dreamx");
        return s;
    }
}
