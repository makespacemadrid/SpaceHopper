# Arquitectura

## Paquetes (`com.mks.hackerspaces`)

| Paquete | Contenido |
|---|---|
| raíz | Puntos de entrada registrados por nombre (actividad, widgets, receivers, worker) y el código de los widgets |
| `data` | Repositorio, parser SpaceAPI, reglas de fusión, `AppData` (instancias del proceso) |
| `data.model` | `SpaceApi` (documento publicado) y `Space` (lo que la app sabe de un espacio) |
| `data.remote` | Agregador, directorio, endpoints de los espacios, clientes HTTP |
| `data.local` | Instantánea en fichero y preferencias (DataStore) |
| `ui` | Esqueleto, `SpaceViewModel` y lo común (estado de un espacio, campana, avisos) |
| `ui.home`, `ui.explore`, `ui.detail`, `ui.map` | Una carpeta por pantalla, con su lógica sin Android |
| `ui.components`, `ui.theme` | Piezas compartidas y sistema visual |

Sin inyección de dependencias: `AppData.get(context)` da el repositorio y los ajustes a la
actividad, los widgets y el worker. El repositorio no depende de Android (se prueba en JVM).

## Flujo de datos

```mermaid
flowchart LR
  AG["api.spaceapi.io<br/>(todos, 1 petición)"] -->|sync| R[SpaceRepository]
  DIR["directory.spaceapi.io<br/>(nombres que faltan)"] -.-> R
  EP["endpoint del espacio"] -->|refresh| R
  R -->|fusión| S[("SnapshotStore<br/>spaces.json")]
  S -->|Flow| R
  R --> UI[Pantallas]
  R --> W[Worker y widgets]
```

La instantánea es la única fuente de verdad: la red solo la actualiza y las pantallas solo la
observan (`repository.spaces`, `repository.directory`). El detalle sigue ese mismo flujo.

## Cuándo se pide qué

| Momento | Agregado | Endpoint del espacio |
|---|---|---|
| La app pasa a primer plano | si la copia tiene más de 5 min | favoritos con dato de más de 3 min |
| Se añade un favorito | no | ese, si su dato tiene más de 3 min |
| Abrir el detalle | no | si su dato tiene más de 1 min |
| Botón de refrescar | siempre | todos los favoritos (desde «My Spaces») |
| Alarma de widgets | no | los espacios que muestran los widgets |
| Trabajo de avisos | no | los vigilados y los que muestran los widgets |
| `onUpdate`, arranque, actualización, abrir la app | no | los de los widgets, si llevan más de 10 min sin intentarse |
| Tocar el botón (o el icono) de un widget | no | los de ese widget |

El motivo, en [ADR-0001](DECISIONS/0001-agregado-y-endpoints.md).

## Widgets y segundo plano

```mermaid
flowchart LR
  AL["alarma sin despertar<br/>(solo con widgets)"] --> BR[BackgroundReceiver]
  SYS["arranque, actualización,<br/>onUpdate, widget quitado"] --> BR
  BR --> WK[StatusRefreshWorker]
  P["trabajo periódico<br/>(solo con avisos)"] --> WK
  WK --> R[SpaceRepository]
  R --> W["widgets: tarjeta, icono, favoritos"]
  WK --> N[Notificaciones]
```

- Un widget guarda solo qué espacio muestra (`space_widget_url`); el nombre de reserva y la marca
  «actualizando» son auxiliares. Los datos salen del repositorio, los mismos que ve la app.
- Mientras la app vive, `SpaceWidgets.followApp` redibuja los widgets cuando cambian los datos o
  los favoritos, y ajusta lo programado cuando cambian los avisos o el intervalo.
- Lo que dice un widget se calcula en `WidgetModel.kt` (puro, con tests). La forma distingue el
  estado sin depender del color: círculo con ✓, cuadrado con ✕, rombo con ?; hueca si el dato es
  dudoso (más de 30 min o último intento fallido).
- Qué se programa y por qué: [ADR-0004](DECISIONS/0004-refresco-de-widgets.md).

## Fusión (`data/Merge.kt`)

- Gana la observación más reciente. La edad de un dato del agregado se calcula con la hora de
  su servidor (cabecera `Date`), así que un reloj mal puesto en el móvil no la altera.
- Si una entrada llega sin `data`, se conserva lo que había **con su fecha antigua**. `lastSeen`
  no rejuvenece nada.
- Un fallo del endpoint directo marca el espacio y conserva el dato; lo limpia un dato posterior.
- Un espacio que sale del directorio se borra, salvo que sea favorito o tenga campana.
- Un agregado vacío cuenta como fallo.

## Estados visibles

- Sincronización (`SyncState`): cargando, error (con la fecha de la copia) y última con éxito.
- Cada espacio (`Freshness`): sin datos, al día, antiguo (más de 15 min); aparte,
  `refreshFailed`. En el mapa solo sale en verde un espacio abierto **y** al día.

## Campana

Está «encendida» solo si el espacio está vigilado, los avisos globales activos y el sistema
permite notificar (`isBellOn`). Encenderla pide el permiso y activa los avisos globales.

## Parser

Tolerante campo a campo: un tipo inesperado anula ese campo, nunca el espacio (solo `space`
es obligatorio). Cada campo `x` acepta `ext_x`; `open`, `lastchange`, `icon`, `lat`, `lon` y
`address` se aceptan en la raíz. Se guarda el JSON original, así que mejorar el parser mejora
también lo ya almacenado. La muestra real recortada está en
`app/src/test/resources/aggregate-sample.json` (datos personales sustituidos).

## Pantallas

Dos destinos ([ADR-0006](DECISIONS/0006-navegacion.md)): **Mis espacios** (abiertos primero) y
**Explorar** (lista y mapa de la misma selección: búsqueda, abiertos ahora, favoritos y país).
El detalle se abre desde cualquiera de ellos y sigue el dato vivo. Capturas en `docs/capturas/`.

El país casi no se publica: se toma de `country_code`, si no del final de la dirección y si no
del dominio nacional de la web. Es una deducción y puede faltar o fallar.

Mientras la app está en pantalla se sincroniza cada 5 minutos, y también al volver la red.

## Sistema visual (`ui/theme`)

- **Color**: índigo y violeta del icono, naranja como único acento cálido; sin color dinámico.
  Verde, rojo y gris quedan reservados al estado (`MaterialTheme.statusColors`).
- **Estado**: siempre forma + símbolo + color (`ui/components/StatusGlyph.kt`): círculo ✓,
  cuadrado ✕, rombo «?»; el dato antiguo, la misma forma hueca, discontinua y con reloj. Listas y
  marcadores del mapa lo dibujan con la misma función.
- **Tipografía**: la del sistema, con titulares apretados; los datos (antigüedad, sensores) en
  monoespaciada (`labelSmall`).
- **Forma y espacio**: rejilla de 4 dp (`Space4`); los paneles de un espacio tienen una esquina
  cortada (`PanelShape`).
- Textos en `values/strings_app.xml` y `values-es/strings_app.xml`.

## Mapa

MapLibre Native y OpenFreeMap ([ADR-0005](DECISIONS/0005-mapa.md)). En el emulador hay que
arrancar con `-gpu swangle_indirect`: con `swiftshader_indirect` no se dibujan los símbolos
(ni etiquetas ni marcadores).

## Enlaces

Todo lo publicado por un espacio es de terceros. `ui/detail/SafeLinks.kt` solo abre `http(s)`,
`mailto` (sin parámetros), `tel` (sin `*` ni `#`), `geo` y los de chat `xmpp`, `irc(s)` y
`matrix`; las imágenes solo se descargan por `http(s)`.
