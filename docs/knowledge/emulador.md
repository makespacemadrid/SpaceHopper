---
nombre: Probar en emulador
siguiente: 3
---

- #1 [problema] El mapa sale sin marcadores ni etiquetas en el emulador
  - comprobado: 2026-12-26
  - enlaces: docs/ARQUITECTURA.md
  Con -gpu swiftshader_indirect no se dibujan los símbolos del mapa. Arrancar el emulador con -gpu swangle_indirect.

- #2 [receta] Probar el refresco de widgets sin esperar en el emulador
  - comprobado: 2026-12-26
  - enlaces: docs/DECISIONS/ADR-0004-refresco-de-widgets.md
  El emulador no suspende la CPU, así que una alarma sin despertar se entrega aunque la pantalla esté apagada; un móvil real la retendría. Para Doze: adb shell dumpsys battery unplug y adb shell dumpsys deviceidle force-idle; al acabar, adb shell dumpsys battery reset. am set-standby-bucket rare no se aplicó (seguía en Active): el cubo Rare quedó sin probar (2026-12-23).
