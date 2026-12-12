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

DIR_APKS="$(cd "$(dirname "$0")/.." && pwd)/apks"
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

info "Poniendo Inicio HUD como pantalla de inicio…"
if ! sh_tv cmd package set-home-activity "$INICIO_COMPONENTE" | grep -qi success; then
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
sleep 2
info "Inicio actual: $(home_actual)"
case "$(home_actual)" in
  *tvhud.inicio*) info "Listo: el botón Inicio abre Inicio HUD." ;;
  *) aviso "El sistema aún resuelve otro inicio. Si el botón Inicio abre Google TV, corre: scripts/instalar.sh --desactivar-launcher-original" ;;
esac
a exec-out screencap -p > "$RESPALDOS/captura-despues.png" 2>/dev/null || true
info "Registro de esta instalación: $LOG"
