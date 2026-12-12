#!/usr/bin/env bash
# Sube páginas de cómic y notas desde ~/TV-HUD-privado (solo en el PC, nunca en el repo):
#   ~/TV-HUD-privado/comic/*.jpg|png|webp   → protector
#   ~/TV-HUD-privado/notas.txt              → inicio y protector (una nota por línea)
#   ~/TV-HUD-privado/portadas.txt           → protector: resumen de cada portada en tarjetas
#                                             (si no existe, se usa contenido/portadas.txt del repo)
# Las portadas se emparejan con su resumen por el número del nombre: 001.jpg ↔ "## 1 | ...".
# Portadas: por defecto ~/Dropbox/TV-HUD/Portadas (carpeta sincronizada en el PC) o, si no existe,
# ~/TV-HUD-privado/comic. Otra ruta: TV_HUD_PORTADAS=/ruta scripts/subir-contenido.sh. El TV no toca Dropbox.
# Uso: scripts/subir-contenido.sh [--limpiar]   (--limpiar borra antes las páginas que había en el TV)
#
# Destino: /sdcard/Android/data/<app>/files/. Si Android 11 no deja a adb escribir ahí, plan B:
# run-as <app> escribe en la memoria interna de la app (funciona porque los APK son de depuración).
source "$(dirname "$0")/comun.sh"
conectar
mkdir -p "$PRIVADO/comic"
[ -f "$PRIVADO/notas.txt" ] || printf '# Una nota por línea\nRegar las plantas\n' > "$PRIVADO/notas.txt"

DATA=/sdcard/Android/data
P=io.github.morenoeste.tvhud.protector
I=io.github.morenoeste.tvhud.inicio
for paq in "$P" "$I"; do sh_tv am broadcast -f 32 -n "$paq/io.github.morenoeste.tvhud.comun.ReceptorPreparar" >/dev/null; done
sleep 2

modo_de() { # paquete -> externo|interno
  if [ -n "$(sh_tv "ls -d $DATA/$1/files 2>/dev/null")" ]; then echo externo
  elif sh_tv run-as "$1" true >/dev/null 2>&1; then echo interno
  else
    aviso "Diagnóstico: $(sh_tv "ls -la $DATA/ 2>&1 | head -5")"
    fallo "No puedo escribir en la carpeta de $1 (ni en Android/data ni con run-as)."
  fi
}

subir() { # paquete origen destino_relativo_a_files
  if [ "$(eval echo "\$MODO_${1//./_}")" = externo ]; then
    a push "$2" "$DATA/$1/files/$3" >/dev/null
  else
    sh_tv run-as "$1" mkdir -p "files/$(dirname "$3")"
    # adb une los argumentos en una sola línea remota: la redirección va entre comillas dentro de run-as.
    adb -s "$TV" exec-in "run-as $1 sh -c 'cat > files/$3'" < "$2"
  fi
}

for paq in "$P" "$I"; do
  m="$(modo_de "$paq")"; eval "MODO_${paq//./_}=$m"
  info "$paq: carpeta $m"
done

if [ "${1:-}" = "--limpiar" ]; then
  if [ "$MODO_io_github_morenoeste_tvhud_protector" = externo ]; then sh_tv "rm -f $DATA/$P/files/comic/*"
  else sh_tv "run-as $P sh -c 'rm -f files/comic/*'"; fi
  info "Páginas anteriores borradas del TV."
fi
subir "$P" "$PRIVADO/notas.txt" notas.txt
subir "$I" "$PRIVADO/notas.txt" notas.txt
info "Notas subidas."
RES="$PRIVADO/portadas.txt"; [ -f "$RES" ] || RES="$(dirname "$0")/../contenido/portadas.txt"
if [ -f "$RES" ]; then subir "$P" "$RES" portadas.txt; info "Resúmenes de portadas subidos ($(grep -c '^## ' "$RES") números, desde $RES)."; fi
shopt -s nullglob nocaseglob
n=0
PORTADAS="${TV_HUD_PORTADAS:-}"
if [ -z "$PORTADAS" ]; then if [ -d "$HOME/Dropbox/TV-HUD/Portadas" ]; then PORTADAS="$HOME/Dropbox/TV-HUD/Portadas"; else PORTADAS="$PRIVADO/comic"; fi; fi
[ -d "$PORTADAS" ] || fallo "No existe la carpeta de portadas: $PORTADAS"
info "Portadas desde: $PORTADAS"
for f in "$PORTADAS"/*.{jpg,jpeg,png,webp}; do subir "$P" "$f" "comic/$(basename "$f")"; n=$((n+1)); done
info "$n portadas subidas a $P."
