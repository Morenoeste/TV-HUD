#!/usr/bin/env bash
# Simulación completa en un emulador de Android TV 11 (API 30), sin tocar el TV real.
# La usa GitHub Actions (.github/workflows/simular.yml); también sirve en un PC con emulador:
#   TV_SERIAL=emulator-5554 TV_HUD_APKS=./apks bash scripts/simular-emulador.sh
#
# Hace: respaldo → instalar → pruebas de interfaz (uiautomator) y capturas → medición de CPU en
# reposo → protector → restaurar (verificado) y luego dos ciclos con los scripts PowerShell:
# opción A (inicio de fábrica desactivado) y A que no basta → paso automático a la opción B
# (servicio del botón Inicio). Sale con error si algo falla.
set -uo pipefail
export TV_SERIAL="${TV_SERIAL:-emulator-5554}"
export TV_HUD_APKS="${TV_HUD_APKS:-$PWD/apks}"
OUT="${SIM_SALIDA:-$PWD/simulacion}"
mkdir -p "$OUT"
RES="$OUT/resultados.md"
: > "$RES"
FALLOS=0
DIR="$(cd "$(dirname "$0")" && pwd)"
A() { adb -s "$TV_SERIAL" "$@"; }
SH() { adb -s "$TV_SERIAL" shell "$@" | tr -d '\r'; }
ok()   { echo "- ✅ $*" | tee -a "$RES"; }
mal()  { echo "- ❌ $*" | tee -a "$RES"; FALLOS=$((FALLOS + 1)); }
nota() { echo "- ℹ️ $*" | tee -a "$RES"; }
titulo() { printf '\n### %s\n\n' "$*" | tee -a "$RES"; }
captura() { A exec-out screencap -p > "$OUT/$1.png" 2>/dev/null && nota "captura: $1.png"; }
ui() { SH uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; SH cat /sdcard/ui.xml; }
tiene_texto() { ui | grep -q "text=\"$1"; }
contiene_texto() { ui | grep -q "text=\"[^\"]*$1"; }
tecla() { for k in "$@"; do SH input keyevent "$k"; sleep 0.4; done; }
cpu_ticks() { # utime+stime del proceso (en ticks de 1/100 s)
  local pid; pid="$(SH pidof "$1" | awk '{print $1}')"
  [ -n "$pid" ] || { echo -1; return; }
  SH cat "/proc/$pid/stat" | awk '{print $14 + $15}'
}
medir_cpu() { # paquete segundos -> % de un núcleo
  local t0 t1; t0="$(cpu_ticks "$1")"; sleep "$2"; t1="$(cpu_ticks "$1")"
  if [ "$t0" -lt 0 ] || [ "$t1" -lt 0 ]; then echo "NA"; return; fi
  awk -v a="$t0" -v b="$t1" -v s="$2" 'BEGIN { printf "%.2f", (b - a) / s }'
}
sin_cierres() {
  local c; c="$(A logcat -d -b crash 2>/dev/null | grep -E 'tvhud' || true)"
  local anr; anr="$(A logcat -d | grep -E 'ANR in io\.github\.morenoeste|FATAL EXCEPTION' -A3 | grep -i tvhud || true)"
  if [ -z "$c$anr" ]; then ok "Sin cierres ni ANR de TV-HUD ($1)"; else mal "Cierre o ANR ($1):"; echo '```' >> "$RES"; echo "$c$anr" | head -40 >> "$RES"; echo '```' >> "$RES"; fi
}

echo "## Simulación en emulador Android TV ($(SH getprop ro.build.version.release), API $(SH getprop ro.build.version.sdk))" >> "$RES"
nota "Pantalla: $(SH wm size | tail -1), densidad $(SH wm density | tail -1)"
HOME_ORIGINAL="$(SH cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"
nota "Inicio original del emulador: $HOME_ORIGINAL"
nota "Candidatos a inicio (prioridad): $(SH cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | grep -E 'priority=|packageName=' | tr -s ' ' | paste -sd' ' | cut -c1-400)"
modo_de() { grep -E '^modo_inicio=' "$1/inicial/estado.txt" 2>/dev/null | tail -1 | cut -d= -f2; }
A logcat -c

