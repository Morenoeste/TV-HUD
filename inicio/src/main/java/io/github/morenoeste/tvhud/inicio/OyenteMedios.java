package io.github.morenoeste.tvhud.inicio;

import android.service.notification.NotificationListenerService;

/**
 * No lee notificaciones: existe solo porque Android exige un "oyente de notificaciones" habilitado
 * para poder ver las sesiones multimedia activas (Spotify, YouTube, Netflix…) en "Continuar viendo".
 * scripts/instalar lo habilita con adb y scripts/restaurar lo deja como estaba.
 */
public class OyenteMedios extends NotificationListenerService {
}
