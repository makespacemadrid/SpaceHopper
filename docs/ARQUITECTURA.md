# Arquitectura

## Paquetes (`com.mks.hackerspaces`)

| Paquete | Contenido |
|---|---|
| raíz | Puntos de entrada registrados por nombre: actividad, widgets, receivers, worker |
| `data` | Repositorio, parser SpaceAPI, reglas de fusión, `AppData` (instancias del proceso) |
| `data.model` | `SpaceApi` (documento publicado) y `Space` (lo que la app sabe de un espacio) |
| `data.remote` | Agregador, directorio, endpoints de los espacios, clientes HTTP |
| `data.local` | Instantánea en fichero y preferencias (DataStore) |
| `ui` | Pantallas Compose y `SpaceViewModel` |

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
| Worker (widgets y avisos) | no | siempre |

El motivo, en [ADR-0001](DECISIONS/0001-agregado-y-endpoints.md).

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

## Pendiente para fases siguientes

- Los widgets siguen con su propio estado y su refresco periódico; no leen la instantánea.
- El modelo ya trae mensaje, contactos, feeds, sensores, etc.; las pantallas aún no los muestran
  (salvo `state.message` en el detalle).