# ------------------------------------------------------------------ 1. scripts bash
titulo "1. Respaldo e instalación (scripts bash)"
export TV_HUD_RESPALDOS="$OUT/respaldos-bash"
if bash "$DIR/respaldo.sh" > "$OUT/respaldo-bash.log" 2>&1 && [ -f "$TV_HUD_RESPALDOS/inicial/estado.txt" ]; then
  ok "respaldo.sh creó el punto de restauración ($(ls "$TV_HUD_RESPALDOS/inicial" | wc -l) archivos)"
else mal "respaldo.sh falló (ver respaldo-bash.log)"; fi
# Por defecto instalar prueba la opción A (desactivar, reversible, el inicio de fábrica y su asistente).
if bash "$DIR/instalar.sh" > "$OUT/instalar-bash.log" 2>&1; then ok "instalar.sh terminó"; else mal "instalar.sh falló (ver instalar-bash.log)"; fi
[ "$(modo_de "$TV_HUD_RESPALDOS")" = A ] && ok "instalar.sh quedó en la opción A" || mal "instalar.sh no quedó en A (modo: $(modo_de "$TV_HUD_RESPALDOS"))"
SH pm list packages -d | grep -q "package:${HOME_ORIGINAL%%/*}\$" && ok "Opción A: inicio de fábrica desactivado (reversible)" || mal "Opción A: el inicio de fábrica sigue activo"
for p in inicio quever protector; do
  SH pm list packages | grep -q "io.github.morenoeste.tvhud.$p\$" && ok "instalada: $p" || mal "no instalada: $p"
done
SH input keyevent KEYCODE_HOME; sleep 4
V="$(SH dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity')"
[[ "$V" == *tvhud.inicio* ]] && ok "El botón Inicio abre Inicio HUD" || mal "El botón Inicio abre otra cosa: $V"
[ "$(SH settings get secure screensaver_components)" = "io.github.morenoeste.tvhud.protector/.ProtectorHud" ] \
  && ok "Protector HUD puesto como protector de pantalla" || mal "Protector no quedó puesto"
SH appops get io.github.morenoeste.tvhud.inicio GET_USAGE_STATS | grep -q allow && ok "Permiso de uso concedido" || mal "Permiso de uso no concedido"
SH settings get secure enabled_notification_listeners | grep -q OyenteMedios && ok "Oyente multimedia habilitado" || mal "Oyente multimedia no habilitado"

# ------------------------------------------------------------------ 2. inicio
titulo "2. Inicio HUD"
# Generar algo de historial para "Continuar viendo": abrir ¿Qué ver? y Ajustes y volver.
SH monkey -p io.github.morenoeste.tvhud.quever -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1; sleep 4
SH am start -a android.settings.SETTINGS >/dev/null; sleep 4
# Más historial para llenar la cinta: abrir varias apps instaladas del emulador.
for paq in $(SH cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER | grep / | cut -d/ -f1 | grep -v tvhud | sort -u | head -12); do
  SH monkey -p "$paq" -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1; sleep 3
done
tecla KEYCODE_HOME; sleep 8
for t in "CONTINUAR VIENDO" "FAVORITAS" "Tema: Cristal claro" "NOTAS" "LA CEJA"; do
  tiene_texto "$t" && ok "Se ve: $t" || mal "No aparece: $t"
