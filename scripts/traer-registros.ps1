# Trae los registros de errores de las 3 apps a ~\TV-HUD-respaldos\registros\ para corregir después.
. "$PSScriptRoot\comun.ps1"
Conectar
$D = Join-Path $Respaldos "registros\$(Get-Date -Format 'yyyyMMdd-HHmmss')"
New-Item -ItemType Directory -Force -Path $D | Out-Null
foreach ($p in $Paquetes) {
    A pull "/sdcard/Android/data/$p/files/registro.txt" "$D/$p.txt" 2>$null | Out-Null
    if ($LASTEXITCODE -eq 0) { Info "${p}: registro traído" } else { Info "${p}: sin registro" }
}
A logcat -d -t 2000 'TV-HUD:V' 'AndroidRuntime:E' '*:S' | Set-Content "$D/logcat.txt" -Encoding UTF8
Info "Registros en $D"
