# SpaceHopper

## El proyecto

App Android (Kotlin, Jetpack Compose, Glance, WorkManager, MapLibre) que muestra qué
hackerspaces están abiertos según [SpaceAPI](https://spaceapi.io/): favoritos, directorio,
mapa, avisos y tres widgets. Se está rehaciendo por fases; arquitectura, datos, pantallas y mapa
están descritos en [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md). Decisiones: `docs/DECISIONS/`.

### Compilar y probar

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

JDK 17 o superior y el SDK de Android (`sdk.dir` en `local.properties`, que no está en git:
en un worktree nuevo hay que copiarlo). APK: `app/build/outputs/apk/debug/app-debug.apk`.
Los tests son de JVM, sin emulador. La máquina es compartida: un build cada vez, con
`--max-workers=4`.

### Qué no tocar (rompe a quien ya la tiene instalada)

- `applicationId` `com.mks.hackerspaces`.
- Ficheros DataStore `settings` y `widget_prefs`, sus claves, y las claves del estado de los
  widgets (`WidgetStateKeys`).
- Nombre completo de las clases que Android, Glance o WorkManager guardan fuera de la app:
  `MainActivity`, `SpaceWidgetReceiver`, `SpaceWidgetMinimalReceiver`,
  `SpaceWidgetConfigurationActivity`, `WidgetPinnedReceiver`, `SpaceWidget`,
  `SpaceWidgetMinimal`, `FavoritesWidgetReceiver`, `FavoritesWidget`, `RefreshSpaceWidgetAction`,
  `StatusRefreshWorker`, `BackgroundReceiver`. Están en el paquete raíz y ahí se quedan.
