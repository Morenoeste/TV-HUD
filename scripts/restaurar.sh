#!/usr/bin/env bash
# Deshace todo lo de TV-HUD usando el respaldo inicial: reactiva el launcher original y su asistente
# (opción A), quita el servicio del botón Inicio (opción B),
# lo vuelve a poner como inicio, restaura el protector de pantalla y desinstala las 3 apps.
# No toca apps de fábrica ni datos del TV.
source "$(dirname "$0")/comun.sh"
conectar
EST="$(respaldo_inicial)/estado.txt"
[ -f "$EST" ] || fallo "No encuentro $EST (el respaldo inicial)."

for l in "${INICIOS_A_DESACTIVAR[@]}"; do
  if [ "$(leer_estado "$EST" "desactivado_$l")" = si ] || sh_tv pm list packages -d | grep -q "package:$l\$"; then
    if ! grep -q "package:$l\$" "$(respaldo_inicial)/paquetes-desactivados.txt"; then
      info "Reactivando $l…"; sh_tv pm enable "$l" || aviso "No pude reactivar $l"
    fi
  fi
done

info "Restaurando protector de pantalla…"
for k in "${CLAVES_PROTECTOR[@]}"; do
  v="$(leer_estado "$EST" "$k")"
  if [ -z "$v" ] || [ "$v" = null ]; then sh_tv settings delete secure "$k" >/dev/null || true
  else sh_tv settings put secure "$k" "$v"; fi
done

info "Quitando el servicio del botón Inicio (opción B), si estaba…"
ACT="$(sh_tv settings get secure enabled_accessibility_services)"
A0="$(leer_estado "$EST" enabled_accessibility_services)"
if grep -q "^enabled_accessibility_services=" "$EST"; then
  if [ -z "$A0" ] || [ "$A0" = null ]; then sh_tv settings delete secure enabled_accessibility_services >/dev/null || true
  else sh_tv settings put secure enabled_accessibility_services "$A0"; fi
  E0="$(leer_estado "$EST" accessibility_enabled)"
  if [ -z "$E0" ] || [ "$E0" = null ]; then sh_tv settings delete secure accessibility_enabled >/dev/null || true
  else sh_tv settings put secure accessibility_enabled "$E0"; fi
elif [[ "$ACT" == *"$SERVICIO_INICIO"* ]]; then # respaldo anterior a la opción B: solo se quita lo nuestro
  RESTO="$(sin_servicio_inicio "$ACT")"
  if [ -z "$RESTO" ]; then sh_tv settings delete secure enabled_accessibility_services >/dev/null || true; sh_tv settings put secure accessibility_enabled 0
  else sh_tv settings put secure enabled_accessibility_services "$RESTO"; fi
fi

sh_tv cmd notification disallow_listener "$OYENTE_MEDIOS" >/dev/null 2>&1 || true
for p in "${PAQUETES[@]}"; do
  if [ "$(leer_estado "$EST" "ya_instalado_$p")" = si ]; then
    aviso "$p ya estaba antes del respaldo: no lo desinstalo."; continue
  fi
  if sh_tv pm list packages | grep -q "package:$p\$"; then
    info "Desinstalando $p…"; a uninstall "$p" >/dev/null || aviso "No pude desinstalar $p"
  fi
done

HOME_ORIG="$(leer_estado "$EST" home)"
if [ -n "$HOME_ORIG" ] && [[ "$HOME_ORIG" == */* ]]; then
  info "Volviendo al inicio original: $HOME_ORIG"
  sh_tv cmd package set-home-activity "$HOME_ORIG" >/dev/null || aviso "set-home-activity falló; el sistema elegirá el inicio de fábrica."
fi
sh_tv input keyevent KEYCODE_HOME

info "Verificando contra el respaldo…"
PROBLEMAS=0
TMP="$(mktemp -d)"
sh_tv pm list packages -3 | sort > "$TMP/ahora.txt"
sort "$(respaldo_inicial)/paquetes-terceros.txt" > "$TMP/antes.txt"
if diff "$TMP/antes.txt" "$TMP/ahora.txt"; then info "Apps de terceros: igual que en el respaldo."
else aviso "Hay diferencias en apps de terceros (< antes, > ahora)."; PROBLEMAS=1; fi
sh_tv pm list packages -d | sort > "$TMP/desact-ahora.txt"
if ! diff <(sort "$(respaldo_inicial)/paquetes-desactivados.txt") "$TMP/desact-ahora.txt" >/dev/null; then
  aviso "Las apps desactivadas no coinciden con el respaldo."; PROBLEMAS=1; fi
for k in "${CLAVES_PROTECTOR[@]}" enabled_notification_listeners "${CLAVES_ACCESIBILIDAD[@]}"; do
  grep -q "^$k=" "$EST" || continue
  antes="$(leer_estado "$EST" "$k")"; ahora="$(sh_tv settings get secure "$k")"
  [ "$antes" = "$ahora" ] || { aviso "settings secure $k: antes '$antes', ahora '$ahora'"; PROBLEMAS=1; }
done
[[ "$(sh_tv settings get secure enabled_accessibility_services)" == *"$SERVICIO_INICIO"* ]] && { aviso "El servicio del botón Inicio sigue activo."; PROBLEMAS=1; }
H="$(home_actual)"; info "Inicio actual: $H"
case "$H" in *tvhud*) aviso "El inicio sigue apuntando a TV-HUD."; PROBLEMAS=1 ;; esac
rm -rf "$TMP"
if [ "$PROBLEMAS" = 0 ]; then info "Restauración terminada y verificada."; else aviso "Restauración terminada con diferencias (ver arriba)."; exit 2; fi
