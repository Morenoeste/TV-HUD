# TV-HUD

Inicio HUD para Google TV / Android TV (tema cristal, acentos rojo y azul arácnidos, **sin logos ni imágenes con copyright en el repo**).
Pensado para un TCL de 55" con Google TV (Android TV 11) en `192.168.1.3`.

| App | Paquete | Qué hace |
|---|---|---|
| **Inicio HUD** | `io.github.morenoeste.tvhud.inicio` | Pantalla de inicio: hora, fecha, clima de **La Ceja (Antioquia)** con fondo según el clima (sol, nubes, niebla, llovizna, lluvia, tormenta, noche estrellada), fila **Continuar viendo** (hasta 10, desplazamiento lateral), favoritas, todas las apps, notas, **selector de tema** (cristal claro / rojo cómic) y acceso al inicio original. |
| **¿Qué ver?** | `io.github.morenoeste.tvhud.quever` | Pregunta con quién, cuánto tiempo y qué ánimo; recomienda 3 títulos de un catálogo local (`quever/src/main/assets/catalogo.json`, solo texto) y los busca en Google TV. |
| **Protector HUD** | `io.github.morenoeste.tvhud.protector` | Protector de pantalla (DreamService): reloj, clima, notas y páginas de cómic con paneo lento. Las páginas se suben desde el PC. |

El clima sale de [Open-Meteo](https://open-meteo.com) (sin clave). Sin root, sin flashear, sin tocar datos del TV.

## Uso rápido (desde el PC, en la misma red del TV)

Requisitos: [Android platform-tools](https://developer.android.com/tools/releases/platform-tools) (`adb`) en el PATH y en el TV
*Ajustes → Sistema → Acerca de → pulsar 7 veces "Compilación del SO"*, luego *Opciones de desarrollador → Depuración USB* (y depuración por red si aparece). La primera vez acepta la huella del PC en la pantalla del TV.

Windows (PowerShell, en la carpeta del repo):

```powershell
Set-ExecutionPolicy -Scope Process Bypass   # solo para esta ventana
.\scripts\respaldo.ps1          # 1. punto de restauración (~\TV-HUD-respaldos\inicial)
.\scripts\instalar.ps1          # 2. instala en orden: inicio, ¿qué ver?, protector
.\scripts\subir-contenido.ps1   # 3. cómic y notas desde ~\TV-HUD-privado
.\scripts\restaurar.ps1         # deshacer TODO
```

Linux / macOS / WSL: los mismos nombres con `.sh` (`./scripts/respaldo.sh`, …). Otra IP: `TV_IP=192.168.1.50 ./scripts/instalar.sh` o `$env:TV_IP='…'`.

`instalar` descarga los APK de la versión [`ultima`](https://github.com/Morenoeste/TV-HUD/releases/tag/ultima) (la compila GitHub Actions) o usa los que pongas en `apks/`.
Botón Inicio: `instalar` prueba la **opción A** (desactiva, sin borrar, el inicio de Google TV y su asistente `setupwraith`) y, si Inicio sigue sin abrir el HUD, pasa sola a la **opción B** (servicio de accesibilidad que abre el HUD con el botón Inicio, sin tocar el inicio de Google TV). `restaurar` deshace ambas. Forzar una: `-Modo a|b` (`--modo a|b` en bash).

## Restaurar

`scripts/restaurar.(ps1|sh)` usa el respaldo inicial para: reactivar el launcher de fábrica si se desactivó, volver a ponerlo como inicio, devolver los valores originales del protector de pantalla, desinstalar las 3 apps (solo esas) y comparar las apps de terceros con las del respaldo.
La etiqueta git `restauracion-inicial` marca el estado del repo antes de este trabajo (commit `f5ef2a5`; si aún no está en GitHub: `git tag restauracion-inicial f5ef2a5 && git push origin restauracion-inicial`).

## Contenido privado (cómic, notas)

Las páginas de cómic, portadas y logos **nunca van al repo** (`.gitignore` bloquea imágenes y la CI falla si aparece alguna).
Ponlas en `~/TV-HUD-privado/comic/` (jpg/png/webp, orden alfabético) y las notas en `~/TV-HUD-privado/notas.txt` (una por línea); `subir-contenido` las copia a la carpeta de cada app en el TV.

## Compilar

`./gradlew assembleDebug` (JDK 17 + Android SDK 34). La firma es una clave de depuración compartida: ver `firma/LEEME.md`.

## Continuar viendo

YouTube, Netflix, Max y Disney+ publican su "seguir viendo" solo para el launcher del sistema (Watch Next / Google TV, permiso de firma del sistema): **ningún launcher de terceros puede leerlo sin root**. Spotify tampoco lo publica. Inicio HUD combina lo que sí se puede leer: la **sesión multimedia** de lo que suena o está en pausa (título y artista, incluido Spotify) y las **apps usadas recientemente**; al abrir la tarjeta, cada app muestra su propio "seguir viendo". Detalle en `docs/ERRORES.md`.

## CPU

En reposo (45 s sin tocar el control) el fondo queda quieto y solo se redibuja el reloj cada minuto. Medido en el emulador Android TV 11 a 1080p: inicio en reposo 0,1 %, protector 3,6 % de un núcleo (con cambio de página cada 25 s).

## Pruebas y simulación

- `./gradlew testDebugUnitTest`: 21 pruebas unitarias (clima, notas, temas, Continuar viendo, recomendador y catálogo).
- GitHub Actions corre `scripts/simular-emulador.sh` en un emulador Android TV 11: respaldo → instalar → interfaz → CPU → ¿Qué ver? → protector → restaurar (bash y PowerShell). Capturas en la versión [`simulacion`](https://github.com/Morenoeste/TV-HUD/releases/tag/simulacion).
- Guía corta: `docs/GUIA-INSTALACION.md`.

## Errores y bitácora

- `docs/REGISTRO.md`: qué se hizo y en qué orden.
- `docs/ERRORES.md`: errores conocidos y pendientes para corregir.
- `scripts/traer-registros.(ps1|sh)`: trae del TV el `registro.txt` de cada app (errores y cierres) y un logcat filtrado.

## Portadas del protector (Dropbox → PC → TV)

Las portadas viven en una carpeta **privada** de Dropbox (`TV-HUD/Portadas`) que Dropbox sincroniza al PC.
`scripts/subir-contenido.ps1` las toma de ahí por defecto (`~\Dropbox\TV-HUD\Portadas`; otra ruta con `-Portadas`)
y las pasa al TV por adb junto con los resúmenes (`contenido/portadas.txt`). El TV no se conecta a Dropbox, no guarda
claves ni usa enlaces públicos, y el repo no contiene imágenes. Nombra cada portada con su número (`001.jpg`…).