done
ui > "$OUT/ui-inicio.xml"
grep -q 'text="¿Qué ver?"' "$OUT/ui-inicio.xml" && ok "Continuar viendo / favoritas muestran ¿Qué ver?" || nota "¿Qué ver? no aparece en pantalla"
grep -q 'Falta permiso' "$OUT/ui-inicio.xml" && mal "La fila dice que faltan permisos" || ok "La fila no pide permisos (concedidos por instalar)"
captura "01-inicio-cristal"
TARJ="$(A logcat -d -s TV-HUD:I | grep 'Continuar viendo:' | tail -1 | grep -oE '[0-9]+ tarjetas' | grep -oE '[0-9]+')"; TARJ="${TARJ:-0}"
nota "Tarjetas en la cinta Continuar viendo (según la jerarquía de vistas): $TARJ"
if [ "$TARJ" -gt 5 ] && [ "$TARJ" -le 10 ]; then ok "La cinta muestra más de 5 y como máximo 10 ($TARJ)"
elif [ "$TARJ" -le 10 ]; then nota "La cinta muestra $TARJ (el emulador tiene pocas apps usadas)"; else mal "La cinta tiene más de 10 tarjetas ($TARJ)"; fi
# Desplazamiento lateral: subir a la cinta e ir a la derecha hasta el final.
tecla KEYCODE_DPAD_UP KEYCODE_DPAD_UP
for i in $(seq 1 10); do SH input keyevent KEYCODE_DPAD_RIGHT; sleep 0.3; done; sleep 1
captura "01b-cinta-desplazada"
ui | grep -q 'focused="true"' && ok "La cinta conserva el foco al desplazarse a la derecha" || mal "Se perdió el foco en la cinta"
tecla KEYCODE_BACK; sleep 1
# Recorrer toda la rejilla con el control (busca cierres o focos perdidos).
tecla KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN
captura "02-inicio-desplazado"
tiene_texto "APLICACIONES" && ok "Al bajar se ve: APLICACIONES" || mal "Al bajar no aparece APLICACIONES"
tecla KEYCODE_BACK; sleep 1
ui | grep -q 'focused="true"' && ok "Atrás devuelve el foco arriba (hay vista enfocada)" || mal "Tras Atrás no hay foco"
# Tema rojo cómic por intent (lo mismo que hace la baldosa Tema)
SH am start -n io.github.morenoeste.tvhud.inicio/.InicioActivity --es tema rojo_comic >/dev/null; sleep 6
tiene_texto "Tema: Rojo cómic" && ok "Selector de tema: cambia a Rojo cómic" || mal "El tema no cambió a Rojo cómic"
captura "03-inicio-rojo-comic"

titulo "3. CPU en reposo (meta ≤ 5 % de un núcleo)"
tecla KEYCODE_HOME; sleep 50   # el fondo pasa a estático a los 45 s sin teclas
C="$(medir_cpu io.github.morenoeste.tvhud.inicio 30)"
nota "Inicio HUD en reposo (rojo cómic, 30 s): ${C} %"
if [ "$C" != NA ] && awk -v c="$C" 'BEGIN{exit !(c <= 5)}'; then ok "CPU en reposo ${C} % ≤ 5 %"; else mal "CPU en reposo ${C} % > 5 %"; fi
( for i in $(seq 1 10); do SH input keyevent KEYCODE_DPAD_RIGHT; sleep 2; SH input keyevent KEYCODE_DPAD_LEFT; done ) &
C2="$(medir_cpu io.github.morenoeste.tvhud.inicio 20)"; wait
nota "Inicio HUD en uso (navegando, 20 s): ${C2} % (informativo)"
SH am start -n io.github.morenoeste.tvhud.inicio/.InicioActivity --es tema cristal_claro >/dev/null; sleep 50
C3="$(medir_cpu io.github.morenoeste.tvhud.inicio 30)"
nota "Inicio HUD en reposo (cristal claro, 30 s): ${C3} %"
if [ "$C3" != NA ] && awk -v c="$C3" 'BEGIN{exit !(c <= 5)}'; then ok "CPU en reposo ${C3} % ≤ 5 %"; else mal "CPU en reposo ${C3} % > 5 %"; fi
sin_cierres "inicio"

