# Punto de restauración: guarda en ~\TV-HUD-respaldos (fuera del repo) lo necesario para volver
# al estado actual del TV. El primero queda como "inicial" y no se sobrescribe.
. "$PSScriptRoot\comun.ps1"
Conectar

if (Test-Path (RespaldoInicial)) {
    $Dest = Join-Path $Respaldos (Get-Date -Format 'yyyyMMdd-HHmmss')
    Info "Ya existe el respaldo inicial; guardo uno adicional en $Dest"
} else { $Dest = RespaldoInicial }
New-Item -ItemType Directory -Force -Path $Dest | Out-Null

Info 'Guardando lista de apps, launcher y configuración...'
ShTv getprop | Set-Content "$Dest/getprop.txt" -Encoding UTF8
ShTv pm list packages -f -U --show-versioncode | Set-Content "$Dest/paquetes-todos.txt" -Encoding UTF8
ShTv pm list packages -3 | Set-Content "$Dest/paquetes-terceros.txt" -Encoding UTF8
ShTv pm list packages -s | Set-Content "$Dest/paquetes-sistema.txt" -Encoding UTF8
ShTv pm list packages -d | Set-Content "$Dest/paquetes-desactivados.txt" -Encoding UTF8
foreach ($ns in 'global', 'secure', 'system') { ShTv settings list $ns | Set-Content "$Dest/settings-$ns.txt" -Encoding UTF8 }
ShTv cmd package resolve-activity -a android.intent.action.MAIN -c android.intent.category.HOME | Set-Content "$Dest/home-resolucion.txt" -Encoding UTF8
ShTv cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME | Set-Content "$Dest/home-candidatos.txt" -Encoding UTF8
ShTv dumpsys role | Set-Content "$Dest/roles.txt" -Encoding UTF8
ShTv dumpsys package preferred-xml 2>&1 | Set-Content "$Dest/preferidas.xml" -Encoding UTF8
try { ShTv screencap -p /sdcard/tvhud-captura.png | Out-Null; A pull /sdcard/tvhud-captura.png "$Dest/captura-antes.png" | Out-Null; ShTv rm /sdcard/tvhud-captura.png | Out-Null } catch { Aviso 'No se pudo tomar captura (no es grave).' }

$est = "$Dest/estado.txt"
$terceros = Get-Content "$Dest/paquetes-terceros.txt"
@(
    "fecha=$(Get-Date -Format o)"
    "tv=$Tv"
    "modelo=$(ShTv getprop ro.product.model)"
    "android=$(ShTv getprop ro.build.version.release)"
    "home=$(HomeActual)"
) | Set-Content $est -Encoding UTF8
foreach ($k in $ClavesProtector) { Anotar $est "$k=$(ShTv settings get secure $k)" }
Anotar $est "enabled_notification_listeners=$(ShTv settings get secure enabled_notification_listeners)"
foreach ($k in $ClavesAccesibilidad) { Anotar $est "$k=$(ShTv settings get secure $k)" }
foreach ($p in $Paquetes) { if ($terceros -contains "package:$p") { Anotar $est "ya_instalado_$p=si" } }

Info "Respaldo listo en: $Dest"
Get-Content $est
