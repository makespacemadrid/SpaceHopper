# ADR-0005: Mapa con MapLibre Native y teselas de OpenFreeMap

**Status**: aceptado
**Date**: 2026-12-23
**Línea**: rehacer-spacehopper

Agrupación, logos e iconos de estado revisados el 2026-12-24. Estudio previo: `docs/investigacion/widgets-y-mapa.md`, parte B.

## Contexto

osmdroid está archivado, no agrupa marcadores y obligaba a recrearlos en cada cambio. Hay unos
200 espacios con posición, 180 de ellos en Europa.

## Alternativas

- **Seguir con osmdroid**: sin coste de tamaño, pero sin mantenimiento ni agrupación.
- **MapLibre Compose**: API declarativa, en beta, con un motor recién cambiado y experimental.
- **Google Maps Compose**: exige clave, facturación y Play Services.
- **MapLibre Native en un `AndroidView`** (elegida), variante `android-sdk-opengl` para no
  depender de Vulkan en móviles antiguos (`minSdk` 24).

Teselas: OpenFreeMap (sin clave ni límites, **sin garantía de servicio**), estilos `positron` y
`dark`. Protomaps pide clave; las teselas de openstreetmap.org no permiten este uso intensivo sin
condiciones.

## Cómo queda

- La URL de los estilos está solo en `ui/map/MapStyles.kt`: cambiar de proveedor es cambiarla (los
  grupos usan la fuente `Noto Sans Bold`, que el nuevo estilo tendría que servir).
- Una fuente GeoJSON con agrupación; los datos se sustituyen sin recrear capas. Cada grupo muestra
  «abiertos/total» de los que publican estado y un anillo; sin ningún dato actual, «?/total» en gris
  discontinuo. Si agrupa además sitios sin estado (fablabs), una segunda línea «+N» en su color;
  si solo agrupa de esos, cuántos hay.
- Marcadores dibujados con la misma función que las listas (forma, símbolo y color).
- Solo se agrupa visto de lejos (abajo). Un toque abre el marcador más cercano; si otros lo tapan
  (a menos de 16 dp), salen como lista. Un grupo cuyos sitios están a menos de 50 m también; los
  demás acercan hasta donde se separan.
- Si el estilo no carga (error o 15 s), se dice y se ofrece la lista; se reintenta al volver la red.
- «Cerca de mí» usa `LocationManager` y solo pide `ACCESS_COARSE_LOCATION`, al pulsar. MapLibre
  declara además ubicación precisa y estado del Wi‑Fi: se retiran en el manifiesto.
- Atribución escrita en pantalla, además del botón «i» de MapLibre.

## Agrupación

`CLUSTER_MAX_ZOOM = 5` y radio 36 (antes 14 y 48): se agrupa hasta el zoom 5 (continente, país
entero) y desde el 6 (región, ciudad) cada sitio tiene su marcador. Probado en un Pixel 8 emulado
con los datos del 2026-12-24 (258 espacios y 2531 fablabs):

- Máximo 14, lo anterior: en Europa, España o Países Bajos casi todo eran grupos.
- Máximo 6 y radio 40: Países Bajos y el Ruhr (zoom 6,8) seguían agrupados.
- Máximo 5 y radio 36: allí salen sueltos; Europa (3,2) y España entera (4,8) siguen agrupadas, en
  grupos más pequeños que antes.

El precio: en las zonas más densas, a zoom 6 o 7, los marcadores se pisan. Los abiertos van
encima y acercar o tocar los separa.

## Logos en los marcadores

Un espacio de SpaceAPI suelto muestra su `logo` sobre una placa (oscura si es un dibujo claro
sobre transparente; si no, blanca), y en la esquina el mismo símbolo de estado de las listas, con
su forma. Sin logo, si falla o mientras llega, el marcador de siempre. Si el espacio publica iconos
de estado y el dato es actual, manda su icono (más abajo).

**Por qué `logo` y no `state.icon` como imagen principal.** Medido el 2026-12-24 en
`api.spaceapi.io` (258 espacios):

| Campo | Publicado | Descargable como imagen | En `http` |
|---|---|---|---|
| `logo` | 212 | 179 | 14 |
| `state.icon.open` / `.closed` | 92 / 92 | 77 / 78 | 10 |

`state.icon` falta en dos de cada tres, muchos son un cartel «open», un semáforo o un aspa que no
dice de quién es, y con un dato antiguo o desconocido contradirían lo que sabe la app. Tampoco hay
ninguno sin `logo`, así que no sirve de reserva del logo. Los logos van de 16 a 7999 px de
lado, uno de cada seis es más de tres veces ancho que alto (se ve pequeño) y la mayoría tiene
fondo transparente. En el emulador se muestran **176 de los 210** espacios con posición y `logo`
web; el resto son sobre todo enlaces rotos, y además un SVG que AndroidSVG no sabe leer, un PNG
que Android no decodifica y una imagen de 25 Mpx.