# ------------------------------------------------------------------ 3. ¿Qué ver?
titulo "4. ¿Qué ver?"
SH am start -n io.github.morenoeste.tvhud.quever/.QueVerActivity --es tema cristal_claro >/dev/null; sleep 4
tiene_texto "¿Con quién vas a ver?" && ok "Pregunta 1 visible" || mal "No aparece la pregunta 1"
captura "04-quever-pregunta"
tecla KEYCODE_DPAD_CENTER; sleep 1
tiene_texto "¿Cuánto tiempo tienes?" && ok "Pregunta 2 visible" || mal "No avanza a la pregunta 2"
tecla KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_CENTER; sleep 1
tiene_texto "¿Qué te provoca?" && ok "Pregunta 3 visible" || mal "No avanza a la pregunta 3"
tecla KEYCODE_DPAD_CENTER; sleep 1
tiene_texto "Te recomiendo" && ok "Muestra recomendaciones" || mal "No muestra recomendaciones"
captura "05-quever-recomienda"
tecla KEYCODE_BACK; sleep 1
tiene_texto "¿Qué te provoca?" && ok "Atrás vuelve a la pregunta anterior" || mal "Atrás no vuelve a la pregunta anterior"
tecla KEYCODE_DPAD_CENTER; sleep 1; tecla KEYCODE_DPAD_CENTER; sleep 3
nota "Al elegir un título se abre: $(SH dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity' | sed 's/^ *//')"
sin_cierres "quever"
tecla KEYCODE_HOME; sleep 2

# ------------------------------------------------------------------ 4. protector
titulo "5. Protector HUD"
# Páginas de prueba generadas aquí (no se suben al repo) y notas.
PRIV="$OUT/privado"; mkdir -p "$PRIV/comic"
if command -v convert >/dev/null; then
  for i in 1 2 3; do convert -size 900x1350 "gradient:#1b2a55-#e23636" -gravity center -pointsize 90 -fill white -annotate 0 "PRUEBA $i" "$PRIV/comic/pagina-0$i.png"; done
  printf 'no soy una imagen' > "$PRIV/comic/pagina-99-danada.jpg"
