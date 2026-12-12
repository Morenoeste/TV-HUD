#!/usr/bin/env bash
# Deshace todo lo de TV-HUD usando el respaldo inicial: reactiva el launcher original,
# lo vuelve a poner como inicio, restaura el protector de pantalla y desinstala las 3 apps.
# No toca apps de fábrica ni datos del TV.
source "$(dirname "$0")/comun.sh"
conectar
EST="$(respaldo_inicial)/estado.txt"
[ -f "$EST" ] || fallo "No encuentro $EST (el respaldo inicial)."

for l in "${LAUNCHERS_ORIGINALES[@]}"; do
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

info "Comparando con el respaldo…"
sh_tv pm list packages -3 | sort > /tmp/tvhud-terceros-ahora.txt
sort "$(respaldo_inicial)/paquetes-terceros.txt" > /tmp/tvhud-terceros-antes.txt
diff /tmp/tvhud-terceros-antes.txt /tmp/tvhud-terceros-ahora.txt && info "Apps de terceros: igual que en el respaldo." || aviso "Hay diferencias en apps de terceros (arriba: < antes, > ahora)."
info "Inicio actual: $(home_actual)"
info "Restauración terminada."
