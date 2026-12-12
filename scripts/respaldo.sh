#!/usr/bin/env bash
# Punto de restauración: guarda en ~/TV-HUD-respaldos (fuera del repo) todo lo necesario
# para volver al estado actual del TV. El primero queda como "inicial" y no se sobrescribe.
source "$(dirname "$0")/comun.sh"
conectar

if [ -d "$(respaldo_inicial)" ]; then
  DEST="$RESPALDOS/$(date +%Y%m%d-%H%M%S)"
  info "Ya existe el respaldo inicial; guardo uno adicional en $DEST"
else
  DEST="$(respaldo_inicial)"
fi
mkdir -p "$DEST"

info "Guardando lista de apps, launcher y configuración…"
sh_tv getprop > "$DEST/getprop.txt"
sh_tv pm list packages -f -U --show-versioncode > "$DEST/paquetes-todos.txt"
sh_tv pm list packages -3 > "$DEST/paquetes-terceros.txt"
sh_tv pm list packages -s > "$DEST/paquetes-sistema.txt"
sh_tv pm list packages -d > "$DEST/paquetes-desactivados.txt"
for ns in global secure system; do sh_tv settings list "$ns" > "$DEST/settings-$ns.txt"; done
sh_tv cmd package resolve-activity -a android.intent.action.MAIN -c android.intent.category.HOME > "$DEST/home-resolucion.txt" || true
sh_tv cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME > "$DEST/home-candidatos.txt" || true
sh_tv dumpsys role > "$DEST/roles.txt" 2>&1 || true
sh_tv dumpsys package preferred-xml > "$DEST/preferidas.xml" 2>&1 || true
sh_tv dumpsys display | grep -iE 'mBaseDisplayInfo|density' > "$DEST/pantalla.txt" || true
a exec-out screencap -p > "$DEST/captura-antes.png" 2>/dev/null || aviso "No se pudo tomar captura de pantalla (no es grave)."

{
  echo "fecha=$(date -Iseconds)"
  echo "tv=$TV"
  echo "modelo=$(sh_tv getprop ro.product.model)"
  echo "android=$(sh_tv getprop ro.build.version.release)"
  echo "home=$(home_actual)"
  for k in "${CLAVES_PROTECTOR[@]}"; do echo "$k=$(sh_tv settings get secure "$k")"; done
  echo "enabled_notification_listeners=$(sh_tv settings get secure enabled_notification_listeners)"
  for k in "${CLAVES_ACCESIBILIDAD[@]}"; do echo "$k=$(sh_tv settings get secure "$k")"; done
  for p in "${PAQUETES[@]}"; do
    if grep -q "package:$p\$" "$DEST/paquetes-terceros.txt"; then echo "ya_instalado_$p=si"; fi
  done
} > "$DEST/estado.txt"

info "Respaldo listo en: $DEST"
cat "$DEST/estado.txt"
