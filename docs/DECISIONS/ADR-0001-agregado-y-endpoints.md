# ADR-0001: Agregado para la lista, endpoint del espacio para lo que se mira

**Status**: aceptado
**Date**: 2026-12-23
**Línea**: rehacer-spacehopper

## Contexto

La app bajaba el directorio y luego hasta 200 endpoints. `https://api.spaceapi.io/` devuelve
todo en una respuesta.

Comprobado el 2026-12-23:

- Es el servicio *collector* de
  [SpaceApi/directory-api](https://github.com/SpaceApi/directory-api/blob/master/collector/main.go)
  (la [configuración de despliegue](https://github.com/SpaceApi/provisioning/blob/master/deployment/roles/directory/files/docker-compose.yml)
  asigna `api.spaceapi.io` a `collector`, y su `/openapi.json` se identifica así).
- Se reconstruye cada minuto (`@every 1m`). Medido: en 75 s, `lastSeen` avanzó 50–70 s en 256
  de 258 entradas.
- `lastSeen` es la hora en que el *validador* contestó sobre esa URL, **no** la última vez que el
  espacio respondió: las 47 entradas inalcanzables de la muestra tenían un `lastSeen` reciente
  (salvo 2) y ninguna traía `data`. Si el validador no contesta, se conserva el `lastSeen`
  anterior y la entrada queda sin `data`.
- El [validador](https://github.com/SpaceApi/validator/blob/master/v2/validator.go) lee el
  endpoint en el momento, sin caché, y **si falla el TLS reintenta sin verificar** (6 entradas con
  certificado no válido traían datos).
- 258 entradas, 211 con `data`, 197 `valid`, ~292 KB, sin compresión, sin `ETag` ni
  `Last-Modified`. El directorio sí tiene `ETag`.

Se infiere (no verificable desde fuera) que la imagen desplegada corresponde a `master`; lo
observado es coherente.

## Alternativas

1. **Solo endpoints** (como antes): datos de primera mano, pero cientos de peticiones y nada si
   no se hacen.
2. **Solo agregado**: una petición, hasta ~1 min de retraso; pero cada consulta pesa 292 KB, no
   ve los espacios que él no alcanza y depende de un tercero.
3. **Híbrido** (elegida).

## Decisión

El agregado alimenta lista, directorio y mapa. El endpoint directo se usa para favoritos,
detalle y widgets cuando el dato guardado es viejo o se pide refrescar. Un dato del agregado con
pocos minutos basta: el widget de *un* espacio no descarga 292 KB.

`directory.spaceapi.io` queda como complemento: nombres de las entradas sin `data` y lista de
emergencia en un primer arranque con el agregado caído.

## Consecuencias

- El mapa completo cuesta una petición; desaparece el ajuste «Max spaces».
- El ajuste «unsafe SSL» no se aplica al agregado ni al directorio, solo a los espacios.
- El agregado puede mostrar datos de un espacio con certificado inválido aunque «unsafe SSL»
  esté apagado. Se acepta: son datos públicos de estado.
- Sin revalidación HTTP, se limita a una descarga automática cada 5 min.
