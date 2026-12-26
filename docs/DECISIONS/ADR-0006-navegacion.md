# ADR-0006: «Mis espacios», «Explorar» y «Cerca de mí»; ajustes aparte

**Status**: aceptado
**Date**: 2026-12-23
**Línea**: rehacer-spacehopper

Ampliada el 2026-12-24 con el tercer destino.

## Contexto

Había cuatro pestañas (My Spaces, Directory, Map, Settings). Directorio y mapa enseñaban lo mismo
con filtros distintos, desde el directorio no se podía abrir un espacio ni ver su estado, y los
ajustes ocupaban un sitio principal para algo que se toca pocas veces.

## Alternativas

- **Cuatro pestañas como estaban**: nada que aprender, con la duplicidad y los huecos descritos.
- **Tres (Mis espacios, Lista, Mapa)**: el mapa a un toque, pero búsqueda y filtros por duplicado
  o compartidos entre pestañas sin que se vea.
- **Una sola pantalla** con los favoritos encima del directorio: mezcla «¿está abierto lo mío?»
  con buscar entre 250.
- **Dos destinos** (elegida): el inicio responde de un vistazo; «Explorar» tiene una búsqueda y
  unos filtros comunes con dos vistas, lista y mapa. Ajustes desde la barra del inicio.

## Consecuencias

- «Cerca de mí» es un destino propio y no un orden más de «Explorar»: pide un permiso, tiene sus
  estados sin posición y responde a otra pregunta. Comparte los filtros de tipo y «abiertos ahora»
  y lleva al mapa de Explorar. El botón de ubicación del mapa solo centra: la lista de cercanos en
  una hoja se quitó por duplicada.
- Desde 600 dp de ancho (tabletas y móvil en horizontal) la barra pasa a un lateral; desde 840 dp
  el detalle se abre al lado de la lista.
- El detalle y los ajustes son estado de la propia pantalla, sin librería de navegación; si
  hicieran falta enlaces profundos habrá que incorporarla.
