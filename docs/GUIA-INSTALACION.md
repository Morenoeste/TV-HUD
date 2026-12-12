# Guía corta de instalación (cuando autorices conectar el TV)

**Antes:** PC en la misma red que el TV (`192.168.1.3`), con [platform-tools](https://developer.android.com/tools/releases/platform-tools) (`adb`) en el PATH y una copia de este repo.

## 1. Preparar el TV (una sola vez)
1. *Ajustes → Sistema → Acerca de →* pulsa 7 veces **Compilación del SO** (activa Opciones de desarrollador).
2. *Ajustes → Sistema → Opciones de desarrollador →* activa **Depuración USB** (y **Depuración por red/ADB por red** si aparece).
3. Desde el PC: `adb connect 192.168.1.3:5555` y **acepta la huella** que aparece en el TV ("Permitir siempre").

## 2. Instalar (Windows, PowerShell en la carpeta del repo)
```powershell
Set-ExecutionPolicy -Scope Process Bypass
.\scripts\respaldo.ps1         # punto de restauración → ~\TV-HUD-respaldos\inicial
.\scripts\instalar.ps1         # inicio → ¿qué ver? → protector, permisos y protector de pantalla
.\scripts\subir-contenido.ps1  # cómic (~\TV-HUD-privado\comic) y notas (~\TV-HUD-privado\notas.txt)
```
- `instalar` crea el respaldo si no existe, descarga los APK de la versión `ultima` (o usa `apks\`), concede los permisos de **Continuar viendo** (acceso al uso y a sesiones multimedia) y deja un log en `~\TV-HUD-respaldos\`.
- **Botón Inicio (automático):** `instalar` prueba primero la **opción A** y, si el botón Inicio sigue sin abrir el HUD, pasa sola a la **opción B**:
  - **A:** desactiva (`pm disable-user`, reversible; no borra) el inicio de Google TV (`launcherx`) y su asistente (`setupwraith`, cuya *RecoveryActivity* se quedaba con el botón Inicio en el TCL). Inicio HUD queda como único inicio.
  - **B:** si A no basta, reactiva lo que desactivó y deja el inicio de Google TV intacto; activa el servicio **"Inicio HUD: botón Inicio"** (accesibilidad), que abre el HUD al pulsar Inicio. No lee la pantalla.
  - Si ninguna funciona, el TV queda con su inicio de fábrica y las apps se abren desde *Apps*. El log dice qué opción quedó (`modo_inicio=` en `~\TV-HUD-respaldos\inicial\estado.txt`).
  - Forzar una: `.\scripts\instalar.ps1 -Modo a` o `-Modo b`.
- Tema: baldosa **Tema** en Favoritas (cristal claro ↔ rojo cómic). En la vista previa del protector, ↑/↓ cambia el tema.

Linux/macOS: los mismos scripts con `.sh`.

## 3. Restaurar todo
```powershell
.\scripts\restaurar.ps1
```
Reactiva el inicio de fábrica y su asistente (si se desactivaron) y lo vuelve a poner, quita el servicio del botón Inicio (opción B), devuelve los ajustes del protector y del acceso a notificaciones, desinstala solo las 3 apps de TV-HUD y **verifica** contra el respaldo (sale con aviso si algo no coincide).

## 4. Si algo falla
`.\scripts\traer-registros.ps1` trae los registros de las apps a `~\TV-HUD-respaldos\registros\`; anota el error en `docs/ERRORES.md`.

## Portadas de cómic y sus resúmenes (protector)

- **Imágenes:** en tu carpeta privada de Dropbox `TV-HUD/Portadas`, sincronizada en el PC (`~\Dropbox\TV-HUD\Portadas`).
  Si esa carpeta no existe se usa `~\TV-HUD-privado\comic\`; otra ruta: `-Portadas 'D:\ruta'`.
  Nunca van al repo (el `.gitignore` bloquea jpg/png/webp). El TV no se conecta a Dropbox ni guarda claves ni enlaces:
  el script las pasa del PC al TV por adb.
  Nómbralas con el número del cómic: `001.jpg`, `002.jpg` … `050.jpg` (sirve también `ASM-1.png`: cuenta el primer número).
  Salen de tus propios cómics (escaneos, fotos o capturas de los que tienes o compraste).
- **Resúmenes:** `contenido/portadas.txt` (tanda 1: #1 a #50, texto propio). Para editarlos sin tocar el repo,
  copia ese archivo a `~\TV-HUD-privado\portadas.txt`: si existe, se usa ese.
- **Subir al TV:** `.\scripts\subir-contenido.ps1` (con `-Limpiar` borra antes las portadas que había).
- **En el TV:** ←/→ (o ⏮/⏭) pasan de portada, OK o ⏯ pausan y continúan; debajo de esos controles el resumen
  aparece en tarjetas apiladas. Cualquier otra tecla cierra el protector.
