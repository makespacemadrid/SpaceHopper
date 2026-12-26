---
nombre: Datos de SpaceAPI y fablabs.io
siguiente: 3
---

- #1 [aprendizaje] El lastSeen del agregado no dice que el espacio haya contestado
  - comprobado: 2026-12-26
  - enlaces: docs/DECISIONS/ADR-0001-agregado-y-endpoints.md
  En api.spaceapi.io, lastSeen es la hora en que el validador preguntó por esa URL, también si el espacio no respondió (entonces la entrada llega sin data). No rejuvenece ningún dato: la fusión (data/Merge.kt) conserva el anterior con su fecha. Comprobado el 2026-12-23.

- #2 [referencia] Qué fuentes de datos se miraron y con qué condiciones
  - comprobado: 2026-12-26
  - enlaces: docs/investigacion/fuentes-de-datos.md
  docs/investigacion/fuentes-de-datos.md: fablabs.io (integrada, sin licencia encontrada; su documentación pide registrar la aplicación) y las que no se integraron (iCal, OpenStreetMap, wiki.hackerspaces.org, mapall.space).
