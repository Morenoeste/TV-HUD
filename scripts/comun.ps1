# Configuración y funciones compartidas (Windows PowerShell 5+ / PowerShell 7).
$ErrorActionPreference = 'Continue'  # se revisa cada paso a mano (Stop rompe con stderr de adb en PS 5.1)
$TvIp = if ($env:TV_IP) { $env:TV_IP } else { '192.168.1.3' }
$Tv = if ($env:TV_SERIAL) { $env:TV_SERIAL } else { "${TvIp}:5555" }   # TV_SERIAL=emulator-5554 para simular
$Respaldos = if ($env:TV_HUD_RESPALDOS) { $env:TV_HUD_RESPALDOS } else { Join-Path $HOME 'TV-HUD-respaldos' }  # fuera del repo
$Privado   = if ($env:TV_HUD_PRIVADO)   { $env:TV_HUD_PRIVADO }   else { Join-Path $HOME 'TV-HUD-privado' }    # cómic y notas
$RepoUrl = 'https://github.com/Morenoeste/TV-HUD'
$Paquetes = @('io.github.morenoeste.tvhud.inicio', 'io.github.morenoeste.tvhud.quever', 'io.github.morenoeste.tvhud.protector')
$Apks = @('inicio-hud.apk', 'quever.apk', 'protector-hud.apk')
$ProtectorComponente = 'io.github.morenoeste.tvhud.protector/.ProtectorHud'
$InicioComponente = 'io.github.morenoeste.tvhud.inicio/.InicioActivity'
$LaunchersOriginales = @('com.google.android.apps.tv.launcherx', 'com.google.android.tvlauncher', 'com.google.android.leanbacklauncher')
# Opción A: lo que se desactiva (pm disable-user, reversible) para que Inicio HUD sea el único inicio.
# setupwraith = asistente de Google TV: su RecoveryActivity toma el botón Inicio si solo se desactiva launcherx.
$IniciosADesactivar = $LaunchersOriginales + @('com.google.android.tungsten.setupwraith')
# Solo para la simulación: otra lista (separada por espacios) para forzar que A no baste y probar B.
if ($env:TV_HUD_INICIOS_A) { $IniciosADesactivar = @($env:TV_HUD_INICIOS_A -split '\s+' | Where-Object { $_ }) }
# Opción B: servicio de accesibilidad de Inicio HUD que abre el HUD con el botón Inicio.
$ServicioInicio = 'io.github.morenoeste.tvhud.inicio/io.github.morenoeste.tvhud.inicio.ServicioInicio'
$ClavesAccesibilidad = @('enabled_accessibility_services', 'accessibility_enabled')
$OyenteMedios = 'io.github.morenoeste.tvhud.inicio/io.github.morenoeste.tvhud.inicio.OyenteMedios'
$DirApks = if ($env:TV_HUD_APKS) { $env:TV_HUD_APKS } else { Join-Path (Split-Path $PSScriptRoot -Parent) 'apks' }
$ClavesProtector = @('screensaver_enabled', 'screensaver_components', 'screensaver_activate_on_sleep', 'screensaver_activate_on_dock', 'screensaver_default_component')

function Info($m)  { Write-Host "> $m" -ForegroundColor Cyan }
function Aviso($m) { Write-Host "! $m" -ForegroundColor Yellow }
function Fallo($m) { Write-Host "X $m" -ForegroundColor Red; exit 1 }

function A { & adb -s $Tv @args }
function ShTv { (& adb -s $Tv shell @args) | ForEach-Object { $_.TrimEnd("`r") } }

function Conectar {
    if (-not (Get-Command adb -ErrorAction SilentlyContinue)) { Fallo 'No encuentro adb. Instala Android platform-tools y agrégalo al PATH.' }
    if (-not $env:TV_SERIAL) { & adb connect $Tv | Out-Null }
    $estado = (& adb -s $Tv get-state 2>$null)
    if ($estado -ne 'device') {
        Fallo "El TV $Tv no responde por adb. En el TV: Ajustes > Sistema > Opciones de desarrollador > Depuración activada, acepta la huella de este PC y vuelve a correr el script."
    }
    Info "Conectado a $Tv ($(ShTv getprop ro.product.model), Android $(ShTv getprop ro.build.version.release))"
}

function RespaldoInicial { Join-Path $Respaldos 'inicial' }

function HomeActual {
    (ShTv cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | Select-Object -Last 1)
}

function LeerEstado($archivo, $clave) {
    if (-not (Test-Path $archivo)) { return '' }
    $l = Get-Content $archivo -Encoding UTF8 | Where-Object { $_ -like "$clave=*" } | Select-Object -First 1
    if ($l) { return $l.Substring($clave.Length + 1) } else { return '' }
}

function Anotar($archivo, $linea) { Add-Content -Path $archivo -Value $linea -Encoding UTF8 }

function InicioAbreHud {  # pulsa Inicio y mira si queda Inicio HUD al frente
    ShTv input keyevent KEYCODE_HOME | Out-Null
    Start-Sleep -Seconds 4
    $v = ActividadVisible
    Info "Al pulsar Inicio se ve: $v"
    return ($v -like '*tvhud.inicio*')
}

function PaqueteActivo($p) { return ((ShTv pm list packages -e) -contains "package:$p") }

function SinServicioInicio($valor) {  # lista de servicios de accesibilidad sin el de Inicio HUD
    return ((("$valor" -split ':') | Where-Object { $_ -and $_ -ne 'null' -and $_ -ne $ServicioInicio }) -join ':')
}

function ActividadVisible {
    $l = ShTv dumpsys activity activities | Where-Object { $_ -match 'mResumedActivity|topResumedActivity' } | Select-Object -First 1
    if ($l -match '([A-Za-z0-9_.]+/[A-Za-z0-9_.]+)') { return $Matches[1] } else { return '' }
}
