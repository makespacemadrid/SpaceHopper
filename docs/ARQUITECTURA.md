# Arquitectura

## Paquetes (`com.mks.hackerspaces`)

| Paquete | Contenido |
|---|---|
| raíz | Puntos de entrada registrados por nombre (actividad, widgets, receivers, worker) y el código de los widgets |
| `data` | Repositorio, parser SpaceAPI, reglas de fusión, `AppData` (instancias del proceso) |
| `data.labs` | fablabs.io: lectura en streaming, almacén y repositorio propios, texto plano |
| `data.catalog` | Une las dos fuentes: duplicados, fuentes elegidas, país, ciudad y texto de búsqueda (todo puro) |
| `data.model` | `SpaceApi` (documento publicado) y `Space` (lo que la app sabe de un espacio) |
| `data.remote` | Agregador, directorio, endpoints de los espacios, clientes HTTP |
| `data.local` | Instantánea en fichero y preferencias (DataStore) |
| `ui` | Esqueleto, `SpaceViewModel` y lo común (estado de un espacio, campana, avisos) |
| `ui.home`, `ui.explore`, `ui.near`, `ui.detail`, `ui.map`, `ui.welcome` | Una carpeta por pantalla, con su lógica sin Android |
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

## Dos fuentes

```mermaid
flowchart LR
  FL["api.fablabs.io<br/>(5,5 MB, semanal, ETag)"] --> LR2[LabRepository]
  LR2 --> LS[("LabStore<br/>fablabs.json")]
  S2[("SnapshotStore<br/>spaces.json")] --> CB[CatalogBuilder]
  LS --> CB
  CB --> C["Catalog: cada sitio una vez"]
  C -->|"visible(fuentes)"| EX[Explorar, mapa, cerca de mí]
  C -->|completo| MY[Mis espacios]
```

El catálogo solo existe en memoria: `spaces.json` y los widgets no saben nada de fablabs.io. Un
sitio se identifica por su URL SpaceAPI o, si solo está en fablabs.io, por `fablabs:<id>`, que no
es una dirección: `SpaceRepository.refresh` la rechaza, así que nunca se consulta. La regla de
duplicados, la presentación sin estado y la elección de fuentes están en
[ADR-0007](DECISIONS/ADR-0007-fablabs-y-duplicados.md).

## Cuándo se pide qué

| Momento | Agregado | Endpoint del espacio |
|---|---|---|
| La app pasa a primer plano | si la copia tiene más de 5 min | favoritos con dato de más de 3 min |
| Se añade un favorito | no | ese, si su dato tiene más de 3 min |
| Abrir el detalle | no | si su dato tiene más de 1 min |
| Mapa a la vista | no | ninguno; los logos o iconos de estado de los marcadores sueltos en pantalla, si no están guardados |
| Un espacio con iconos de estado en pantalla (listas, ficha, hoja) | no | ninguno; su icono, si no está guardado |
| Botón de refrescar | siempre | todos los favoritos (desde «My Spaces») |
| Alarma de widgets | no | los espacios que muestran los widgets |
| Trabajo de avisos | no | los vigilados y los que muestran los widgets |
| `onUpdate`, arranque, actualización, abrir la app | no | los de los widgets, si llevan más de 10 min sin intentarse |
| Tocar el botón (o el icono) de un widget | no | los de ese widget |

El motivo, en [ADR-0001](DECISIONS/ADR-0001-agregado-y-endpoints.md).

fablabs.io se pide solo con la app en pantalla: si han pasado 7 días desde la última comprobación
(tras un fallo, 1 h; sin nada guardado, 1 min). Nunca desde widgets, alarma ni avisos. Con una
fuente apagada en Ajustes no se descargan sus listas; los favoritos, widgets y avisos de SpaceAPI
siguen consultando el endpoint de cada espacio.

**Primera apertura** (también la primera tras actualizar): un selector (`ui/welcome`) pregunta las
fuentes, con los valores actuales marcados. Se guardan en las claves de Ajustes y `sources_chosen`
recuerda que ya se eligió; quien ya las había cambiado en Ajustes no lo ve. Hasta entonces
fablabs.io no se pide (`Settings.fetchesLabs`) y SpaceAPI carga como siempre. Qué se enseña lo
decide `startScreen` (puro): nada mientras se leen los ajustes (sigue la pantalla de arranque) y,
si un widget o un aviso pide un espacio, su detalle antes que el selector. Ver
[ADR-0007](DECISIONS/ADR-0007-fablabs-y-duplicados.md).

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
- Qué se programa y por qué: [ADR-0004](DECISIONS/ADR-0004-refresco-de-widgets.md).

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

