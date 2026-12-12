#!/usr/bin/env bash
# Sube páginas de cómic y notas desde ~/TV-HUD-privado (solo en el PC, nunca en el repo):
#   ~/TV-HUD-privado/comic/*.jpg|png|webp   → protector
#   ~/TV-HUD-privado/notas.txt              → inicio y protector (una nota por línea)
# Uso: scripts/subir-contenido.sh [--limpiar]   (--limpiar borra antes las páginas que había en el TV)
source "$(dirname "$0")/comun.sh"
conectar
mkdir -p "$PRIVADO/comic"
[ -f "$PRIVADO/notas.txt" ] || printf '# Una nota por línea\nRegar las plantas\n' > "$PRIVADO/notas.txt"

DATA=/sdcard/Android/data
P=io.github.morenoeste.tvhud.protector
I=io.github.morenoeste.tvhud.inicio
sh_tv mkdir -p "$DATA/$P/files/comic" "$DATA/$I/files"
if [ "${1:-}" = "--limpiar" ]; then sh_tv rm -f "$DATA/$P/files/comic/*"; info "Páginas anteriores borradas del TV."; fi
a push "$PRIVADO/notas.txt" "$DATA/$P/files/notas.txt" >/dev/null
a push "$PRIVADO/notas.txt" "$DATA/$I/files/notas.txt" >/dev/null
info "Notas subidas."
shopt -s nullglob nocaseglob
n=0
for f in "$PRIVADO"/comic/*.{jpg,jpeg,png,webp}; do a push "$f" "$DATA/$P/files/comic/" >/dev/null; n=$((n+1)); done
info "$n páginas de cómic subidas a $P."