fi
printf '\xEF\xBB\xBF# notas de prueba (con BOM como PowerShell 5.1)\nRegar las plantas\nRevisar el clima de La Ceja\n' > "$PRIV/notas.txt"
TV_HUD_PRIVADO="$PRIV" TV_HUD_PORTADAS="$PRIV/comic" bash "$DIR/subir-contenido.sh" > "$OUT/subir-contenido.log" 2>&1 && ok "subir-contenido.sh terminó ($(grep -o 'carpeta [a-z]*' "$OUT/subir-contenido.log" | head -1))" || mal "subir-contenido.sh falló"
SH am start -n io.github.morenoeste.tvhud.protector/.VistaPreviaActivity >/dev/null; sleep 6
tiene_texto "Regar las plantas" && ok "Notas visibles en el protector (BOM ignorado)" || mal "Las notas no aparecen en el protector"
ui | grep -q 'text="1 / ' && ok "Páginas de cómic cargadas" || mal "No se cargaron las páginas de cómic"
captura "06-protector"
# pagina-01 ↔ "## 1" de contenido/portadas.txt: título y tarjetas apiladas bajo los controles
contiene_texto "Nace un h" && ok "Resumen de la portada #1 visible (título)" || mal "No aparece el resumen de la portada #1"
contiene_texto "pleno vuelo la c" && ok "Tarjetas del resumen apiladas bajo los controles" || mal "No aparecen las tarjetas del resumen"
contiene_texto "Pausa" && ok "Controles atrás / pausa / siguiente visibles" || mal "No aparecen los controles"
sleep 20 # calentamiento (JIT/arranque) antes de medir
CP="$(medir_cpu io.github.morenoeste.tvhud.protector 50)"
nota "Protector (vista previa, 50 s, incluye 1-2 cambios de portada): ${CP} %"
if [ "$CP" != NA ] && awk -v c="$CP" 'BEGIN{exit !(c <= 5)}'; then ok "CPU del protector ${CP} % ≤ 5 %"; else mal "CPU del protector ${CP} % > 5 %"; fi
tecla KEYCODE_DPAD_UP; sleep 4
captura "07-protector-rojo-comic"
tecla KEYCODE_DPAD_RIGHT; sleep 3
captura "08-protector-pagina-siguiente"
contiene_texto "El Buitre ataca" && ok "→ pasa a la portada #2 con su resumen" || mal "→ no cambió el resumen a la portada #2"
tecla KEYCODE_DPAD_CENTER; sleep 2
contiene_texto "Continuar" && ok "OK pone en pausa (el control cambia a Continuar)" || mal "OK no pausó"
tecla KEYCODE_DPAD_LEFT; sleep 3
contiene_texto "Nace un h" && ok "← vuelve a la portada #1" || mal "← no volvió a la portada #1"
captura "08b-protector-pausa"
tecla KEYCODE_MEDIA_PLAY_PAUSE; sleep 2
contiene_texto "Pausa" && ok "⏯ reanuda" || mal "⏯ no reanudó"
tecla KEYCODE_BACK; sleep 2
# Protector real (DreamService) mediante Somnambulator
SH am start -n com.android.systemui/.Somnambulator >/dev/null 2>&1; sleep 6
if SH dumpsys dreams | grep -q "tvhud.protector"; then ok "El sistema arrancó Protector HUD como protector de pantalla"; captura "09-protector-real"
  tecla KEYCODE_DPAD_RIGHT; sleep 3
  SH dumpsys dreams | grep -q "tvhud.protector" && ok "En el protector real → pasa portada sin cerrarlo" || mal "→ cerró el protector real"
  sleep 20; CD="$(medir_cpu io.github.morenoeste.tvhud.protector 40)"
  nota "Protector real (DreamService, 40 s): ${CD} %"
  if [ "$CD" != NA ] && awk -v c="$CD" 'BEGIN{exit !(c <= 5)}'; then ok "CPU del protector real ${CD} % ≤ 5 %"; else mal "CPU del protector real ${CD} % > 5 %"; fi
else nota "No se pudo confirmar el protector real con Somnambulator en este emulador"; fi
tecla KEYCODE_HOME; sleep 2
sin_cierres "protector"

# ------------------------------------------------------------------ 5. restaurar bash
titulo "6. Restauración (bash)"
bash "$DIR/traer-registros.sh" > "$OUT/traer-registros.log" 2>&1 && ok "traer-registros.sh terminó" || mal "traer-registros.sh falló"
if bash "$DIR/restaurar.sh" > "$OUT/restaurar-bash.log" 2>&1; then ok "restaurar.sh terminó y se verificó contra el respaldo"
else mal "restaurar.sh dejó diferencias (ver restaurar-bash.log)"; fi
for p in inicio quever protector; do
  SH pm list packages | grep -q "io.github.morenoeste.tvhud.$p\$" && mal "sigue instalada: $p" || ok "desinstalada: $p"
done
H="$(SH cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"
[ "$H" = "$HOME_ORIGINAL" ] && ok "Inicio de vuelta al original ($H)" || mal "Inicio quedó en $H (original $HOME_ORIGINAL)"
SH pm list packages -d | grep -q "package:${HOME_ORIGINAL%%/*}\$" && mal "El launcher de fábrica sigue desactivado" || ok "Launcher de fábrica reactivado"
tecla KEYCODE_HOME; sleep 4
V="$(SH dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity')"
[[ "$V" == *"${HOME_ORIGINAL%%/*}"* ]] && ok "El botón Inicio vuelve a abrir el launcher de fábrica" || mal "Tras restaurar, Inicio abre: $V"
SH settings get secure enabled_accessibility_services | grep -q ServicioInicio && mal "Quedó el servicio del botón Inicio" || ok "Sin servicio del botón Inicio"
captura "10-restaurado-bash"

