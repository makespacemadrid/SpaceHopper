# ADR-0006: Dos destinos, «Mis espacios» y «Explorar»; ajustes aparte

Fecha: 2026-12-23. Estado: aceptada.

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

- Material recomienda de tres a cinco destinos en la barra inferior; aquí son dos a propósito.
- Desde 600 dp de ancho (tabletas y móvil en horizontal) la barra pasa a un lateral; desde 840 dp
  el detalle se abre al lado de la lista.
- El detalle y los ajustes son estado de la propia pantalla, sin librería de navegación; si
  hicieran falta enlaces profundos habrá que incorporarla.
