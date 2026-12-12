# Errores y pendientes para corregir

Formato: fecha · dónde · qué pasó · estado.

| Fecha | Dónde | Qué pasó | Estado |
|---|---|---|---|
| 2026-12-12 | Sesión en la nube | El TV (`192.168.1.3:5555`) no es alcanzable desde el contenedor en la nube; no se pudo crear el respaldo real ni instalar. | Pendiente: correr los scripts desde el PC. |
| 2026-12-12 | Sesión en la nube | `dl.google.com` (Android SDK) está bloqueado en la red de la sesión: no se pudo compilar con Gradle aquí; se compiló el Java contra `android-all` y la compilación completa se hace en GitHub Actions. | Resuelto con CI. |
| 2026-12-12 | Sesión en la nube | El proxy rechazó subir la etiqueta `restauracion-inicial` (HTTP 403); quedó solo local. | Resuelto desde el PC (Tarea 20). |
| 2026-12-12 | `quever` | `InputStream.readAllBytes()` es de API 33 y el TV es API 30: habría cerrado la app al leer el catálogo. | Corregido antes de publicar. |
| 2026-12-12 | `protector` | El paneo de páginas altas movía la vista y recortaba la imagen. | Corregido: se anima la matriz de la imagen. |

| 2026-12-12 | Notas | PowerShell 5.1 guarda `notas.txt` con BOM: la primera línea `# comentario` se mostraba como nota (con un carácter invisible). Archivos ANSI del Bloc de notas reventaban la lectura UTF-8. | Corregido: se quita el BOM y se lee como Latin-1 si no es UTF-8 (prueba unitaria). |
| 2026-12-12 | Clima | El `Handler` estático se creaba al cargar la clase (fallaba fuera del hilo principal y en pruebas). | Corregido: se crea al pedir el clima. |
| 2026-12-12 | Protector | Una imagen dañada en la carpeta del cómic dejaba la página en blanco. | Corregido: se salta y se quita de la lista. |
| 2026-12-12 | Simulación 1 | El emulador arrancó con pantalla de móvil (320×640): la interfaz quedaba recortada y las pruebas de interfaz fallaban. | Corregido: perfil `tv_1080p`. |
| 2026-12-12 | Simulación 1 · instalar | `cmd package set-home-activity` responde "Success" pero Android TV **sigue abriendo su launcher** al pulsar Inicio. La verificación con `resolve-activity` no lo detectaba. | Corregido: `instalar` comprueba la actividad visible tras pulsar Inicio y, si no es Inicio HUD, propone `-DesactivarLauncherOriginal` (probado: así sí funciona y `restaurar` lo reactiva). |
| 2026-12-12 | Simulación 1 · subir-contenido | Android 11 no deja a adb crear `/sdcard/Android/data/<app>/files` ("Permission denied"): no se subían notas ni cómic. | Corregido: las apps crean sus carpetas al recibir `ReceptorPreparar`; el script lo envía antes de copiar. |
| 2026-12-12 | Simulación 1 · respaldo | `cmd role get-role-holders` no existe en Android 11. | Corregido: se guarda `dumpsys role`. |
| 2026-12-12 | Simulación 1 · CPU | Protector a 6 fps: 4,87 % de un núcleo en un emulador de 320×640 (no representativo). | Ver simulación 2. |
| 2026-12-12 | Simulación 2 · instalar.sh | Con `set -o pipefail`, `grep -m1` cortaba la tubería de `dumpsys` y `set -e` abortaba `instalar.sh` justo al final (la instalación sí quedaba hecha). | Corregido (`|| true` en la consulta). |
| 2026-12-12 | Simulación 2 · subir-contenido | La difusión `ReceptorPreparar` no llega a apps recién instaladas que nunca se abrieron (estado "detenida"). | Corregido: `am broadcast -f 32` (incluye apps detenidas). |
| 2026-12-12 | Simulación 2 · CPU | A 1080p: inicio en reposo 1,9–4,6 % (al límite) y protector a 4 fps **38 %**. Cada cuadro a pantalla completa cuesta ~2–4 % por fps en el emulador. | Corregido: reloj solo al cambiar de minuto, notas sin fundido en reposo, protector con fondo quieto y fundido corto de página. Simulación 3: inicio 0,1–1,3 %, protector 0,5 % (vista previa y DreamService real). |
| 2026-12-12 | Simulación 2 · interfaz | Nubes opacas tapaban la hora y el clima; en rojo cómic el texto de la baldosa enfocada se veía doble (sombra negra sobre amarillo); al enfocar Favoritas se ocultaba el título "Continuar viendo"; foco cian poco legible en ¿Qué ver?; "Buenos días" a las 3 a. m. | Corregido: nubes suaves pre-renderizadas, sin sombra en baldosas cómic, desplazamiento al inicio en las dos primeras filas, foco azul y panel más denso, "Buenas noches" antes de las 5. |
| 2026-12-12 | Simulación 3 · subir-contenido | En Android 11 la app crea su carpeta en `Android/data`, pero adb no la ve (`ls` falla), así que no se podía copiar. | Plan B: `run-as` escribe en la memoria interna de la app (APK de depuración); las apps leen de ambas carpetas. Simulación 4: funciona con bash y PowerShell. |
| 2026-12-12 | Simulación 4 | **Todas las verificaciones pasan** (instalación, interfaz, temas, ¿Qué ver?, protector real, CPU, restauración verificada con bash y PowerShell). CPU: inicio en reposo 0,10–0,13 %, protector 3,6 % con páginas. | — |
| 2026-12-12 | Protector / CPU | Con la animación escalonada de tarjetas el protector midió 5,10 % de CPU (> 5 %) en una ejecución de la simulación. | Una sola animación para la pila y fundidos en capa de hardware; aun así el protector real dio 5,6 %. Arreglo final: tarjetas creadas una vez y reutilizadas, y 40 s por portada (antes 25 s). |
| 2026-12-12 | Protector | Pedido: solo portadas (no cómics completos), con controles atrás / pausa / siguiente y el resumen de cada portada en tarjetas apiladas debajo. | Hecho: `Resumenes` + `contenido/portadas.txt` (tanda 1, #1-#50), protector real interactivo; pruebas unitarias y pasos nuevos en la simulación. |
| 2026-12-12 | Continuar viendo | Ajuste pedido: de 4-5 a hasta 10 tarjetas, en cinta con desplazamiento lateral (como la del TV). | Hecho (`ContinuarViendo.MAXIMO = 10`, `HorizontalScrollView`); prueba unitaria y paso de simulación. |
| 2026-12-12 | Interfaz | Las nubes tenían bordes rectos (círculos recortados por el borde del sprite). | Corregido. |
| 2026-12-12 | PC · Tarea 20 · etiqueta | `restauracion-inicial` subida a GitHub apuntando a `f5ef2a5`. Respaldo inicial real del TV creado en `~\TV-HUD-respaldos\inicial` (launcherx, protector Backdrop). | Resuelto. |
| 2026-12-12 | PC · Tarea 20 · instalar.ps1 | El repo es **privado**: la descarga de `releases/download/ultima/*.apk` con `Invoke-WebRequest` sin autenticación no funciona. El PC no tiene JDK ni Android SDK para compilar. No se instaló nada; se corrió `restaurar.ps1` y verificó el TV igual al respaldo. | Pendiente: bajar los 3 APK de la release `ultima` (navegador con sesión de GitHub) a `repo\apks\` y repetir `instalar.ps1 -DesactivarLauncherOriginal`. Mejora sugerida: que el script use `gh release download` o un token si existe. |
| 2026-12-12 | PC · Tarea 20 · portadas | marvel.com y comics.org responden 403 a descargas automáticas; el CDN de imágenes de marvel.fandom.com también (403). No se descargó ninguna portada. | Pendiente: decidir fuente/método (ver reporte de la tarea). |
| 2026-12-12 | PC · TCL real · botón Inicio | Con `-DesactivarLauncherOriginal` (launcherx desactivado), Inicio abrió `com.google.android.tungsten.setupwraith/.RecoveryActivity` (HOME prioridad 1) en vez de Inicio HUD (prioridad 0). Se restauró y el TV quedó de fábrica. | Corregido: `instalar` (por defecto `-Modo auto`) prueba la **opción A** (desactiva también `setupwraith`, reversible) y, si Inicio no abre el HUD, reactiva lo tocado y pasa sola a la **opción B** (servicio de accesibilidad `ServicioInicio` que abre el HUD con el botón Inicio, sin tocar launcherx). `restaurar` reactiva todo y quita el servicio. Simulado en el emulador: A, A que no basta → B, y restauración de ambas. |
| 2026-12-12 | Simulación · opción B | El servicio se activó pero no abrió el HUD: el inicio de fábrica ya estaba al frente (sin cambio de ventana que avisar) y el emulador no pasa la tecla Inicio a los servicios de accesibilidad. Además vigilaba `com.android.tv.settings` (FallbackHome, prioridad -1000): abrir Ajustes habría tapado Ajustes. | Corregido: al activarse, si lo último al frente era el inicio de fábrica, abre el HUD; se ignoran inicios con prioridad negativa; `instalar` prueba B desde Ajustes → Inicio, como en el uso real. |
| 2026-12-12 | Simulación · opción B | Con la corrección, B pasó (Inicio abre el HUD, también desde Ajustes). La medición de CPU dio 56 % porque se tomó 15 s después de la última tecla, con el fondo aún animado (el reposo empieza a los 45 s). | Corregido en la prueba: se mide tras 50 s sin teclas, igual que la sección 3. |
| 2026-12-12 | Simulación · opción B | Dos pulsaciones de Inicio en menos de 1,5 s dejaban el inicio de fábrica: el antirrebote descartaba el segundo aviso. | Corregido: antirrebote de 0,6 s y, si un aviso cae dentro, se vuelve a revisar al terminar; prueba nueva de doble pulsación. |

## "Continuar viendo": qué se puede y qué no (sin root)

| App | ¿Expone su "continuar viendo" a otro launcher? | Qué muestra Inicio HUD |
|---|---|---|
| YouTube | No: publica en Watch Next / Google TV, que solo lee el launcher del sistema (permiso `ACCESS_ALL_EPG_DATA`, firma del sistema). | Lo que suena o está en pausa (sesión multimedia, con título) y, si no, la app como reciente. |
| Netflix | No: integración propia con el launcher de Google TV. | Sesión multimedia mientras reproduce o pausa; si no, reciente. |
| HBO Max (Max) | No (Watch Next / Google TV). | Igual que Netflix. |
| Disney+ | No (Watch Next / Google TV). | Igual que Netflix. |
| Spotify | No publica Watch Next en TV, pero **sí** expone su sesión multimedia. | Canción y artista mientras la sesión sigue viva. |

Alternativa propuesta (ya implementada): sesiones multimedia + apps recientes; al abrir la tarjeta, la app muestra su propio "seguir viendo" con el episodio exacto. Si se quiere la fila exacta del sistema, la baldosa **Inicio original** abre el launcher de Google TV.

## Riesgos conocidos (sin probar en el TV real)
- **El emulador no es el TCL:** CPU, GPU, launcher (Google TV `launcherx` en vez de `tvlauncher`) y apps de streaming difieren. Repetir `traer-registros` tras instalar.
- **Protector 3,6 % en el emulador:** dentro de la meta pero con poco margen; si en el TV pasa de 5 %, subir `CADA_PAGINA` (25 s) en `VistaProtector`.
- **Botón Inicio en Google TV:** Google TV sigue abriendo su launcher (o la RecoveryActivity de setupwraith) aunque haya otro inicio elegido. `instalar` prueba A (desactivar launcherx + setupwraith, reversible) y si no basta pasa a B (servicio del botón Inicio); `restaurar` deshace ambas.
- **Modo ambiente de Google TV:** si el TV sigue mostrando su modo ambiente, revisar *Ajustes → Sistema → Modo ambiente / Protector de pantalla* y elegir "Protector HUD".
- **"Protector ahora"** usa `com.android.systemui.Somnambulator`; si el fabricante lo quitó, abre los ajustes del protector.
- **Búsqueda de ¿Qué ver?:** usa la búsqueda global de Google TV; si no responde, cae a YouTube o muestra un aviso para buscar por voz.
