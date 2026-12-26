# ADR-0002: La copia local es un fichero JSON, no Room

**Status**: aceptado
**Date**: 2026-12-23
**Línea**: rehacer-spacehopper

## Contexto

La app debe abrir al instante y sin red. Son unas 260 entradas (~300 KB) que se leen todas
juntas y que el agregado sustituye todas juntas; no hay relaciones ni consultas.

## Alternativas

- **Room**: consultas y actualizaciones por fila, `Flow` de serie. A cambio exige KSP, esquema,
  migraciones con cada campo nuevo del modelo (o guardar JSON en una columna, y entonces Room
  aporta poco) y tests instrumentados o Robolectric.
- **DataStore**: atómico y con `Flow`, pero pensado para preferencias pequeñas.
- **Fichero JSON** (elegida).

## Decisión

`SnapshotStore`: un fichero en `noBackupFilesDir`, cargado una vez, mantenido en memoria,
publicado como `Flow`, escrito entero en un temporal y renombrado. Guarda el documento SpaceAPI
tal como llegó. Un fichero dañado o de otra versión se descarta.

## Consecuencias

- Sin dependencias ni migraciones; se prueba en JVM.
- Cada cambio reescribe ~300 KB (una vez por favorito refrescado). Aceptable a esta escala.
- Todo el acceso pasa por una instancia en un único proceso (`AppData`).
- Revisar si se añaden historial de aperturas o datos de otras fuentes que haya que cruzar.
