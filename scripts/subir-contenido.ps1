# Sube páginas de cómic y notas desde ~\TV-HUD-privado (solo en el PC, nunca en el repo):
#   ~\TV-HUD-privado\comic\*.jpg|png|webp  -> protector
#   ~\TV-HUD-privado\notas.txt             -> inicio y protector (una nota por línea)
# Uso: .\scripts\subir-contenido.ps1 [-Limpiar]   (-Limpiar borra antes las páginas que había en el TV)
param([switch]$Limpiar)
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
ShTv ls "$Data/$P/files/comic" 2>$null | Out-Null
if ($LASTEXITCODE -ne 0) { Fallo "No existe $Data/$P/files/comic. ¿Está instalado el protector? Corre primero .\scripts\instalar.ps1" }
if ($Limpiar) { ShTv rm -f "$Data/$P/files/comic/*" | Out-Null; Info 'Páginas anteriores borradas del TV.' }
A push $notas "$Data/$P/files/notas.txt" | Out-Null
A push $notas "$Data/$I/files/notas.txt" | Out-Null
Info 'Notas subidas.'
$n = 0
Get-ChildItem (Join-Path $Privado 'comic') -File | Where-Object { $_.Extension -match '^\.(jpe?g|png|webp)$' } | Sort-Object Name | ForEach-Object {
    A push $_.FullName "$Data/$P/files/comic/" | Out-Null; $n++
}
Info "$n páginas de cómic subidas."
