# Errores y pendientes para corregir

Formato: fecha · dónde · qué pasó · estado.

| Fecha | Dónde | Qué pasó | Estado |
|---|---|---|---|
| 2026-12-12 | Sesión en la nube | El TV (`192.168.1.3:5555`) no es alcanzable desde el contenedor en la nube; no se pudo crear el respaldo real ni instalar. | Pendiente: correr los scripts desde el PC. |
| 2026-12-12 | Sesión en la nube | `dl.google.com` (Android SDK) está bloqueado en la red de la sesión: no se pudo compilar con Gradle aquí; se compiló el Java contra `android-all` y la compilación completa se hace en GitHub Actions. | Resuelto con CI. |
| 2026-12-12 | Sesión en la nube | El proxy rechazó subir la etiqueta `restauracion-inicial` (HTTP 403); quedó solo local. | Pendiente: `git tag restauracion-inicial f5ef2a5 && git push origin restauracion-inicial` desde el PC. |
| 2026-12-12 | `quever` | `InputStream.readAllBytes()` es de API 33 y el TV es API 30: habría cerrado la app al leer el catálogo. | Corregido antes de publicar. |
| 2026-12-12 | `protector` | El paneo de páginas altas movía la vista y recortaba la imagen. | Corregido: se anima la matriz de la imagen. |

## Riesgos conocidos (sin probar en el TV real)
- **Botón Inicio en Google TV:** algunos Google TV siguen abriendo su launcher aunque haya otro inicio elegido. Solución reversible: `instalar -DesactivarLauncherOriginal`; `restaurar` lo reactiva.
- **Modo ambiente de Google TV:** si el TV sigue mostrando su modo ambiente, revisar *Ajustes → Sistema → Modo ambiente / Protector de pantalla* y elegir "Protector HUD".
- **"Protector ahora"** usa `com.android.systemui.Somnambulator`; si el fabricante lo quitó, abre los ajustes del protector.
- **Búsqueda de ¿Qué ver?:** usa la búsqueda global de Google TV; si no responde, cae a YouTube o muestra un aviso para buscar por voz.
