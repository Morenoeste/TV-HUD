#!/usr/bin/env bash
# Instala, en orden: Inicio HUD, ¿Qué ver? y Protector HUD; pone el inicio y el protector.
# Uso: scripts/instalar.sh [--desactivar-launcher-original]
#   --desactivar-launcher-original  desactiva (pm disable-user, reversible) el inicio de Google TV
#                                   si el botón Inicio sigue abriéndolo. restaurar.sh lo reactiva.
source "$(dirname "$0")/comun.sh"
DESACTIVAR=0
[ "${1:-}" = "--desactivar-launcher-original" ] && DESACTIVAR=1

conectar
[ -f "$(respaldo_inicial)/estado.txt" ] || { info "No hay punto de restauración: lo creo primero."; "$(dirname "$0")/respaldo.sh"; }
EST="$(respaldo_inicial)/estado.txt"
LOG="$RESPALDOS/instalacion-$(date +%Y%m%d-%H%M%S).log"
exec > >(tee -a "$LOG") 2>&1

mkdir -p "$DIR_APKS"
for apk in "${APKS[@]}"; do
  if [ ! -f "$DIR_APKS/$apk" ]; then
    info "Descargando $apk de la última compilación publicada…"
    curl -fL --retry 3 -o "$DIR_APKS/$apk" "$REPO_URL/releases/download/ultima/$apk" \
      || fallo "No pude descargar $apk. Compílalo con ./gradlew assembleDebug y cópialo en apks/."
  fi
done

for i in 0 1 2; do
  info "Instalando ${APKS[$i]} (${PAQUETES[$i]})…"
  a install -r "$DIR_APKS/${APKS[$i]}" || fallo "Falló la instalación de ${APKS[$i]}"
  echo "instalado_${PAQUETES[$i]}=si" >> "$EST"
done

info "Permisos de \"Continuar viendo\" (uso de apps y sesiones multimedia)…"
sh_tv appops set io.github.morenoeste.tvhud.inicio GET_USAGE_STATS allow || aviso "No se pudo dar acceso al uso."
sh_tv cmd notification allow_listener "$OYENTE_MEDIOS" || aviso "No se pudo habilitar el acceso a multimedia."
sh_tv pm grant io.github.morenoeste.tvhud.inicio com.android.providers.tv.permission.READ_EPG_DATA >/dev/null 2>&1 \
  || info "Watch Next: el sistema no concede READ_EPG_DATA (normal); se usan multimedia y apps recientes."
echo "permisos_continuar=si" >> "$EST"

info "Poniendo Inicio HUD como pantalla de inicio…"
R="$(sh_tv cmd package set-home-activity "$INICIO_COMPONENTE" 2>&1 || true)"
info "set-home-activity: ${R:-sin respuesta}"
if ! echo "$R" | grep -qi success; then
  aviso "set-home-activity no funcionó; pruebo con el rol HOME."
  sh_tv cmd role add-role-holder --user 0 android.app.role.HOME io.github.morenoeste.tvhud.inicio || aviso "Tampoco funcionó el rol HOME."
fi

if [ "$DESACTIVAR" = 1 ]; then
  for l in "${LAUNCHERS_ORIGINALES[@]}"; do
    if sh_tv pm list packages -e | grep -q "package:$l\$"; then
      info "Desactivando (reversible) $l…"
      sh_tv pm disable-user --user 0 "$l" && echo "desactivado_$l=si" >> "$EST"
    fi
  done
fi

info "Activando Protector HUD como protector de pantalla…"
sh_tv settings put secure screensaver_components "$PROTECTOR_COMPONENTE"
sh_tv settings put secure screensaver_enabled 1
echo "protector_puesto=si" >> "$EST"

sh_tv input keyevent KEYCODE_HOME
sleep 3
V="$(actividad_visible)"
info "Al pulsar Inicio se ve: $V"
case "$V" in
  *tvhud.inicio*) info "Listo: el botón Inicio abre Inicio HUD." ; echo "inicio_ok=si" >> "$EST" ;;
  *) aviso "El sistema sigue abriendo su inicio de fábrica (Android TV/Google TV ignora a veces el inicio elegido)."
     aviso "Solución reversible: scripts/instalar.sh --desactivar-launcher-original (restaurar.sh lo reactiva)." ;;
esac
a exec-out screencap -p > "$RESPALDOS/captura-despues.png" 2>/dev/null || true
info "Registro de esta instalación: $LOG"
