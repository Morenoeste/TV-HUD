# Instala, en orden: Inicio HUD, ¿Qué ver? y Protector HUD; pone el inicio y el protector.
# Uso: .\scripts\instalar.ps1 [-Modo auto|a|b]
#   auto (por defecto): prueba A y, si el botón Inicio no abre el HUD, pasa sola a B.
#   a: desactiva (pm disable-user, reversible) el inicio de Google TV y su asistente (setupwraith),
#      así Inicio HUD queda como único inicio.
#   b: no toca el inicio de Google TV; un servicio de accesibilidad de Inicio HUD abre el HUD al pulsar Inicio.
#   Si ninguna funciona, deja el TV con su inicio de fábrica (el HUD se abre desde Apps).
#   restaurar.ps1 deshace todo. (-DesactivarLauncherOriginal se acepta y equivale a auto.)
param([ValidateSet('auto', 'a', 'b')][string]$Modo = 'auto', [switch]$DesactivarLauncherOriginal)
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
        # Sin TV_HUD_APKS se baja siempre la última compilación (evita reinstalar APK viejos de apks\).
        if (-not $env:TV_HUD_APKS -or -not (Test-Path $ruta)) {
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
    if (-not ($r -match 'Success')) { ShTv cmd role add-role-holder --user 0 android.app.role.HOME io.github.morenoeste.tvhud.inicio 2>$null | Out-Null }

    $modoFinal = 'ninguno'
    $desactA = @()
    if ($Modo -ne 'b') {
        Info 'Opción A: Inicio HUD como único inicio (desactivo, reversible, el inicio de Google TV y su asistente)...'
        foreach ($l in $IniciosADesactivar) {
            if (PaqueteActivo $l) {
                Info "  pm disable-user $l"
                $o = ShTv pm disable-user --user 0 $l
                if ("$o" -match 'disabled-user') { $desactA += $l; Anotar $Est "desactivado_$l=si" } else { Aviso "  No se pudo desactivar ${l}: $o" }
            }
        }
        ShTv cmd package set-home-activity $InicioComponente | Out-Null
        Info "Inicio que resuelve el sistema: $(HomeActual)"
        if ((InicioAbreHud) -and (InicioAbreHud)) { $modoFinal = 'A' }
        else {
            Aviso 'Opción A no bastó: el botón Inicio no abre el HUD. Reactivo lo desactivado.'
            foreach ($l in $desactA) { ShTv pm enable $l | Out-Null; Anotar $Est "reactivado_$l=si" }
            ShTv cmd package set-home-activity $InicioComponente | Out-Null
        }
    }

    if ($modoFinal -eq 'ninguno' -and $Modo -ne 'a') {
        Info 'Opción B: el inicio de Google TV queda igual; el servicio de Inicio HUD abre el HUD con el botón Inicio...'
        $lista = SinServicioInicio (ShTv settings get secure enabled_accessibility_services)
        $nueva = if ($lista) { "${lista}:$ServicioInicio" } else { $ServicioInicio }
        ShTv settings put secure enabled_accessibility_services $nueva | Out-Null
        ShTv settings put secure accessibility_enabled 1 | Out-Null
        Anotar $Est 'accesibilidad_puesta=si'
        Start-Sleep -Seconds 8  # el sistema tarda unos segundos en conectar el servicio
        # Prueba como en el uso real: desde otra app (Ajustes), pulsar Inicio debe dejar el HUD al frente.
        function ProbarB { ShTv am start -a android.settings.SETTINGS | Out-Null; Start-Sleep -Seconds 3; return (InicioAbreHud) }
        if ((ProbarB) -and (ProbarB)) { $modoFinal = 'B' }
        else {
            Aviso 'Opción B tampoco abrió el HUD: quito el servicio y dejo el inicio de fábrica.'
            if ($lista) { ShTv settings put secure enabled_accessibility_services $lista | Out-Null } else { ShTv settings delete secure enabled_accessibility_services | Out-Null }
            $v0 = LeerEstado $Est 'accessibility_enabled'
            if ($v0 -and $v0 -ne 'null') { ShTv settings put secure accessibility_enabled $v0 | Out-Null }
            elseif (-not $lista) { ShTv settings put secure accessibility_enabled 0 | Out-Null }
        }
    }
    Anotar $Est "modo_inicio=$modoFinal"

    Info 'Activando Protector HUD como protector de pantalla...'
    ShTv settings put secure screensaver_components $ProtectorComponente | Out-Null
    ShTv settings put secure screensaver_enabled 1 | Out-Null
    Anotar $Est 'protector_puesto=si'

    switch ($modoFinal) {
        'A' { Info 'Listo (opción A): Inicio HUD es el inicio del TV. El de Google TV queda desactivado, no borrado.'; Anotar $Est 'inicio_ok=si' }
        'B' { Info 'Listo (opción B): el botón Inicio abre Inicio HUD; el inicio de Google TV sigue instalado y activo.'; Anotar $Est 'inicio_ok=si' }
        default {
            Aviso 'Ni A ni B lograron que Inicio abra el HUD. El TV queda con su inicio de fábrica;'
            Aviso 'Inicio HUD, ¿Qué ver? y el protector siguen instalados y se abren desde Apps. restaurar.ps1 lo deshace todo.'
        }
    }
    ShTv input keyevent KEYCODE_HOME | Out-Null
} finally { Stop-Transcript | Out-Null }
Info "Registro de esta instalación: $Log"
