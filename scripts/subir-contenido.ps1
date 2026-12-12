# Sube páginas de cómic y notas desde ~\TV-HUD-privado (solo en el PC, nunca en el repo):
#   ~\TV-HUD-privado\comic\*.jpg|png|webp  -> protector
#   ~\TV-HUD-privado\notas.txt             -> inicio y protector (una nota por línea)
#   ~\TV-HUD-privado\portadas.txt          -> protector: resumen de cada portada en tarjetas
#                                             (si no existe, se usa contenido\portadas.txt del repo)
# Las portadas se emparejan con su resumen por el número del nombre: 001.jpg <-> "## 1 | ...".
# Uso: .\scripts\subir-contenido.ps1 [-Limpiar]   (-Limpiar borra antes las páginas que había en el TV)
# Portadas: por defecto la carpeta de Dropbox sincronizada en este PC (~\Dropbox\TV-HUD\Portadas);
# si no existe, ~\TV-HUD-privado\comic. Otra ruta: -Portadas 'D:\mis\portadas'. El TV no toca Dropbox.
param([switch]$Limpiar, [string]$Portadas)
. "$PSScriptRoot\comun.ps1"
Conectar
New-Item -ItemType Directory -Force -Path (Join-Path $Privado 'comic') | Out-Null
$notas = Join-Path $Privado 'notas.txt'
if (-not (Test-Path $notas)) { "# Una nota por línea`nRegar las plantas" | Set-Content $notas -Encoding UTF8 }

$Data = '/sdcard/Android/data'
$P = 'io.github.morenoeste.tvhud.protector'
$I = 'io.github.morenoeste.tvhud.inicio'
# Android 11 no deja a adb crear carpetas en Android/data: que cada app cree las suyas.
foreach ($paq in $P, $I) { ShTv am broadcast -f 32 -n "$paq/io.github.morenoeste.tvhud.comun.ReceptorPreparar" | Out-Null }
Start-Sleep -Seconds 2

# Destino: Android/data/<app>/files; si adb no puede escribir ahí, plan B con run-as (memoria interna).
$Modo = @{}
foreach ($paq in $P, $I) {
    if (ShTv "ls -d $Data/$paq/files 2>/dev/null") { $Modo[$paq] = 'externo' }
    else {
        ShTv run-as $paq true 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) { $Modo[$paq] = 'interno' }
        else { Aviso "Diagnóstico: $(ShTv "ls -la $Data/ 2>&1 | head -5")"; Fallo "No puedo escribir en la carpeta de $paq (ni en Android/data ni con run-as)." }
    }
    Info "${paq}: carpeta $($Modo[$paq])"
}

function Subir($paq, $origen, $destino) {
    if ($Modo[$paq] -eq 'externo') { A push $origen "$Data/$paq/files/$destino" | Out-Null }
    else {
        $dir = Split-Path $destino -Parent
        if ($dir) { ShTv run-as $paq mkdir -p "files/$($dir -replace '\\','/')" | Out-Null }
        # cmd.exe/sh para pasar el archivo binario por la entrada estándar sin que PowerShell lo convierta en texto
        $d = $destino -replace '\\', '/'
        if ($IsLinux -or $IsMacOS) { & sh -c "adb -s '$Tv' exec-in ""run-as $paq sh -c 'cat > files/$d'"" < '$origen'" }
        else { & cmd /c "adb -s $Tv exec-in ""run-as $paq sh -c 'cat > files/$d'"" < ""$origen""" }
    }
}

if ($Limpiar) {
    if ($Modo[$P] -eq 'externo') { ShTv "rm -f $Data/$P/files/comic/*" | Out-Null } else { ShTv run-as $P sh -c "'rm -f files/comic/*'" | Out-Null }
    Info 'Páginas anteriores borradas del TV.'
}
Subir $P $notas 'notas.txt'
Subir $I $notas 'notas.txt'
Info 'Notas subidas.'
$res = Join-Path $Privado 'portadas.txt'
if (-not (Test-Path $res)) { $res = Join-Path $PSScriptRoot '..\contenido\portadas.txt' }
if (Test-Path $res) {
    Subir $P $res 'portadas.txt'
    Info "Resúmenes de portadas subidos ($((Select-String -Path $res -Pattern '^## ').Count) números, desde $res)."
}
$n = 0
if (-not $Portadas) {
    $dbx = Join-Path $HOME 'Dropbox\TV-HUD\Portadas'
    $Portadas = if (Test-Path $dbx) { $dbx } else { Join-Path $Privado 'comic' }
}
if (-not (Test-Path $Portadas)) { Fallo "No existe la carpeta de portadas: $Portadas" }
Info "Portadas desde: $Portadas"
Get-ChildItem $Portadas -File | Where-Object { $_.Extension -match '^\.(jpe?g|png|webp)$' } | Sort-Object Name | ForEach-Object {
    Subir $P $_.FullName "comic/$($_.Name)"; $n++
}
Info "$n portadas subidas."