## Iconos de estado propios

Pedido por el usuario: donde un espacio publica `state.icon.open` y `.closed`, su icono sustituye
al **símbolo de estado** (en las listas, la ficha, la hoja del mapa y el marcador). No cambia lo
anterior: el icono no identifica al espacio, dice cómo está.

**Cuándo** (`ui/StateIcon.kt`, con tests): solo con estado actual abierto o cerrado, los dos
publicados, web y distintos. Con dato antiguo, desconocido, sin estado o en un fablab, y mientras
carga o si falla, el símbolo de siempre, del mismo tamaño.

**En listas y ficha**: el icono sobre una placa (clara u oscura, como los logos) con un borde del
color del estado. «Abierto»/«Cerrado» está escrito al lado.

**En el mapa** el icono **es el marcador** (ocupa el sitio del logo y del símbolo): **círculo** si
está abierto y **cuadrado** si está cerrado, las formas de la app, con borde grueso del color. Se
descartó ponerlo en la esquina, donde va el símbolo: probados a 22 dp, muchos pares (carteles
alargados, fotos, el mismo dibujo en verde y en rojo) solo se distinguen por el color o ni así, y
el requisito es no depender del color. El precio: un icono genérico (bola verde, aspa) no dice de
qué espacio es; el logo sigue en la ficha y el nombre al tocar. Si el icono falla, vuelve el
marcador con logo y símbolo.

**Medido** (2026-12-24, emulador): 86 espacios publican los dos en `state.icon`; en 5 son la misma
URL. De los 81 restantes, en **71** cargan los dos. En los otros 10: seis con enlaces rotos (404 o
similar), uno con certificado no válido (se ve con «Permitir SSL no seguro», no probado), uno que
no contesta, uno con un enlace roto solo en «abierto» y uno cuyo GIF de «abierto» pasa de 5 MB
(en estos dos, «cerrado» sí se ve). Unos 6 son carteles muy alargados (Chaospott, IT-Syndikat,
Netz39…) que a 32 dp casi no se leen: ahí informan la forma, el borde y el texto.

**Carga** (`ui/components/StateIconLoader.kt`): la misma descarga, límites y caché que los logos
(`LogoStore`, `LogoQueue`), a 56 dp, en `cacheDir/state_icons`. Solo los que están en pantalla, de
4 en 4; de un GIF, el primer fotograma. Nada desde widgets ni en segundo plano.

**Carga** (`ui/map/LogoStore.kt`, `LogoMarkers.kt`):

- Solo los de marcadores sueltos a la vista, de 4 en 4; lo pendiente que sale de la vista se
  olvida. Nada desde widgets ni en segundo plano. Un fallo se reintenta al volver la red.
- Límites, por ser URL de terceros: 5 MB de descarga y 16 Mpx de imagen. Solo `http(s)`; el
  `http` sin cifrar ya estaba permitido en el manifiesto para los endpoints. El avatar de
  fablabs.io no se pide.
- Se guardan reducidos al tamaño del marcador en `cacheDir/map_logos` (unos 1,7 MB todos) y se
  renuevan a los 30 días; si no se puede, vale la copia.
- Cada logo es una imagen del estilo, y solo cambia el `iconImage` de la capa de puntos: ni el
  estilo ni la fuente GeoJSON se recargan.

## Medidas

Emulador Pixel 8 (API 36.1, GL por software), 16 arrastres iguales en tres zonas, APK de
depuración antes y después, alternados; mediana de 9 y 6 pasadas. Sirven para comparar, no como
cifras de un teléfono.

| Zona (zoom) | Fotogramas | p50 ms | p90 ms | CPU (ticks) | PSS (MB) |
|---|---|---|---|---|---|
| Países Bajos (6,8) | 104 → 107 | 24 → 23 | 48 → 53 | 1005 → 1030 | 204 → 203 |
| Madrid (10,5) | 120 → 116 | 24 → 22 | 53 → 53 | 983 → 983 | 194 → 188 |
| Europa (4,2) | 97 → 99 | 25 → 22 | 48 → 48 | 1030 → 1009 | 207 → 209 |

Las diferencias quedan dentro de la variación entre pasadas. Se probó desactivar las transiciones
de símbolos al añadir logos: no hacía falta (no parpadea) y empeoraba el movimiento.

## Consecuencias

- El APK de depuración, con las cuatro ABI, pasa de 24,7 a 68,0 MB. En un móvil arm64 son unos
  11,2 MB más instalados (unos 3,9 MB de descarga comprimida). Si se distribuye el APK
  directamente, conviene separarlo por ABI o publicar un App Bundle.
- Las teselas se piden a un tercero, que ve qué zona se mira. No se envía la posición.
- Cada espacio cuyo marcador se ve recibe una petición de su logo o de su icono desde el móvil; las
  listas y la ficha piden los iconos de lo que enseñan.
- El mapa dibujado no lo lee TalkBack; la vista de lista tiene los mismos espacios y filtros.
