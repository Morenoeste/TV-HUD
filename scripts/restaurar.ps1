# Deshace todo lo de TV-HUD usando el respaldo inicial: reactiva el launcher original, lo vuelve a
# poner como inicio, restaura el protector de pantalla y desinstala las 3 apps.
# No toca apps de fábrica ni datos del TV.
. "$PSScriptRoot\comun.ps1"
Conectar
$Est = "$(RespaldoInicial)/estado.txt"
if (-not (Test-Path $Est)) { Fallo "No encuentro $Est (el respaldo inicial)." }

$desactivadosAntes = Get-Content "$(RespaldoInicial)/paquetes-desactivados.txt"
$desactivadosAhora = ShTv pm list packages -d
foreach ($l in $IniciosADesactivar) {
    if (($desactivadosAhora -contains "package:$l") -and -not ($desactivadosAntes -contains "package:$l")) {
        Info "Reactivando $l..."; ShTv pm enable $l
    }
}

Info 'Restaurando protector de pantalla...'
foreach ($k in $ClavesProtector) {
    $v = LeerEstado $Est $k
    if (-not $v -or $v -eq 'null') { ShTv settings delete secure $k | Out-Null } else { ShTv settings put secure $k $v | Out-Null }
}

Info 'Quitando el servicio del botón Inicio (opción B), si estaba...'
$act = ShTv settings get secure enabled_accessibility_services
if (Select-String -Path $Est -Pattern '^enabled_accessibility_services=' -Quiet) {
    foreach ($k in $ClavesAccesibilidad) {
        $v = LeerEstado $Est $k
        if (-not $v -or $v -eq 'null') { ShTv settings delete secure $k | Out-Null } else { ShTv settings put secure $k $v | Out-Null }
    }
} elseif ("$act" -like "*$ServicioInicio*") {  # respaldo anterior a la opción B: solo se quita lo nuestro
    $resto = SinServicioInicio $act
    if ($resto) { ShTv settings put secure enabled_accessibility_services $resto | Out-Null }
    else { ShTv settings delete secure enabled_accessibility_services | Out-Null; ShTv settings put secure accessibility_enabled 0 | Out-Null }
}

ShTv cmd notification disallow_listener $OyenteMedios 2>$null | Out-Null
$instalados = ShTv pm list packages
foreach ($p in $Paquetes) {
    if ((LeerEstado $Est "ya_instalado_$p") -eq 'si') { Aviso "$p ya estaba antes del respaldo: no lo desinstalo."; continue }
    if ($instalados -contains "package:$p") { Info "Desinstalando $p..."; A uninstall $p | Out-Null }
}

$homeOrig = LeerEstado $Est 'home'
if ($homeOrig -like '*/*') {
    Info "Volviendo al inicio original: $homeOrig"
    ShTv cmd package set-home-activity $homeOrig | Out-Null
}
ShTv input keyevent KEYCODE_HOME | Out-Null

Info 'Verificando contra el respaldo...'
$problemas = $false
$antes = @(Get-Content (Join-Path (RespaldoInicial) 'paquetes-terceros.txt') | Where-Object { $_ } | Sort-Object)
$ahora = @(ShTv pm list packages -3 | Where-Object { $_ } | Sort-Object)
$dif = Compare-Object $antes $ahora
if ($dif) { Aviso 'Diferencias en apps de terceros (<= antes, => ahora):'; $dif | Format-Table -AutoSize; $problemas = $true }
else { Info 'Apps de terceros: igual que en el respaldo.' }
$dAntes = @(Get-Content (Join-Path (RespaldoInicial) 'paquetes-desactivados.txt') | Where-Object { $_ } | Sort-Object)
$dAhora = @(ShTv pm list packages -d | Where-Object { $_ } | Sort-Object)
if (Compare-Object $dAntes $dAhora) { Aviso 'Las apps desactivadas no coinciden con el respaldo.'; $problemas = $true }
foreach ($k in $ClavesProtector + @('enabled_notification_listeners') + $ClavesAccesibilidad) {
    if (-not (Select-String -Path $Est -Pattern "^$k=" -Quiet)) { continue }
    $va = LeerEstado $Est $k; $vh = (ShTv settings get secure $k)
    if ("$va" -ne "$vh") { Aviso "settings secure ${k}: antes '$va', ahora '$vh'"; $problemas = $true }
}
if ("$(ShTv settings get secure enabled_accessibility_services)" -like "*$ServicioInicio*") { Aviso 'El servicio del botón Inicio sigue activo.'; $problemas = $true }
$h = HomeActual
Info "Inicio actual: $h"
if ($h -like '*tvhud*') { Aviso 'El inicio sigue apuntando a TV-HUD.'; $problemas = $true }
if ($problemas) { Aviso 'Restauración terminada con diferencias (ver arriba).'; exit 2 }
Info 'Restauración terminada y verificada.'
