# ADR-0003: Paquetes `data` y `ui`; los puntos de entrada se quedan en la raíz

**Status**: aceptado
**Date**: 2026-12-23
**Línea**: rehacer-spacehopper

## Contexto

Todo estaba en un paquete. Las fases siguientes rehacen pantallas, mapa y widgets.

## Alternativas

- Dejarlo plano: nada que romper, pero la frontera con la capa de datos queda sin marcar.
- Separar también `widget`: mueve clases cuyo nombre completo está guardado fuera de la app
  (manifiesto, `PendingIntent` de widgets colocados, mapa receiver→widget de Glance, trabajos de
  WorkManager). Los widgets colocados se perderían o dejarían de responder.
- **`data` + `ui`, y en la raíz lo registrado por nombre** (elegida).

## Consecuencias

Las pantallas (fase de rediseño) y los datos ya están separados. El código interno de los widgets
puede salir a un paquete `widget` cuando se rehagan, dejando en la raíz las clases de `AGENTS.md`.
