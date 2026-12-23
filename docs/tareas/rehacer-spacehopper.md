---
nombre: Rehacer SpaceHopper
prioridad: P2
estado: activa
creada: 2026-12-23
siguiente: 7
---

## #1 Rehacer SpaceHopper por fases
- porque: La app carga los datos de forma ineficiente, gasta batería con los widgets y su diseño y su mapa se han quedado cortos

- [ ] #2 Cargar todos los espacios de una vez y guardarlos en el móvil
  - estado: en_curso
  - porque: Hoy hace hasta 200 peticiones para el mapa y sin red no muestra nada
  - por: fulcrum:0a8b22fb-e948-4635-bf75-6081a7a38f6a
  - actualizada: 2026-12-23
- [x] #3 Investigar qué permite Android para refrescar widgets y comparar mapas
  - porque: Hay que saberlo antes de rehacer los widgets y el mapa
  - nota: Informe en docs/investigacion/widgets-y-mapa.md. Contrastado: osmdroid archivado, MapLibre 13.8.1, estilos de OpenFreeMap (200), métricas de widgets cada hora y updatePeriodMillis con WAKEUP en el código de Android 17. Nada probado en un móvil.
  - hecho: 2026-12-23
  - actualizada: 2026-12-23
- [ ] #4 Rediseñar las pantallas y mostrar los datos nuevos de cada espacio
  - porque: Mejora la estética y aprovecha mensajes, calendarios, contactos y sensores que hoy se ignoran
  - espera: #2
  - actualizada: 2026-12-23
- [ ] #5 Rehacer el mapa con agrupación y ficha de cada espacio
  - porque: Con unos 210 espacios, los puntos sueltos se amontonan y dicen poco
  - espera: #2
  - ref: docs/investigacion/widgets-y-mapa.md
  - actualizada: 2026-12-23
- [ ] #6 Rehacer los widgets sin consultas periódicas en segundo plano
  - porque: Evita gastar batería cuando nadie mira el widget
  - espera: #2
  - ref: docs/investigacion/widgets-y-mapa.md
  - actualizada: 2026-12-23
