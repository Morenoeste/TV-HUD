# Deshace todo lo de TV-HUD usando el respaldo inicial: reactiva el launcher original, lo vuelve a
# poner como inicio, restaura el protector de pantalla y desinstala las 3 apps.
# No toca apps de fábrica ni datos del TV.
. "$PSScriptRoot\comun.ps1"
Conectar
$Est = "$(RespaldoInicial)\estado.txt"
if (-not (Test-Path $Est)) { Fallo "No encuentro $Est (el respaldo inicial)." }

$desactivadosAntes = Get-Content "$(RespaldoInicial)\paquetes-desactivados.txt"
$desactivadosAhora = ShTv pm list packages -d
foreach ($l in $LaunchersOriginales) {
    if (($desactivadosAhora -contains "package:$l") -and -not ($desactivadosAntes -contains "package:$l")) {
        Info "Reactivando $l..."; ShTv pm enable $l
    }
}

Info 'Restaurando protector de pantalla...'
foreach ($k in $ClavesProtector) {
    $v = LeerEstado $Est $k
    if (-not $v -or $v -eq 'null') { ShTv settings delete secure $k | Out-Null } else { ShTv settings put secure $k $v | Out-Null }
}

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

Info 'Comparando con el respaldo...'
$antes = Get-Content "$(RespaldoInicial)\paquetes-terceros.txt" | Sort-Object
$ahora = ShTv pm list packages -3 | Sort-Object
$dif = Compare-Object $antes $ahora
if ($dif) { Aviso 'Diferencias en apps de terceros (<= antes, => ahora):'; $dif | Format-Table -AutoSize }
else { Info 'Apps de terceros: igual que en el respaldo.' }
Info "Inicio actual: $(HomeActual)"
Info 'Restauración terminada.'
