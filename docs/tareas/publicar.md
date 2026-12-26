---
nombre: Publicar SpaceHopper
objetivo: Que la app rehecha llegue a quien la usa sin problemas de condiciones
prioridad: P2
estado: activa
creada: 2026-12-26
siguiente: 3
---

- [ ] #1 ¿Pedimos permiso a fablabs.io antes de publicar la app con sus datos?
  - tipo: pregunta
  - porque: Su documentación pide registrar la aplicación y no se encontró licencia de los datos que la app ya usa
  - opciones: Pedir permiso o registrar la app antes de publicar (recomendada) — Se publica con sus datos cuando contesten; si dicen que no, se apaga esa fuente | Publicar ya sin pedirlo — Sale antes, con el riesgo de que protesten o bloqueen la descarga | Publicar sin fablabs.io — Sale sin ese riesgo, pero sin los unos 2.300 fablabs
  - actualizada: 2026-12-26
- [ ] #2 Corregir en dos comentarios del código la ruta de las decisiones que citan
  - estado: borrador
  - complejidad: baja
  - porque: Quien los siga no encuentra el documento: han cambiado de nombre y uno ya apuntaba a otro que no existía
  - comprobar: Las rutas citadas en Scheduling.kt y MapStyles.kt existen; tests, lint y build pasan
  - zona: app/src/main/java/com/mks/hackerspaces/Scheduling.kt, app/src/main/java/com/mks/hackerspaces/ui/map/MapStyles.kt
  - actualizada: 2026-12-26
