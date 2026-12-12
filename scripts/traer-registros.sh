#!/usr/bin/env bash
# Trae los registros de errores de las 3 apps a ~/TV-HUD-respaldos/registros/ para corregir después.
source "$(dirname "$0")/comun.sh"
conectar
D="$RESPALDOS/registros/$(date +%Y%m%d-%H%M%S)"; mkdir -p "$D"
for p in "${PAQUETES[@]}"; do
  if a pull "/sdcard/Android/data/$p/files/registro.txt" "$D/$p.txt" >/dev/null 2>&1; then info "$p: registro traído"
  else info "$p: sin registro accesible en Android/data"; fi
done
a logcat -d -t 2000 TV-HUD:V AndroidRuntime:E '*:S' > "$D/logcat.txt" 2>/dev/null || true
info "Registros en $D"
