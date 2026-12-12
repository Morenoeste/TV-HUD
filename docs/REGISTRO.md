# Bitácora — Tarea 20: inicio HUD

## 2026-12-12 · sesión en la nube (Claude Code)

1. **Restricción encontrada:** la sesión corre en un contenedor en la nube; `192.168.1.3:5555` es una IP de la red de la casa y no es alcanzable desde aquí (conexión rechazada). Tampoco hay un PC conectado por Remote Control que sirva (la única carpeta ofrecida es STRATA, excluida por instrucción). Por eso **no se tocó el TV**: todo lo que requiere adb quedó en scripts para correr desde el PC.
2. Etiqueta git `restauracion-inicial` creada en el commit inicial (`f5ef2a5`), antes de cualquier cambio. **Solo quedó local en la sesión:** el proxy de la sesión no permite subir etiquetas (solo la rama de trabajo). Para crearla en GitHub desde el PC: `git fetch origin && git tag restauracion-inicial f5ef2a5 && git push origin restauracion-inicial`.
3. Scripts de punto de restauración y restauración (`scripts/respaldo`, `scripts/restaurar`, versión PowerShell y bash). El respaldo se guarda fuera del repo en `~/TV-HUD-respaldos/inicial/`: apps (todas, terceros, sistema, desactivadas), launcher actual y candidatos, rol HOME, actividades preferidas, `settings list global|secure|system`, getprop, captura de pantalla y `estado.txt` con los valores que la instalación cambia.
4. Proyecto Android (Gradle, Java, sin AndroidX) con módulo común (`comun`: clima Open-Meteo de La Ceja, fondo animado por clima, estilo de cristal, notas, registro de errores) y tres apps, en el orden pedido:
   1. `inicio` — Inicio HUD (HOME + LEANBACK_LAUNCHER).
   2. `quever` — ¿Qué ver? (preguntas + catálogo local de 56 títulos, solo texto).
   3. `protector` — Protector HUD (DreamService + vista previa).
5. `scripts/instalar`: exige/crea el respaldo, instala en el orden 1→2→3, pone el inicio (`cmd package set-home-activity`, alternativa rol HOME), pone el protector (`settings put secure screensaver_components`) y deja un log en `~/TV-HUD-respaldos/`.
6. GitHub Actions (`.github/workflows/compilar.yml`) compila los APK, revisa que no haya imágenes en el repo y los publica en la versión `ultima`.
7. Verificación hecha aquí: compilación de todo el Java contra la API de Android 11 (javac + android-all); compilación completa con Gradle + lint en GitHub Actions: **éxito** (run 48925074954). APK publicados en https://github.com/Morenoeste/TV-HUD/releases/tag/ultima (`inicio-hud.apk`, `quever.apk`, `protector-hud.apk`). No se probó en un TV/emulador real.

### Pendiente en el PC (no se pudo hacer desde la nube)
- [ ] Subir la etiqueta `restauracion-inicial` (comando arriba).
- [ ] `respaldo` → `instalar` → `subir-contenido` con el TV encendido.
- [ ] Confirmar que el botón Inicio abre Inicio HUD (`instalar` prueba A y pasa sola a B; el log dice cuál quedó).
- [ ] Revisar `traer-registros` tras un día de uso y pasar errores a `docs/ERRORES.md`.

## 2026-12-12 · ampliación (pedido de la otra sesión: construir y simular, sin conectar el TV)

Sin conexión al TV ni instalación: todo se probó en la nube.

1. **Temas con selector**: `Tema` (cristal claro / rojo cómic). Baldosa **Tema** en Favoritas; el inicio lo difunde a ¿Qué ver? y al protector (`ReceptorTema`). En la vista previa del protector ↑/↓ cambia el tema. También por adb: `am start -n io.github.morenoeste.tvhud.inicio/.InicioActivity --es tema rojo_comic`.
2. **Fila "Continuar viendo"** (máx. 5, una por app, de la más reciente a la más antigua) con tres fuentes: sesiones multimedia (MediaSession, título y artista de lo que suena o está en pausa), Watch Next de Android TV (si el sistema deja leerlo) y apps recientes (UsageStats). `instalar` concede por adb el acceso al uso y el oyente multimedia; `restaurar` lo revierte.
3. **CPU**: el fondo del inicio se anima a 20 fps solo mientras se usa el control y queda estático a los 45 s sin teclas; viñeta, telaraña, líneas y trama de puntos se pintan una vez en un mapa de bits; menos partículas; el protector va a 4 fps y ya no hace paneo (la página entra completa en un marco 2:3).
4. **Pruebas unitarias** (JUnit, 20): clima (Open-Meteo y códigos WMO), notas, temas, combinación de "Continuar viendo" y recomendador (valida el catálogo y las 112 combinaciones de respuestas). Corren en la CI (`testDebugUnitTest`).
5. **Simulación en emulador Android TV 11** (GitHub Actions, `scripts/simular-emulador.sh`): respaldo → instalar → interfaz con uiautomator y capturas → CPU en reposo → ¿Qué ver? → protector (vista previa y DreamService real) → restaurar verificado; luego el mismo ciclo con los scripts PowerShell. Capturas y resultados en la versión [`simulacion`](https://github.com/Morenoeste/TV-HUD/releases/tag/simulacion).
6. Guía corta: `docs/GUIA-INSTALACION.md`.

### Rondas de simulación (emulador Android TV 11, 1080p)
| Ronda | Fallos | Qué se encontró |
|---|---|---|
| 1 | 16 | Pantalla de móvil en el emulador; `set-home-activity` no basta en Android TV; adb no puede crear carpetas en `Android/data`; `get-role-holders` no existe. |
| 2 | 7 | `instalar.sh` se cortaba al final (pipefail); difusión a apps detenidas; protector 38 % de CPU; detalles visuales. |
| 3 | 6 | adb no ve las carpetas de la app en Android 11; la prueba de "APLICACIONES" necesitaba desplazarse. |
| 4 | 0 | Todo pasa: inicio en reposo 0,1 % y protector 3,6 % de CPU. |

### Qué falta para instalar (espera autorización)
1. Activar la depuración en el TV y aceptar la huella del PC.
2. `respaldo` → `instalar` (automático: opción A y, si no basta, B) → `subir-contenido`.
3. Subir la etiqueta `restauracion-inicial` desde el PC.

## 2026-12-12 (noche) · Botón Inicio: opciones A y B

- Prueba real en el TCL: con launcherx desactivado, Inicio abría la RecoveryActivity de setupwraith. Se restauró.
- `instalar` (por defecto) prueba **A** (desactiva launcherx + setupwraith, reversible) y si Inicio no abre el HUD
  reactiva lo tocado y pasa sola a **B** (servicio de accesibilidad `ServicioInicio`). `restaurar` deshace ambas.
- Simulación en verde (commit e52eaeb): A con bash y PowerShell; A que no basta → B; B abre el HUD desde Ajustes y
  con doble pulsación; CPU en reposo 0,07 % (también con B); protector 1,9–3,0 %; restauración verificada de A y B.
- Mañana en el PC: `git pull` en la rama y `.\scripts\instalar.ps1` (baja siempre los APK nuevos).
