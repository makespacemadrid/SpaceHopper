# Otras fuentes de datos (investigación, sin integrar)

Consultado el 2026-12-23. «Comprobado» = visto en una respuesta o fichero ese día.

| Fuente | Comprobado | Licencia / condiciones | Aportaría | Recomendación |
|---|---|---|---|---|
| iCal de `feeds.calendar` | 90 espacios publican URL; 70 devolvieron un `VCALENDAR`, 11 otra cosa y 9 error | Cada calendario es de su espacio; no se vio ninguna licencia común | Próximos eventos en el detalle | **Sí, la primera.** Bajo demanda al abrir el detalle. Hace falta un parser iCal con recurrencias (p. ej. [ical4j](https://github.com/ical4j/ical4j), BSD) |
| [OpenStreetMap](https://taginfo.openstreetmap.org/tags/leisure=hackerspace) `leisure=hackerspace` | 1931 objetos según taginfo | [ODbL](https://www.openstreetmap.org/copyright): atribución y compartir igual de la base derivada | Muchos espacios sin SpaceAPI (sin estado abierto/cerrado), horarios y web | Sí, para el mapa, como capa distinta. No llamar a Overpass desde los móviles (dos consultas dieron 504 y el propio servidor pide no usarlo de forma automatizada): generar un extracto periódico y distribuirlo |
| [wiki.hackerspaces.org](https://wiki.hackerspaces.org) (API Semantic MediaWiki) | La consulta `Hackerspace status::active` devuelve 855 páginas, con coordenadas, web y a veces URL SpaceAPI | **No se encontró licencia**: `rightsinfo` vacío y ningún aviso en la portada. Tiene Anubis (antibots) delante | Directorio más amplio | No integrar sin preguntar antes a sus responsables |
| [mapall.space](https://mapall.space) | Combina SpaceAPI, fablab.io, Fablabs Québec y la wiki ([preguntas frecuentes](https://mapall.space/faq.php)); [código](https://github.com/zeno4ever/map-all-spaces) GPL-3.0 | La GPL es del código; **no se vio licencia de los datos** ni una API documentada | Poco que no den sus fuentes | No |
| [fablab.io](https://fablab.io) | Solo que mapall.space lo usa; su API no se probó | Sin revisar | Fablabs | Fuera del objetivo salvo que se quieran fablabs |

Inferencias, no comprobadas: que el solape entre OSM, la wiki y SpaceAPI exija casar entradas por
web o cercanía; que buena parte de las 855 páginas «active» de la wiki esté desactualizada.
