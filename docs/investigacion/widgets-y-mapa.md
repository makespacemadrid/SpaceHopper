# SpaceHopper: informe sobre widgets y mapa (23-12-2026)

## Context
Vais a rehacer los widgets y el mapa (tareas #3, #5 y #6 de `docs/tareas/rehacer-spacehopper.md`). Esto es solo investigación: no se ha cambiado ningún fichero del proyecto ni se ha probado nada en un dispositivo. Aprobar este plan da por buenas las dos recomendaciones; no arranca ningún cambio.

**[C]** = comprobado (código, documentación, fuente de AOSP o descarga). **[I]** = inferido por mí.

Prefijos de las fuentes AOSP (etiqueta `android-17.0.0_r1`):
- `FW` = https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1
- `AWS` = `FW/services/appwidget/java/com/android/server/appwidget/AppWidgetServiceImpl.java`
- `AMS` = `FW/apex/jobscheduler/service/java/com/android/server/alarm/AlarmManagerService.java`

---

# PARTE A: refrescar el widget al verlo

## A0. Cómo está hoy [C]
- Los dos widgets tienen `updatePeriodMillis="0"` (`res/xml/space_widget*.xml`).
- El trabajo periódico se programa **siempre** al abrir la app (`MainActivity.kt:63`) y se reprograma desde el propio worker (`StatusRefreshWorker.kt:165`). Quien no tiene widgets ni avisos también se ejecuta cada 15 min, aunque sale pronto (`StatusRefreshWorker.kt:124`).
- `onUpdate` lanza una descarga sin condiciones (`SpaceWidgetReceiver.kt:13`).

## A1. ¿Hay alguna señal de «mi widget está visible»? No

| Mecanismo | ¿Avisa en el momento? | Qué se ha visto |
|---|---|---|
| `AppWidgetProvider` | No | Sus callbacks son update, options changed, deleted, enabled, disabled y restored; ninguno es de visibilidad [C] ([fuente](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/java/android/appwidget/AppWidgetProvider.java)) |
| `AppWidgetHost.startListening` (launcher) | No | Launcher3 escucha solo con la actividad visible y en estado normal ([LauncherWidgetHolder](https://android.googlesource.com/platform/packages/apps/Launcher3/+/refs/tags/android-17.0.0_r1/src/com/android/launcher3/widget/LauncherWidgetHolder.java), líneas 515-535) [C]. No he visto en `AWS:1399` que eso se comunique al proveedor [C] |
| `onAppWidgetOptionsChanged` | No | Solo se envía cuando el host llama a `updateAppWidgetOptions` (`AWS:2301-2323`, `3760`) [C]. Suele ser al redimensionar; algún launcher podría llamarlo más [I] |
| Métricas de interacción (`queryAppWidgetEvents`, API 36.1) | No, a posteriori | Se entregan **una vez por hora por defecto** ([guía](https://developer.android.com/develop/ui/compose/glance/metrics); `AWS:258-260`) [C]. El host tiene que activar el seguimiento de visibilidad (`startVisibilityTracking`, [AppWidgetHostView](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/java/android/appwidget/AppWidgetHostView.java)) [C]; un launcher que no lo haga no dará datos [I] |
| `RemoteViewsService` (`onDataSetChanged`/`getViewAt`) | No | El adaptador del launcher enlaza el servicio cuando no tiene caché y pide filas al crearlas o al desplazarse, no al volver a verse ([RemoteViewsAdapter](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/java/android/widget/RemoteViewsAdapter.java)) [C/I]. Con la conversión nueva, la app llama al servicio **al publicar** el widget y mete las filas dentro ([AppWidgetManager](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/java/android/appwidget/AppWidgetManager.java), 686-705 y 983-990) [C] |
| `RemoteCollectionItems` (API 31) | No | Las filas viajan dentro del `RemoteViews`; no hay callback [C] |
| Glance 1.2.0 / 1.3 alfa / RemoteCompose | No | Las [notas de versión](https://developer.android.com/jetpack/androidx/releases/glance) no recogen ningún callback de visibilidad [C] |
| Tocar el widget | Sí, pero es un toque | Ya implementado (`SpaceWidgets.kt:143`) |

## A2 y A3. Aproximaciones

| Opción | Versiones | Qué dice la fuente | Batería | Fiabilidad, Doze y Standby |
|---|---|---|---|---|
| `SCREEN_ON` / `USER_PRESENT` en el manifiesto | No sirve | `SCREEN_ON` [solo se recibe registrándolo en código](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/java/android/content/Intent.java) (líneas 2648-2668) [C]. Ninguno de los dos está en las [excepciones](https://developer.android.com/guide/components/broadcast-exceptions) [C], así que desde API 26 no llegan con la app cerrada | — | — |
| Los mismos, con un servicio en primer plano | 24-37 | Desde Android 14, `SCREEN_ON` [se aplaza si la app está en caché](https://developer.android.com/develop/background-work/background-tasks/broadcasts) [C] | Proceso vivo siempre | Notificación permanente y justificación del tipo de servicio [I]. Descartada |
| **Alarma sin WAKEUP** (`ELAPSED_REALTIME` o `RTC`) | 24-37, con la app cerrada | No despierta el equipo; [salta cuando despierta](https://developer.android.com/develop/background-work/services/alarms). Con la pantalla apagada se retiene y se entrega al encenderla (`AMS:1641-1665`, `4190-4205`) [C] | La menor de las automáticas | Ver A4. Doze la aplaza hasta salir; en el cubo Rare, [1 alarma por hora](https://developer.android.com/topic/performance/power/power-details) [C] |
| WorkManager / JobScheduler | 24-37 | No hay restricción «pantalla encendida». El retardo mínimo usa una alarma sin WAKEUP, pero el plazo límite usa `ELAPSED_REALTIME_WAKEUP` ([TimeController](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/apex/jobscheduler/service/java/com/android/server/job/controllers/TimeController.java), 378 y 393) [C]. WorkManager [usa `setMinimumLatency`](https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-main/work/work-runtime/src/main/java/androidx/work/impl/background/systemjob/SystemJobInfoConverter.java) [C] | Baja-media | [Doze no ejecuta trabajos](https://developer.android.com/training/monitoring-device-state/doze-standby); Rare: 10 min cada 24 h [C]. Corre aunque nadie vaya a mirar |
| `updatePeriodMillis` | 24-37 | Mínimo 30 min; el sistema usa **`ELAPSED_REALTIME_WAKEUP`** (`AWS:3793-3798`) [C] | Despierta el equipo | Descartada: es justo lo que se quiere evitar |
| Refresco al abrir la app | 24-37 | La app tiene proceso y red | Nula en segundo plano | Muy fiable; solo si se abre |
| Refresco al tocar | 24-37 | Ya existe | Nula en segundo plano | Fiable; pide un gesto |
| FCM | Con servicios de Google | Un servidor consulta y envía. Prioridad normal se aplaza en Doze; la alta [se degrada si no muestra aviso](https://firebase.google.com/docs/cloud-messaging/android-message-priority) [C] | Baja (conexión compartida) | Buena, pero exige servidor, proyecto Firebase y Play Services; Rare no le quita cupo desde Android 13 [C] |
| UnifiedPush | Cualquiera con distribuidor | El usuario [instala un distribuidor](https://unifiedpush.org/developers/intro/); el servidor usa Web Push [C] | Depende del distribuidor | Exige servidor y una app extra; solo como opción |

**Launchers y fabricantes:** ninguna de las opciones depende de que el launcher avise, salvo las métricas. Las capas de fabricante pueden matar alarmas y trabajos [I]; los criterios de cubos [los fija cada fabricante](https://developer.android.com/topic/performance/appstandby) [C].

**A favor:** una app con widgets activos [queda fuera del cubo Restricted](https://developer.android.com/topic/performance/appstandby) [C]. **En contra:** puede caer en Rare, donde la tabla marca la [red en segundo plano como «Disabled»](https://developer.android.com/topic/performance/power/power-details) [C]. No sé si tener un widget a la vista evita Rare: hay que probarlo (P2).

## A4. Recomendación: «alarma que espera a que mires el móvil»

1. **Alarma de un solo uso sin WAKEUP**, solo si hay widgets: `setWindow(ELAPSED_REALTIME, ahora+15 min, 10 min)` hacia un receiver propio. Se rearma tras cada descarga; se arma en `onEnabled`/`onUpdate` y se cancela cuando no quede ningún widget de **ninguno** de los dos proveedores. No pide permisos de alarma exacta.
2. **Al abrir la app** (`onStart`) y **al tocar**: refresco inmediato.
3. **`onUpdate`**: descargar solo si el dato tiene más de N minutos.
4. **Mostrar la antigüedad**: hora absoluta (ya está) o un `Chronometer` vía `AndroidRemoteViews`, que cuenta solo en el launcher sin despertar la app [I, probar].
5. **Separar los avisos**: trabajo periódico propio solo si `notificationsEnabled` **y** hay espacios vigilados; en otro caso `cancelUniqueWork`. Quien solo tiene widgets no paga ese coste. Si el trabajo de avisos corre y hay widgets, aprovecha y los actualiza. Hay que tocar `MainActivity.kt:63`, `StatusRefreshWorker.kt:165` y `SpaceWidgets.schedulePeriodic`.
6. **No añadir push ahora.** Reconsiderarlo si los avisos necesitan ser rápidos: ahí sí compensa un servidor, y el widget saldría gratis.

**Hasta dónde cumple «se refresca al verlo»: solo aproximadamente.**
- Significa: «si el dato tiene más de unos 15 min, se actualiza poco después de encender la pantalla».
- El primer vistazo puede mostrar el dato viejo y cambiar unos segundos o hasta cerca de un minuto después [I: con la pantalla encendida, el `TIME_TICK` de cada minuto hace procesar las alarmas pendientes].
- Volver al inicio desde otra app **no** dispara nada.
- Puede refrescar sin que mires: con el móvil en uso en otra app, o si despierta por otra causa con la pantalla apagada (`AMS:4396-4428`) [C].
- En Rare puede quedarse en una vez por hora o sin red [C de la tabla, I su efecto aquí].

**Riesgo al quitar el periódico.** WorkManager 2.12.0 activa y desactiva `RescheduleReceiver` según haya trabajo pendiente [C: bytecode de `UnfinishedWorkListenerKt`]; encolar desde `onUpdate` puede provocar un [bucle de actualizaciones](https://commonsware.com/AndroidArch/pages/chap-workmgr-017). Hoy el periódico lo tapa. Glance 1.2.0 deja un trabajo ficticio a 10 años (`sessionWorkerKeepEnabled`) [C: bytecode de `SessionManagerImpl`], que probablemente lo evita [I]. El punto 3 lo corta en cualquier caso; verificar con P3.

## Pruebas mínimas en dispositivo
Instalar una versión que registre en log cada alarma, descarga y `onUpdate`.
- **P1, entrega al encender:** `adb shell dumpsys battery unplug`, apagar pantalla 40 min, encender. Anotar cuántos segundos tarda la descarga y si sale bien. Repetir con `adb shell dumpsys deviceidle force-idle`.
- **P2, Rare:** `adb shell am set-standby-bucket com.mks.hackerspaces rare`, repetir P1 y ver si hay red. Tras 2-3 días sin abrir la app, `adb shell am get-standby-bucket com.mks.hackerspaces`.
- **P3, bucle:** sin trabajo periódico, poner un widget y contar los `onUpdate` durante 10 min.
- **P4, fabricante:** P1 en un Xiaomi, Samsung o similar, también tras deslizar la app fuera de recientes y tras reiniciar.
- Antes de acabar: `adb shell dumpsys battery reset`.

---

# PARTE B: mapa

## Datos [C]
- `https://api.spaceapi.io/` devolvió hoy 258 entradas (unos 290 KB); 207 con coordenadas, 189 en un rectángulo de Europa; de las 207: 76 abiertos, 108 cerrados, 23 sin estado.
- La app pide hoy una URL por espacio y corta en 200 (`SpaceViewModel.kt:469-470`, `SpaceRepository.kt:28`): de 258 entradas del directorio, 58 nunca se cargan en «All Spaces».
- Marcadores: se borran y recrean en cada cambio (`MapScreen.kt:308-332`), el estado se distingue solo por color y «cerrado» y «desconocido» se ven igual (`:321`), puntos de 40 px (`:360`).

## B1. Librerías

| | osmdroid | MapLibre Native (Android) | MapLibre Compose | Google Maps Compose |
|---|---|---|---|---|
| Mantenimiento | **Archivado** el 20-11-2024; 6.1.20 es la última ([repo](https://github.com/osmdroid/osmdroid)) | Activo; [13.8.1](https://github.com/maplibre/maplibre-native/releases) (22-12-2026) | Activo pero en beta; la [0.22.0](https://github.com/maplibre/maplibre-compose/releases/tag/v0.22.0) (17-12-2026) cambió a un motor Rust **experimental** | Activo; [v10.0.0](https://github.com/googlemaps/android-maps-compose/releases) (10-12-2026) |
| Compose | `AndroidView` | `AndroidView` | Nativo; la API [puede romperse en versiones menores](https://github.com/maplibre/maplibre-compose#stability) | Nativo |
| Agrupación | No integrada; [osmbonuspack](https://github.com/MKergall/osmbonuspack), sin cambios desde 2022 | En la fuente GeoJSON, con `withClusterProperty` (visto en el `.aar`) | `GeoJsonOptions.cluster` y `clusterProperties` (fuente 0.21.0) | [`Clustering`](https://googlemaps.github.io/android-maps-compose/maps-compose-utils/com.google.maps.android.compose.clustering/-clustering.html) |
| Claro/oscuro | Filtro de color sobre teselas [I] | Cambiando de estilo | Cambiando de estilo | Esquema de color o estilo del mapa [I] |
| Tamaño | `.aar` 0,86 MB | `libmaplibre.so` arm64: 13,1 MB (4,6 comprimido); las 4 ABI: 50 MB (18) | Motor 0.21.0 arm64: 12,0 MB OpenGL o 14,7 Vulkan (5-6 comprimido) | `.aar` de Maps 0,36 MB; el motor está en Play Services [I] |
| Claves/cuentas | Ninguna | Ninguna | Ninguna | [Clave de API y facturación activada](https://developers.google.com/maps/documentation/android-sdk/get-api-key); [uso móvil ilimitado](https://developers.google.com/maps/documentation/android-sdk/usage-and-billing) |
| Requisitos | — | `minSdk` 23 | `minSdk` 24 | `minSdk` 23 y [Play Services](https://developers.google.com/maps/documentation/android-sdk/config) |
| Licencia | Apache-2.0 | BSD-2 | BSD-3 | Envoltorio Apache-2.0; SDK bajo los términos de Google |

Los tamaños son de los artefactos de Maven; el efecto real en el APK es inferido (el APK debug actual pesa 24,7 MB). Con App Bundle o separación por ABI cada móvil recibe una sola.

## B2. Teselas

| Proveedor | Clave | Condiciones | Atribución |
|---|---|---|---|
| [OpenFreeMap](https://openfreemap.org/) | No | Sin límites de vistas ni peticiones, uso comercial permitido, **sin SLA**; [puede cerrar sin aviso](https://openfreemap.org/tos/). Descarga sin conexión: máx. 3.000 teselas y 50 MB | «OpenFreeMap © OpenMapTiles Data from OpenStreetMap» (OpenFreeMap opcional; el resto obligatorio). MapLibre la añade sola |
| [Protomaps](https://protomaps.com/api) | Sí | API alojada gratis solo para uso no comercial; también se puede autoalojar un PMTiles [I] | OpenStreetMap |
| [Teselas de OSM](https://operations.osmfoundation.org/policies/tiles/) | No | `User-Agent` propio obligatorio, respetar caché (mín. 7 días si no se pueden leer las cabeceras), prohibido precargar o usar sin conexión, sin garantía y con bloqueo posible | «© OpenStreetMap contributors», visible |

Los estilos `liberty`, `positron`, `dark` y `bright` de `https://tiles.openfreemap.org/styles/` responden 200 hoy [C].
Con `Configuration.load` (`MapScreen.kt:293`), osmdroid 6.1.20 usa por defecto el nombre del paquete como `User-Agent` [C: bytecode de `DefaultConfigurationProvider`].

## B3. Visualización propuesta [I]
- **Marcadores: forma + símbolo + color.** Abierto: círculo verde con ✓. Cerrado: cuadrado rojo con ✕. Desconocido: rombo gris con «?». Dato antiguo: la forma del último estado, hueca, con borde discontinuo y un reloj. Área táctil de 48 dp.
- **Dato antiguo** = nuestra última descarga correcta tiene más de 30 min (umbral a decidir). No usar `lastchange`: un espacio puede llevar días cerrado y el dato ser actual.
- **Grupos:** círculo con «abiertos/total» (p. ej. «3/12») y anillo proporcional; se calcula con `clusterProperties`. Si todos los datos son antiguos, mostrarlo atenuado. Al tocar, ampliar hasta que se separe; si hay varios en el mismo punto, lista.
- **Ficha inferior** (`ModalBottomSheet`): nombre, estado en texto, «desde», «actualizado», dirección, favorito, aviso, cómo llegar y ver detalle.
- **Cerca de mí:** botón; pide `ACCESS_COARSE_LOCATION` solo al pulsarlo, usa `LocationManager` (sin Play Services), centra y lista los más cercanos. Sin permiso, el mapa funciona igual.
- **Encuadre inicial:** última cámara guardada; si no hay, los favoritos; si no, Europa (aprox. lat 36 a 66, lon −11 a 31).
- **Accesibilidad:** los puntos dibujados dentro del mapa no los lee TalkBack; ofrecer una vista en lista.
- Actualizar solo los datos de la fuente GeoJSON, sin recrear marcadores.

## B4. Recomendación
**MapLibre Native Android 13.8.x en un `AndroidView`, con estilos de OpenFreeMap** (`liberty` o `positron` en claro, `dark` en oscuro), y la URL del estilo configurable para cambiar de proveedor.
- Frente a MapLibre Compose: es una sola pantalla y el motor de Compose acaba de cambiar. Alternativa válida si se prefiere Compose: fijar la 0.21.0. Revisarlo dentro de unos meses.
- Frente a Google: sin clave, facturación ni Play Services.
- Coste: varios MB más por móvil.

**Prueba mínima:** un APK con 207 puntos agrupados, en un móvil antiguo (API 24-26) y uno actual: que dibuje, tiempo hasta el primer mapa, fluidez, cambio claro/oscuro, giro y vuelta desde segundo plano, y `apkanalyzer apk file-size` / `download-size` antes y después.

---

# Ficheros que tocaría la implementación (fuera de esta tarea)
`SpaceWidgets.kt`, `StatusRefreshWorker.kt`, los dos receivers, `MainActivity.kt`, `AndroidManifest.xml`, `MapScreen.kt`, `gradle/libs.versions.toml`. La carga en una sola petición ya es la tarea #2.

## Verificación
P1-P4 y la prueba del mapa, más una prueba unitaria de la decisión «qué se programa» (sin nada, solo widgets, solo avisos, ambos).

# Resumen
- **Widgets:** Android no avisa de que un widget se ve. Usar una alarma sin WAKEUP de ~15 min solo si hay widgets, más refresco al abrir y al tocar, con los avisos en un trabajo aparte. Es «al encender la pantalla, si el dato está viejo», no «al verlo».
- **Mapa:** MapLibre Native con OpenFreeMap, agrupación con «abiertos/total», marcadores con forma y símbolo y ficha inferior.
