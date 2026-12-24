# Otras fuentes de datos

## fablabs.io (integrada, ADR-0007)

Comprobado el 2026-12-24:

- `GET https://api.fablabs.io/0/labs.json` responde 200 **sin credenciales**: 2903 labs, 5,5 MB,
  **sin compresión** aunque se pida gzip (la dejaría en 1,9 MB) y sin paginar (`page` y `per_page`
  se ignoran). ETag débil, `cache-control: max-age=0, private, must-revalidate`.
- Con `If-None-Match` contesta **304 sin cuerpo** (tarda unos 2 s, como el 200).
- `activity_status`: active 2036, null 465, planned 266, closed 106, corona 22, "" 8. Se excluyen
  closed y planned: quedan 2531, 2332 con coordenadas. 2854 traen `city`; todos, `country_code`.
- **Condiciones**: su [documentación](https://docs.fablabs.io/) pide registrar una aplicación y
  usar OAuth para la API, y **no se encontró licencia ni condiciones de uso de los datos**. La app
  usa el fichero público sin registrarse. Conviene que el dueño del proyecto pida permiso o
  registre la aplicación antes de publicarla; si dicen que no, se apaga la fuente.
- Lo que se hace por prudencia: cada móvil descarga directamente como mucho una vez por semana; no
  hay copia de los datos en el repo ni en el APK (los tests usan una muestra inventada); la app
  dice «Datos de fablabs.io» y enlaza a la ficha de cada lab. Las fichas incluyen correo y teléfono
  que sus gestores publicaron allí.

## Sin integrar

Consultado el 2026-12-23. «Comprobado» = visto en una respuesta o fichero ese día.

| Fuente | Comprobado | Licencia / condiciones | Aportaría | Recomendación |
|---|---|---|---|---|
| iCal de `feeds.calendar` | 90 espacios publican URL; 70 devolvieron un `VCALENDAR`, 11 otra cosa y 9 error | Cada calendario es de su espacio; no se vio ninguna licencia común | Próximos eventos en el detalle | **Sí, la primera.** Bajo demanda al abrir el detalle. Hace falta un parser iCal con recurrencias (p. ej. [ical4j](https://github.com/ical4j/ical4j), BSD) |
| [OpenStreetMap](https://taginfo.openstreetmap.org/tags/leisure=hackerspace) `leisure=hackerspace` | 1931 objetos según taginfo | [ODbL](https://www.openstreetmap.org/copyright): atribución y compartir igual de la base derivada | Muchos espacios sin SpaceAPI (sin estado abierto/cerrado), horarios y web | Sí, para el mapa, como capa distinta. No llamar a Overpass desde los móviles (dos consultas dieron 504 y el propio servidor pide no usarlo de forma automatizada): generar un extracto periódico y distribuirlo |
| [wiki.hackerspaces.org](https://wiki.hackerspaces.org) (API Semantic MediaWiki) | La consulta `Hackerspace status::active` devuelve 855 páginas, con coordenadas, web y a veces URL SpaceAPI | **No se encontró licencia**: `rightsinfo` vacío y ningún aviso en la portada. Tiene Anubis (antibots) delante | Directorio más amplio | No integrar sin preguntar antes a sus responsables |
| [mapall.space](https://mapall.space) | Combina SpaceAPI, fablab.io, Fablabs Québec y la wiki ([preguntas frecuentes](https://mapall.space/faq.php)); [código](https://github.com/zeno4ever/map-all-spaces) GPL-3.0 | La GPL es del código; **no se vio licencia de los datos** ni una API documentada | Poco que no den sus fuentes | No |

Inferencias, no comprobadas: que el solape entre OSM, la wiki y SpaceAPI exija casar entradas por
web o cercanía; que buena parte de las 855 páginas «active» de la wiki esté desactualizada.
