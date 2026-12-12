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
- [ ] Confirmar que el botón Inicio abre Inicio HUD (si no, `-DesactivarLauncherOriginal`).
- [ ] Revisar `traer-registros` tras un día de uso y pasar errores a `docs/ERRORES.md`.
