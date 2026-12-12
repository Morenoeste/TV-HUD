# Errores y pendientes para corregir

Formato: fecha · dónde · qué pasó · estado.

| Fecha | Dónde | Qué pasó | Estado |
|---|---|---|---|
| 2026-12-12 | Sesión en la nube | El TV (`192.168.1.3:5555`) no es alcanzable desde el contenedor en la nube; no se pudo crear el respaldo real ni instalar. | Pendiente: correr los scripts desde el PC. |
| 2026-12-12 | Sesión en la nube | `dl.google.com` (Android SDK) está bloqueado en la red de la sesión: no se pudo compilar con Gradle aquí; se compiló el Java contra `android-all` y la compilación completa se hace en GitHub Actions. | Resuelto con CI. |
| 2026-12-12 | Sesión en la nube | El proxy rechazó subir la etiqueta `restauracion-inicial` (HTTP 403); quedó solo local. | Pendiente: `git tag restauracion-inicial f5ef2a5 && git push origin restauracion-inicial` desde el PC. |
| 2026-12-12 | `quever` | `InputStream.readAllBytes()` es de API 33 y el TV es API 30: habría cerrado la app al leer el catálogo. | Corregido antes de publicar. |
| 2026-12-12 | `protector` | El paneo de páginas altas movía la vista y recortaba la imagen. | Corregido: se anima la matriz de la imagen. |

| 2026-12-12 | Notas | PowerShell 5.1 guarda `notas.txt` con BOM: la primera línea `# comentario` se mostraba como nota (con un carácter invisible). Archivos ANSI del Bloc de notas reventaban la lectura UTF-8. | Corregido: se quita el BOM y se lee como Latin-1 si no es UTF-8 (prueba unitaria). |
| 2026-12-12 | Clima | El `Handler` estático se creaba al cargar la clase (fallaba fuera del hilo principal y en pruebas). | Corregido: se crea al pedir el clima. |
| 2026-12-12 | Protector | Una imagen dañada en la carpeta del cómic dejaba la página en blanco. | Corregido: se salta y se quita de la lista. |
| 2026-12-12 | Simulación 1 | El emulador arrancó con pantalla de móvil (320×640): la interfaz quedaba recortada y las pruebas de interfaz fallaban. | Corregido: perfil `tv_1080p`. |
| 2026-12-12 | Simulación 1 · instalar | `cmd package set-home-activity` responde "Success" pero Android TV **sigue abriendo su launcher** al pulsar Inicio. La verificación con `resolve-activity` no lo detectaba. | Corregido: `instalar` comprueba la actividad visible tras pulsar Inicio y, si no es Inicio HUD, propone `-DesactivarLauncherOriginal` (probado: así sí funciona y `restaurar` lo reactiva). |
| 2026-12-12 | Simulación 1 · subir-contenido | Android 11 no deja a adb crear `/sdcard/Android/data/<app>/files` ("Permission denied"): no se subían notas ni cómic. | Corregido: las apps crean sus carpetas al recibir `ReceptorPreparar`; el script lo envía antes de copiar. |
| 2026-12-12 | Simulación 1 · respaldo | `cmd role get-role-holders` no existe en Android 11. | Corregido: se guarda `dumpsys role`. |
| 2026-12-12 | Simulación 1 · CPU | Protector a 6 fps: 4,87 % de un núcleo en el emulador (al límite). | Bajado a 4 fps; ver resultado de la simulación 2. |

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
- **Botón Inicio en Google TV:** algunos Google TV siguen abriendo su launcher aunque haya otro inicio elegido. Solución reversible: `instalar -DesactivarLauncherOriginal`; `restaurar` lo reactiva.
- **Modo ambiente de Google TV:** si el TV sigue mostrando su modo ambiente, revisar *Ajustes → Sistema → Modo ambiente / Protector de pantalla* y elegir "Protector HUD".
- **"Protector ahora"** usa `com.android.systemui.Somnambulator`; si el fabricante lo quitó, abre los ajustes del protector.
- **Búsqueda de ¿Qué ver?:** usa la búsqueda global de Google TV; si no responde, cae a YouTube o muestra un aviso para buscar por voz.
