# Instala, en orden: Inicio HUD, ¿Qué ver? y Protector HUD; pone el inicio y el protector.
# Uso: .\scripts\instalar.ps1 [-DesactivarLauncherOriginal]
#   -DesactivarLauncherOriginal  desactiva (pm disable-user, reversible) el inicio de Google TV si el
#                                botón Inicio sigue abriéndolo. restaurar.ps1 lo reactiva.
param([switch]$DesactivarLauncherOriginal)
. "$PSScriptRoot\comun.ps1"
Conectar

if (-not (Test-Path "$(RespaldoInicial)/estado.txt")) { Info 'No hay punto de restauración: lo creo primero.'; & "$PSScriptRoot\respaldo.ps1" }
$Est = "$(RespaldoInicial)/estado.txt"
New-Item -ItemType Directory -Force -Path $Respaldos | Out-Null
$Log = Join-Path $Respaldos "instalacion-$(Get-Date -Format 'yyyyMMdd-HHmmss').log"
Start-Transcript -Path $Log | Out-Null
try {
    New-Item -ItemType Directory -Force -Path $DirApks | Out-Null
    foreach ($apk in $Apks) {
        $ruta = Join-Path $DirApks $apk
        if (-not (Test-Path $ruta)) {
            Info "Descargando $apk de la última compilación publicada..."
            try { Invoke-WebRequest -UseBasicParsing -Uri "$RepoUrl/releases/download/ultima/$apk" -OutFile $ruta }
            catch { Fallo "No pude descargar $apk. Compílalo con .\gradlew.bat assembleDebug y cópialo en apks\." }
        }
    }

    for ($i = 0; $i -lt 3; $i++) {
        Info "Instalando $($Apks[$i]) ($($Paquetes[$i]))..."
        $r = A install -r (Join-Path $DirApks $Apks[$i]) 2>&1
        if ($LASTEXITCODE -ne 0 -or -not ($r -match 'Success')) { Fallo "Falló la instalación de $($Apks[$i]): $r" }
        Anotar $Est "instalado_$($Paquetes[$i])=si"
    }

    Info 'Permisos de "Continuar viendo" (uso de apps y sesiones multimedia)...'
    ShTv appops set io.github.morenoeste.tvhud.inicio GET_USAGE_STATS allow | Out-Null
    ShTv cmd notification allow_listener $OyenteMedios | Out-Null
    $g = ShTv pm grant io.github.morenoeste.tvhud.inicio com.android.providers.tv.permission.READ_EPG_DATA 2>&1
    if ($LASTEXITCODE -ne 0) { Info 'Watch Next: el sistema no concede READ_EPG_DATA (normal); se usan multimedia y apps recientes.' }
    Anotar $Est 'permisos_continuar=si'

    Info 'Poniendo Inicio HUD como pantalla de inicio...'
    $r = ShTv cmd package set-home-activity $InicioComponente
    Info "set-home-activity: $r"
    if (-not ($r -match 'Success')) {
        Aviso "set-home-activity no funcionó ($r); pruebo con el rol HOME."
        ShTv cmd role add-role-holder --user 0 android.app.role.HOME io.github.morenoeste.tvhud.inicio
    }

    if ($DesactivarLauncherOriginal) {
        $activos = ShTv pm list packages -e
        foreach ($l in $LaunchersOriginales) {
            if ($activos -contains "package:$l") {
                Info "Desactivando (reversible) $l..."
                ShTv pm disable-user --user 0 $l
                Anotar $Est "desactivado_$l=si"
            }
        }
    }

    Info 'Activando Protector HUD como protector de pantalla...'
    ShTv settings put secure screensaver_components $ProtectorComponente | Out-Null
    ShTv settings put secure screensaver_enabled 1 | Out-Null
    Anotar $Est 'protector_puesto=si'

    ShTv input keyevent KEYCODE_HOME | Out-Null
    Start-Sleep -Seconds 3
    $v = ActividadVisible
    Info "Al pulsar Inicio se ve: $v"
    if ($v -like '*tvhud.inicio*') { Info 'Listo: el botón Inicio abre Inicio HUD.'; Anotar $Est 'inicio_ok=si' }
    else {
        Aviso 'El sistema sigue abriendo su inicio de fábrica (Android TV/Google TV ignora a veces el inicio elegido).'
        Aviso 'Solución reversible: .\scripts\instalar.ps1 -DesactivarLauncherOriginal (restaurar.ps1 lo reactiva).'
    }
} finally { Stop-Transcript | Out-Null }
Info "Registro de esta instalación: $Log"
