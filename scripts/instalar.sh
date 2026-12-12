#!/usr/bin/env bash
# Instala, en orden: Inicio HUD, ¿Qué ver? y Protector HUD; pone el inicio y el protector.
# Uso: scripts/instalar.sh [--modo auto|a|b]
#   auto (por defecto): prueba A y, si el botón Inicio no abre el HUD, pasa sola a B.
#   a: desactiva (pm disable-user, reversible) el inicio de Google TV y su asistente (setupwraith),
#      así Inicio HUD queda como único inicio.
#   b: no toca el inicio de Google TV; un servicio de accesibilidad de Inicio HUD abre el HUD
#      cuando se pulsa Inicio.
#   Si ninguna funciona, deja el TV con su inicio de fábrica (el HUD se abre desde Apps).
#   restaurar.sh deshace todo. (--desactivar-launcher-original se acepta como sinónimo de auto.)
source "$(dirname "$0")/comun.sh"
MODO=auto
while [ $# -gt 0 ]; do
  case "$1" in
    --modo) MODO="${2:-auto}"; shift 2 ;;
    --desactivar-launcher-original) MODO=auto; shift ;;
    *) fallo "Opción desconocida: $1" ;;
  esac
done
case "$MODO" in auto|a|b) ;; *) fallo "--modo debe ser auto, a o b" ;; esac

conectar
[ -f "$(respaldo_inicial)/estado.txt" ] || { info "No hay punto de restauración: lo creo primero."; "$(dirname "$0")/respaldo.sh"; }
EST="$(respaldo_inicial)/estado.txt"
LOG="$RESPALDOS/instalacion-$(date +%Y%m%d-%H%M%S).log"
exec > >(tee -a "$LOG") 2>&1

mkdir -p "$DIR_APKS"
for apk in "${APKS[@]}"; do
  # Sin TV_HUD_APKS se baja siempre la última compilación (evita reinstalar APK viejos de apks/).
  if [ -z "${TV_HUD_APKS:-}" ] || [ ! -f "$DIR_APKS/$apk" ]; then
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
echo "$R" | grep -qi success || sh_tv cmd role add-role-holder --user 0 android.app.role.HOME io.github.morenoeste.tvhud.inicio >/dev/null 2>&1 || true

MODO_FINAL=ninguno
DESACT_A=()
if [ "$MODO" != b ]; then
  info "Opción A: Inicio HUD como único inicio (desactivo, reversible, el inicio de Google TV y su asistente)…"
  for l in "${INICIOS_A_DESACTIVAR[@]}"; do
    if paquete_activo "$l"; then
      info "  pm disable-user $l"
      if sh_tv pm disable-user --user 0 "$l" | grep -q "disabled-user"; then DESACT_A+=("$l"); echo "desactivado_$l=si" >> "$EST"
      else aviso "  No se pudo desactivar $l"; fi
    fi
  done
  sh_tv cmd package set-home-activity "$INICIO_COMPONENTE" >/dev/null 2>&1 || true
  info "Inicio que resuelve el sistema: $(home_actual)"
  if inicio_abre_hud && inicio_abre_hud; then MODO_FINAL=A
  else
    aviso "Opción A no bastó: el botón Inicio no abre el HUD. Reactivo lo desactivado."
    for l in "${DESACT_A[@]}"; do sh_tv pm enable "$l" >/dev/null && echo "reactivado_$l=si" >> "$EST"; done
    sh_tv cmd package set-home-activity "$INICIO_COMPONENTE" >/dev/null 2>&1 || true
  fi
fi

if [ "$MODO_FINAL" = ninguno ] && [ "$MODO" != a ]; then
  info "Opción B: el inicio de Google TV queda igual; el servicio de Inicio HUD abre el HUD con el botón Inicio…"
  ANTES="$(sh_tv settings get secure enabled_accessibility_services)"
  LISTA="$(sin_servicio_inicio "$ANTES")"
  sh_tv settings put secure enabled_accessibility_services "${LISTA:+$LISTA:}$SERVICIO_INICIO"
  sh_tv settings put secure accessibility_enabled 1
  echo "accesibilidad_puesta=si" >> "$EST"
  sleep 8 # el sistema tarda unos segundos en conectar el servicio
  # Prueba como en el uso real: desde otra app (Ajustes), pulsar Inicio debe dejar el HUD al frente.
  probar_b() { sh_tv am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 3; inicio_abre_hud; }
  if probar_b && probar_b; then MODO_FINAL=B
  else
    aviso "Opción B tampoco abrió el HUD: quito el servicio y dejo el inicio de fábrica."
    if [ -z "$LISTA" ]; then sh_tv settings delete secure enabled_accessibility_services >/dev/null
    else sh_tv settings put secure enabled_accessibility_services "$LISTA"; fi
    V0="$(leer_estado "$EST" accessibility_enabled)"
    if [ -n "$V0" ] && [ "$V0" != null ]; then sh_tv settings put secure accessibility_enabled "$V0"
    elif [ -z "$LISTA" ]; then sh_tv settings put secure accessibility_enabled 0; fi
  fi
fi
echo "modo_inicio=$MODO_FINAL" >> "$EST"

info "Activando Protector HUD como protector de pantalla…"
sh_tv settings put secure screensaver_components "$PROTECTOR_COMPONENTE"
sh_tv settings put secure screensaver_enabled 1
echo "protector_puesto=si" >> "$EST"

case "$MODO_FINAL" in
  A) info "Listo (opción A): Inicio HUD es el inicio del TV. El de Google TV queda desactivado, no borrado."; echo "inicio_ok=si" >> "$EST" ;;
  B) info "Listo (opción B): el botón Inicio abre Inicio HUD; el inicio de Google TV sigue instalado y activo."; echo "inicio_ok=si" >> "$EST" ;;
  *) aviso "Ni A ni B lograron que Inicio abra el HUD. El TV queda con su inicio de fábrica;"
     aviso "Inicio HUD, ¿Qué ver? y el protector siguen instalados y se abren desde Apps. restaurar.sh lo deshace todo." ;;
esac
sh_tv input keyevent KEYCODE_HOME; sleep 2
a exec-out screencap -p > "$RESPALDOS/captura-despues.png" 2>/dev/null || true
info "Registro de esta instalación: $LOG"
