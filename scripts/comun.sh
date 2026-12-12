#!/usr/bin/env bash
# Configuración y funciones compartidas por los scripts (Linux/macOS/WSL/Git Bash).
set -euo pipefail

TV_IP="${TV_IP:-192.168.1.3}"
TV="${TV_SERIAL:-${TV_IP}:5555}"   # TV_SERIAL=emulator-5554 para simular en un emulador
RESPALDOS="${TV_HUD_RESPALDOS:-$HOME/TV-HUD-respaldos}"   # fuera del repo
PRIVADO="${TV_HUD_PRIVADO:-$HOME/TV-HUD-privado}"         # cómic y notas: solo en el PC
REPO_URL="https://github.com/Morenoeste/TV-HUD"
PAQUETES=(io.github.morenoeste.tvhud.inicio io.github.morenoeste.tvhud.quever io.github.morenoeste.tvhud.protector)
APKS=(inicio-hud.apk quever.apk protector-hud.apk)
PROTECTOR_COMPONENTE="io.github.morenoeste.tvhud.protector/.ProtectorHud"
INICIO_COMPONENTE="io.github.morenoeste.tvhud.inicio/.InicioActivity"
LAUNCHERS_ORIGINALES=(com.google.android.apps.tv.launcherx com.google.android.tvlauncher com.google.android.leanbacklauncher)
CLAVES_PROTECTOR=(screensaver_enabled screensaver_components screensaver_activate_on_sleep screensaver_activate_on_dock screensaver_default_component)
OYENTE_MEDIOS="io.github.morenoeste.tvhud.inicio/io.github.morenoeste.tvhud.inicio.OyenteMedios"
DIR_APKS="${TV_HUD_APKS:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/apks}"

info()  { printf '\033[36m▸ %s\033[0m\n' "$*"; }
aviso() { printf '\033[33m! %s\033[0m\n' "$*" >&2; }
fallo() { printf '\033[31m✗ %s\033[0m\n' "$*" >&2; exit 1; }

a() { adb -s "$TV" "$@"; }
sh_tv() { adb -s "$TV" shell "$@" | tr -d '\r'; }

conectar() {
  command -v adb >/dev/null || fallo "No encuentro adb. Instala Android platform-tools y agrégalo al PATH."
  [ -n "${TV_SERIAL:-}" ] || adb connect "$TV" >/dev/null 2>&1 || true
  local estado; estado="$(adb -s "$TV" get-state 2>/dev/null || true)"
  if [ "$estado" != "device" ]; then
    fallo "El TV $TV no responde por adb. En el TV: Ajustes > Sistema > Opciones de desarrollador > Depuración USB/red activada, y acepta la huella de este PC en pantalla. Luego vuelve a correr el script."
  fi
  info "Conectado a $TV ($(sh_tv getprop ro.product.model), Android $(sh_tv getprop ro.build.version.release))"
}

respaldo_inicial() { echo "$RESPALDOS/inicial"; }

home_actual() {
  sh_tv cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -n 1
}

leer_estado() { # archivo clave
  grep -E "^$2=" "$1" 2>/dev/null | head -n1 | cut -d= -f2- || true
}

actividad_visible() { # paquete/actividad en primer plano
  # (|| true: grep -m1 corta la tubería y con pipefail + set -e abortaba instalar.sh — simulación 2)
  { sh_tv dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | head -n1 | grep -oE '[a-zA-Z0-9_.]+/[a-zA-Z0-9_.]+' | head -n1; } 2>/dev/null || true
}