# ------------------------------------------------------------------ 6. ciclo PowerShell
titulo "7. PowerShell: opción A (como lo correrá el PC)"
ORIG_PKG="${HOME_ORIGINAL%%/*}"
if command -v pwsh >/dev/null; then
  export TV_HUD_RESPALDOS="$OUT/respaldos-ps"
  pwsh -NoProfile -File "$DIR/respaldo.ps1" > "$OUT/respaldo-ps.log" 2>&1 && [ -f "$TV_HUD_RESPALDOS/inicial/estado.txt" ] \
    && ok "respaldo.ps1 creó el punto de restauración" || mal "respaldo.ps1 falló"
  grep -q '^enabled_accessibility_services=' "$TV_HUD_RESPALDOS/inicial/estado.txt" && ok "El respaldo guarda los ajustes de accesibilidad" || mal "El respaldo no guarda accesibilidad"
  pwsh -NoProfile -File "$DIR/instalar.ps1" > "$OUT/instalar-ps.log" 2>&1 && ok "instalar.ps1 terminó" || mal "instalar.ps1 falló"
  [ "$(modo_de "$TV_HUD_RESPALDOS")" = A ] && ok "instalar.ps1 quedó en la opción A" || mal "instalar.ps1 no quedó en A (modo: $(modo_de "$TV_HUD_RESPALDOS"))"
  tecla KEYCODE_HOME; sleep 4
  [[ "$(SH dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity')" == *tvhud.inicio* ]] && ok "Opción A: Inicio abre Inicio HUD" || mal "Opción A: Inicio no abre el HUD"
  TV_HUD_PRIVADO="$PRIV" pwsh -NoProfile -File "$DIR/subir-contenido.ps1" -Portadas "$PRIV/comic" > "$OUT/subir-contenido-ps.log" 2>&1 && ok "subir-contenido.ps1 terminó" || mal "subir-contenido.ps1 falló"
  { SH ls /sdcard/Android/data/io.github.morenoeste.tvhud.protector/files/comic 2>/dev/null; SH run-as io.github.morenoeste.tvhud.protector ls files/comic 2>/dev/null; } | grep -q pagina-01 \
    && ok "subir-contenido.ps1 copió las portadas" || mal "subir-contenido.ps1 no copió las portadas"
  pwsh -NoProfile -File "$DIR/restaurar.ps1" > "$OUT/restaurar-ps.log" 2>&1 && ok "restaurar.ps1 terminó y se verificó" || mal "restaurar.ps1 dejó diferencias (ver restaurar-ps.log)"
  SH pm list packages -d | grep -q "package:$ORIG_PKG\$" && mal "El launcher original quedó desactivado" || ok "Launcher original activo"
  H="$(SH cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"
  [ "$H" = "$HOME_ORIGINAL" ] && ok "Inicio de vuelta al original ($H)" || mal "Inicio quedó en $H"
  tecla KEYCODE_HOME; sleep 4; captura "12-restaurado-ps"

  titulo "8. PowerShell: A no basta → paso automático a la opción B"
  # Se simula un inicio de fábrica que A no conoce (como la RecoveryActivity de setupwraith el
  # primer día en el TCL): A solo desactiva una lista que no lo incluye, el botón Inicio sigue
  # abriendo el de fábrica y el script debe reactivar lo tocado y pasar solo a B.
  export TV_HUD_RESPALDOS="$OUT/respaldos-ps-b"
  pwsh -NoProfile -File "$DIR/respaldo.ps1" > "$OUT/respaldo-ps-b.log" 2>&1 || mal "respaldo.ps1 (B) falló"
  TV_HUD_INICIOS_A="com.google.android.apps.tv.launcherx" pwsh -NoProfile -File "$DIR/instalar.ps1" > "$OUT/instalar-ps-b.log" 2>&1 && ok "instalar.ps1 terminó" || mal "instalar.ps1 falló"
  grep -q "Opción A no bastó" "$OUT/instalar-ps-b.log" && ok "Detectó que A no bastaba" || mal "No detectó que A no bastaba"
  [ "$(modo_de "$TV_HUD_RESPALDOS")" = B ] && ok "instalar.ps1 pasó sola a la opción B" || mal "instalar.ps1 no quedó en B (modo: $(modo_de "$TV_HUD_RESPALDOS"))"
  SH pm list packages -d | grep -q "package:$ORIG_PKG\$" && mal "Opción B: el inicio de fábrica quedó desactivado" || ok "Opción B: el inicio de fábrica sigue activo (no se toca)"
  SH settings get secure enabled_accessibility_services | grep -q ServicioInicio && ok "Servicio del botón Inicio activo" || mal "Servicio del botón Inicio no activo"
  tecla KEYCODE_HOME; sleep 4
  [[ "$(SH dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity')" == *tvhud.inicio* ]] && ok "Opción B: Inicio abre Inicio HUD" || mal "Opción B: Inicio no abre el HUD"
  captura "13-opcion-b-inicio"
  SH input keyevent KEYCODE_HOME; sleep 0.5; SH input keyevent KEYCODE_HOME; sleep 4
  [[ "$(SH dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity')" == *tvhud.inicio* ]] && ok "Opción B: Inicio pulsado dos veces seguidas deja el HUD" || mal "Opción B: con dos pulsaciones rápidas queda el inicio de fábrica"
  SH am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 3; tecla KEYCODE_HOME; sleep 4
  [[ "$(SH dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity')" == *tvhud.inicio* ]] && ok "Opción B: desde Ajustes, Inicio vuelve al HUD" || mal "Opción B: desde Ajustes, Inicio no vuelve al HUD"
  A logcat -d | grep -E "Botón Inicio → Inicio HUD" | tail -2 | sed 's/^/    /' >> "$RES" || true
  sleep 50; CB="$(medir_cpu io.github.morenoeste.tvhud.inicio 30)"  # reposo = 45 s sin teclas, como en la sección 3
  nota "Inicio HUD con el servicio activo, en reposo (30 s): ${CB} %"
  if [ "$CB" != NA ] && awk -v c="$CB" 'BEGIN{exit !(c <= 5)}'; then ok "CPU con opción B ${CB} % ≤ 5 %"; else mal "CPU con opción B ${CB} % > 5 %"; fi
  sin_cierres "opción B"
  TV_HUD_INICIOS_A="com.google.android.apps.tv.launcherx" pwsh -NoProfile -File "$DIR/restaurar.ps1" > "$OUT/restaurar-ps-b.log" 2>&1 && ok "restaurar.ps1 terminó y se verificó (B)" || mal "restaurar.ps1 dejó diferencias (B; ver restaurar-ps-b.log)"
  SH settings get secure enabled_accessibility_services | grep -q ServicioInicio && mal "Quedó el servicio del botón Inicio" || ok "Servicio del botón Inicio quitado"
  tecla KEYCODE_HOME; sleep 4
  [[ "$(SH dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity')" == *"$ORIG_PKG"* ]] && ok "Tras restaurar B, Inicio abre el de fábrica" || mal "Tras restaurar B, Inicio no abre el de fábrica"
  captura "14-restaurado-b"
else
  nota "pwsh no está instalado: ciclos PowerShell omitidos"
fi

A logcat -d > "$OUT/logcat-completo.txt" 2>/dev/null || true
titulo "Resumen"
if [ "$FALLOS" = 0 ]; then ok "Simulación sin fallos"; else echo "- ❌ $FALLOS verificaciones fallaron" | tee -a "$RES"; fi
[ -n "${GITHUB_STEP_SUMMARY:-}" ] && cat "$RES" >> "$GITHUB_STEP_SUMMARY"
exit $(( FALLOS > 0 ? 1 : 0 ))