Tres destinos ([ADR-0006](DECISIONS/ADR-0006-navegacion.md)): **Mis espacios** (abiertos primero),
**Explorar** (lista y mapa de la misma selección: búsqueda, lugar, tipo, abiertos ahora y
favoritos) y **Cerca de mí** (por distancia). El detalle se abre desde cualquiera de ellos y sigue
el dato vivo. Capturas en `docs/capturas/`.

**Búsqueda**: cada palabra debe estar en el nombre, la ciudad, la dirección o el país (en español,
inglés o el idioma del móvil), sin mayúsculas ni acentos. No se usa ningún geocodificador.
fablabs.io publica país y ciudad; SpaceAPI casi nunca, así que el país se toma de `country_code`,
del final de la dirección o del dominio nacional, y la ciudad solo de una dirección con código
postal o con una parte que sea una ciudad ya conocida de ese país. Las ciudades con varios nombres
(München/Munich) se unen con una tabla corta en `data/catalog/Geography.kt`; las que no están en
ella aparecen por separado.

**Cerca de mí**: posición aproximada de `LocationManager` (prueba los proveedores de uno en uno),
pedida al entrar, solo en memoria; el mapa no guarda una cámara centrada a menos de 30 km de ella.
Distancias redondeadas (`ui/near/NearModel.kt`). Sin posición, se elige una ciudad.

Mientras la app está en pantalla se sincroniza cada 5 minutos, y también al volver la red.

## Sistema visual (`ui/theme`)

- **Color**: índigo y violeta del icono, naranja como único acento cálido; sin color dinámico.
  Verde, rojo y gris quedan reservados al estado (`MaterialTheme.statusColors`).
- **Estado**: siempre forma + símbolo + color (`ui/components/StatusGlyph.kt`): círculo ✓,
  cuadrado ✕, rombo «?»; el dato antiguo, la misma forma hueca, discontinua y con reloj. Un fablab,
  que no publica estado, es un hexágono índigo con un martillo, algo menor en el mapa. Listas y
  marcadores del mapa lo dibujan con la misma función. En un grupo del mapa, «N de M» (escrito «N/M») solo
  cuenta los que publican estado; si además agrupa otros, una segunda línea índigo, «+K», dice
  cuántos. Sin ninguno con estado, se muestra cuántos hay.
- **Icono propio**: si el espacio publica `state.icon` y el dato es actual, `SpaceStatusIcon` lo
  dibuja en lugar del símbolo, con borde del color del estado; en el mapa es el marcador (círculo
  abierto, cuadrado cerrado). Reglas en [ADR-0005](DECISIONS/ADR-0005-mapa.md).
- **Tipografía**: la del sistema, con titulares apretados; los datos (antigüedad, sensores) en
  monoespaciada (`labelSmall`).
- **Forma y espacio**: rejilla de 4 dp (`Space4`); los paneles de un espacio tienen una esquina
  cortada (`PanelShape`).
- Textos en `values/strings_app.xml` y `values-es/strings_app.xml`.

## Mapa

MapLibre Native y OpenFreeMap ([ADR-0005](DECISIONS/ADR-0005-mapa.md)). Hasta el zoom 4 (un continente)
todo se agrupa junto; desde el 4 (un país) cada espacio sale suelto, con su logo y, en la esquina, el
símbolo de su estado, o con su icono de estado propio, y los fablabs siguen en grupos aparte hasta el
zoom 6. Son tres fuentes GeoJSON (`mapData`); los toques se resuelven en `Taps.kt`. Qué se pide y
con qué límites está en `ui/map/Logos.kt` (puro, con tests); `LogoStore` los descarga y guarda y
`LogoMarkers` los pone en el mapa. En el emulador hay que
arrancar con `-gpu swangle_indirect`: con `swiftshader_indirect` no se dibujan los símbolos
(ni etiquetas ni marcadores).

## Enlaces

Todo lo publicado por un espacio es de terceros. `ui/detail/SafeLinks.kt` solo abre `http(s)`,
`mailto` (sin parámetros), `tel` (sin `*` ni `#`), `geo` y los de chat `xmpp`, `irc(s)` y
`matrix`; las imágenes solo se descargan por `http(s)`.
