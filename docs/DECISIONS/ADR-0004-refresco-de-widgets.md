# ADR-0004: Refrescar los widgets cuando se usa el móvil, sin trabajo periódico

**Status**: aceptado
**Date**: 2026-12-23
**Línea**: rehacer-spacehopper

## Contexto

Antes había un trabajo periódico programado siempre (también sin widgets ni avisos). Se quiere
que el estado esté al día al verlo, sin consultas que gasten batería cuando nadie mira. Android
no avisa de que un widget está a la vista
([investigación, A1](../investigacion/widgets-y-mapa.md)).

## Alternativas

- **Trabajo periódico** (lo anterior): despierta la red cada 15 min aunque el móvil esté en un
  cajón.
- `updatePeriodMillis`: mínimo 30 min y despierta el móvil.
- Push: exige un servidor.
- **Alarma de un solo uso sin despertar** (elegida, A4 del informe).

## Decisión

Qué se programa lo decide una función pura (`planBackground`, en `Scheduling.kt`):

| Situación | Alarma de widgets | Trabajo periódico de avisos |
|---|---|---|
| Nada | no | no |
| Solo widgets | sí | no |
| Solo avisos (activos y algún espacio vigilado) | no | sí |
| Ambos | sí | sí |

- **Alarma**: `setWindow(ELAPSED_REALTIME, +15 min, 10 min)` hacia `BackgroundReceiver`. No
  despierta el móvil: si está dormido, se entrega cuando vuelve a usarse. Se rearma al saltar y
  al acabar cada refresco (también fallido), tras reiniciar (`BOOT_COMPLETED`) y tras actualizar
  (`MY_PACKAGE_REPLACED`); se cancela al quitar el último widget de cualquier tipo.
- El refresco automático es un trabajo de una vez **que exige red**: al saltar la alarma se
  redibujan los widgets (lo viejo se marca) y la descarga espera. Medido en el emulador: la alarma
  puede entregarse con la pantalla apagada y en Doze ligero, con la red cortada para la app; sin
  esa condición la descarga fallaba y el widget decía «no responde».
- **Además** se refresca al abrir la app (si el dato tiene más de 10 min), al tocar y al configurar.
- **`onUpdate`** solo descarga si algún espacio mostrado lleva más de 10 min sin intentarse,
  contando los intentos fallidos. Así no hay bucle: encolar en WorkManager puede provocar otro
  `onUpdate`, y sin red el dato seguiría siendo viejo para siempre.
- **Avisos**: trabajo periódico propio, con el intervalo de los ajustes. Si hay widgets, de paso
  los actualiza. El trabajo periódico de versiones anteriores se cancela.
- Un fallo sin conexión al tocar (o en el trabajo de avisos) deja además un trabajo de una vez, a la espera de red (solo con widgets).

## Consecuencias

- Es «al encender el móvil, si toca», no «al verlo»: el primer vistazo puede mostrar el dato
  anterior. Por eso cada widget lleva la hora del dato y marca lo que tiene más de 30 min.
- En Doze o en el cubo de reserva *Rare* el sistema puede retrasar la alarma o negar la red.
- Con la app cerrada a la fuerza no hay alarmas hasta abrirla.

## Medido (emulador Pixel 6, API 36.1, 2026-12-23)

- Pantalla apagada y sin cargador: la alarma se entregó a los 18–19 min sin esperar al
  encendido (el emulador no suspende la CPU; un móvil real la retendría).
- Doze profundo forzado con la alarma vencida: al salir, la alarma llegó en 0,03 s y los widgets
  estaban actualizados en 0,7 s.
- Treinta y cinco minutos sin trabajo periódico, y tres sin red con el dato viejo: ningún
  `onUpdate` de más.
- Sin probar: el cubo *Rare* (`am set-standby-bucket` no se aplicó: seguía en *Active*) y las
  capas de fabricante.

## Toques

- Widget de un espacio: tocar abre su detalle en la app (es la mayor superficie y lo más útil);
  un botón refresca. Sin sitio para el botón, solo abre.
- Widget de icono: tocar refresca. Solo cabe un gesto, y lo que se quiere de un icono es saber si
  sigue siendo verdad. Se reconfigura con pulsación larga.
- Lista de favoritos: cada fila abre su espacio; el botón refresca todos.
- Sin configurar: abre el selector.
