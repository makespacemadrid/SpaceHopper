# ADR-0007: fablabs.io como segunda fuente y cuándo dos entradas son el mismo sitio

**Status**: aceptado
**Date**: 2026-12-24
**Línea**: rehacer-spacehopper

## Contexto

SpaceAPI tiene unos 210 sitios con datos. fablabs.io lista 2531 fablabs activos o sin estado
declarado, sin apertura en vivo; algunos están en las dos. Cómo responde su API y con qué
condiciones, en [fuentes-de-datos](../investigacion/fuentes-de-datos.md).

## Decisión

**Almacén aparte** (`fablabs.json`, solo los campos que se usan): el agregado reescribe
`spaces.json` cada pocos minutos y no debe arrastrar miles de fichas. La unión se hace en memoria
(`CatalogBuilder`).

**Duplicados** (`data/catalog/Matching.kt`, con los casos reales en `MatchingTest`):

| Señales | Distancia máxima |
|---|---|
| Mismo nombre y misma web | 10 km (o sin posición) |
| Misma web | 3 km |
| Mismo nombre, que no sea genérico | 1 km |

- Mismo nombre: sin mayúsculas, acentos, signos ni «e.V.», «asbl», «vzw». No vale parecido.
- Misma web: mismo host sin `www`; en plataformas (Facebook, Telegram, GitHub…) además la misma
  ruta; dos secciones distintas de un mismo sitio no cuentan.
- Uno a uno, primero las parejas con más señales y más cercanas.

Ante la duda, dos fichas. Con los datos del 2026-12-24 une 13:

/dev/tal, Créalab - FabLab B3, FabLab Allgäu, FabLab Chemnitz, FabLab Karlsruhe, FabLab Lübeck,
FabLab Nürnberg, FAU FabLab, Hackerspace Kraków, MakerSpace Bonn, MakeSpace Madrid, Munich Maker
Lab y Pangloss Labs.

En un sitio unido manda SpaceAPI (identidad, estado y todo lo que publique); fablabs.io rellena lo
que falte y añade su ficha. Un favorito guardado como `fablabs:<id>` pasa a la URL SpaceAPI cuando
se descubre que son el mismo.

**Sin estado**: ni cerrado, ni error, ni antiguo. Forma y texto propios, sin campana, sin widget de
un espacio y sin consultas. El widget de favoritos es un tablero de estados: no los lista, añade
una línea «N favoritos no publican estado».

**Fuentes elegibles** (Ajustes; las dos por defecto y al menos una siempre). Apagar una la quita de
explorar y deja de descargar sus listas. Lo que se sigue no se filtra: «Mis espacios», widgets y
avisos continúan igual, incluido el estado de un favorito de SpaceAPI con SpaceAPI apagada. Con
solo fablabs.io, un sitio que está en las dos aparece en explorar como fablab sin estado, con la
misma identidad.

**Se preguntan la primera vez**, porque fablabs.io son 5,5 MB que conviene no bajar sin avisar.
Solo el botón del selector guarda algo: atrás (que sale de la app, sin interceptarlo) o cerrarla
dejan la elección pendiente y se vuelve a preguntar. Retener al usuario o dar por buenas las
casillas al salir registraría una elección que no ha confirmado. Quien actualiza lo ve una vez,
salvo que ya hubiera tocado las fuentes en Ajustes (las claves solo existen entonces). Abrir desde
un widget o un aviso enseña primero el espacio pedido; el selector aparece al volver.

No se clasifica «makerspace»: ninguna fuente lo marca como tipo. El filtro dice «Hackerspaces y
makerspaces» (lo publicado en SpaceAPI) y «Fablabs» (lo publicado en fablabs.io).

## Consecuencias

- Puede quedar algún duplicado sin unir (nombre y web distintos); es el fallo preferido.
- La primera descarga son 5,5 MB sin compresión; después, una comprobación semanal con ETag.
- La unión se recalcula en memoria cuando cambian los datos.
