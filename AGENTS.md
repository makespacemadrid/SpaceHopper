# SpaceHopper

## El proyecto

App Android (Kotlin, Jetpack Compose, Glance, WorkManager, MapLibre) que muestra qué
hackerspaces están abiertos según [SpaceAPI](https://spaceapi.io/): favoritos, directorio,
mapa, avisos y tres widgets. Se ha rehecho por fases y lo rehecho está en `master`, sin publicar:
la última versión etiquetada, `v1.2.0`, es anterior. Arquitectura, datos, pantallas y mapa
están descritos en [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md). Decisiones: `docs/DECISIONS/`.

### Compilar y probar

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

JDK 17 o superior y el SDK de Android (`sdk.dir` en `local.properties`, que no está en git:
en un worktree nuevo hay que copiarlo). APK: `app/build/outputs/apk/debug/app-debug.apk`.
Los tests son de JVM, sin emulador. La máquina es compartida: un build cada vez, con
`--max-workers=4`.

### Qué no tocar (rompe a quien ya la tiene instalada)

- `applicationId` `com.mks.hackerspaces`.
- Ficheros DataStore `settings` y `widget_prefs`, sus claves, y las claves del estado de los
  widgets (`WidgetStateKeys`).
- Nombre completo de las clases que Android, Glance o WorkManager guardan fuera de la app:
  `MainActivity`, `SpaceWidgetReceiver`, `SpaceWidgetMinimalReceiver`,
  `SpaceWidgetConfigurationActivity`, `WidgetPinnedReceiver`, `SpaceWidget`,
  `SpaceWidgetMinimal`, `FavoritesWidgetReceiver`, `FavoritesWidget`, `RefreshSpaceWidgetAction`,
  `StatusRefreshWorker`, `BackgroundReceiver`. Están en el paquete raíz y ahí se quedan.

## Cómo trabajar

- No digas que algo está hecho o funciona sin la prueba delante: la salida
  del test, del build o del despliegue. Si no lo has podido comprobar, dilo.
- Ante un fallo, primero reprodúcelo y encuentra la causa; después arréglalo.
- Si el proyecto tiene tests, un fallo se arregla con un test que falla antes
  del arreglo y pasa después.
- Una revisión, de una persona o de otro agente, se comprueba punto por punto
  antes de aplicarla o rechazarla.

## Higiene del repositorio

- `.gitignore` al día desde el principio: al añadir un lenguaje, un gestor de
  paquetes o una herramienta, ignora lo que genera (dependencias, entornos
  virtuales, builds, cachés, logs) ANTES del primer commit que lo arrastraría.
- Si creas un `Dockerfile`, crea a la vez su `.dockerignore`: como mínimo
  `.git`, dependencias, builds y `.env*`.
- Nunca hagas commit de secretos ni de ficheros `.env`. Deja un `.env.example`
  con los nombres de las variables y sin valores.

## Dónde estás

Quien te habla probablemente te sigue desde la web o el móvil de Fulcrum, no
desde esta terminal: dale enlaces absolutos y clicables, nunca `localhost`.

**Contenedor de Fulcrum** (existe `FULCRUM_CONTAINER`) o **workspace de
Coder** (existe `CODER=true`), los dos con `VSCODE_PROXY_URI`:

- Cada puerto en el que escuches tiene su URL: `VSCODE_PROXY_URI` con
  `{{port}}` sustituido por el puerto:
  `echo "$VSCODE_PROXY_URI" | sed 's/{{port}}/5173/'`
- Ese enlace exige la sesión del usuario en Fulcrum (o en Coder): lo abre su
  navegador, no un `curl` desde fuera.
- Si el contenedor tiene escritorio, lo que abras con interfaz gráfica el
  usuario lo ve allí.
- La app se sirve en la raíz de un subdominio. Si el framework comprueba el
  `Host` (Vite `server.allowedHosts`, Django `ALLOWED_HOSTS`...), añade ese
  dominio.
- En Coder, lo que no esté bajo `$HOME` puede perderse al reiniciar el
  workspace (paquetes instalados con `apt`, `/tmp`).

**Otra máquina** (sin `VSCODE_PROXY_URI`): no hay proxy de puertos. Para
enseñar algo en un puerto, pregunta cómo exponerlo; no abras puertos al
exterior por tu cuenta.

**En las dos**: lanza los servidores de larga duración en segundo plano
(`tmux`, `nohup ... &`) y di cómo pararlos. Uno en primer plano bloquea tu
turno.

## Tareas

Las tareas del proyecto y su estado viven en `docs/tareas/`, un fichero por
línea de trabajo (lo cuenta `docs/tareas/README.md`). Dentro de Fulcrum se
llevan con sus herramientas de tareas; fuera, con `python3 .fulcrum/bin/tareas`.
Apunta ahí lo que te piden y lo que propones, y márcalo hecho cuando lo hayas
comprobado. Si trabajas para un agente que te supervisa, marcarlo hecho sólo
propone el cierre: él lo verifica y lo cierra. Lo que el usuario conteste en
una tarea está en su fichero de detalle, en «Del usuario».

## Conocimiento

Lo que se aprende trabajando en el proyecto vive en `docs/knowledge/`, una
entrada corta por cosa y un fichero por tema; `docs/knowledge/README.md` es su
índice. Léelo al empezar una tarea y busca ahí antes de rebuscar en el código.
Cuando aprendas algo que costó encontrar (por qué algo es así, cómo se hace,
qué falla), apúntalo en el momento; si una entrada ya no es cierta, corrígela
o márcala obsoleta. Dentro de Fulcrum, con sus herramientas de conocimiento;
fuera, con `python3 .fulcrum/bin/knowledge`. Las decisiones con alternativas
van a un ADR en `docs/DECISIONS/`; luego `python3 .fulcrum/bin/knowledge mapa`
pone al día su índice y `docs/README.md`, el mapa de qué va dónde.

## Trabajo concurrente

Puede haber otros agentes trabajando a la vez en este mismo repositorio.
Coordínate con ellos con las herramientas de Fulcrum (servidor MCP `fulcrum`).

- Haz commit sólo de tus ficheros (`git add <ruta>`), nunca `git add -A` ni
  `git commit -a`.
- Si ves cambios que no son tuyos, no los reviertas ni los incluyas.

## Reglas del coder

Las sigue cada sesión que un agente (el del proyecto) lanza para un encargo:
Fulcrum se las pasa con él, así que el encargo sólo trae lo propio de la
tarea. No van con quien trabaja directamente con el usuario. Ajústalas a este
proyecto.

- Trabaja en un worktree propio creado desde la rama principal, siempre en
  `.worktrees/<nombre>` dentro del proyecto
  (`git worktree add .worktrees/<nombre> -b <nombre> master`), no en la
  carpeta del proyecto ni fuera de ella: ahí Fulcrum lo ve y avisa de lo que
  queda sin integrar. Si el encargo lleva tarea, llámalo como ella
  (`agentes-180`). Si el encargo ya te deja en uno, sigue en él.
- Haz commit sólo de tus ficheros, por nombre (`git add <ruta>`).
- Sin push, merge, subida de versión ni despliegue: lo integra quien te lo
  encargó.
- La máquina es compartida: tests y builds de uno en uno y con límite de
  memoria.
- Un fallo se arregla con un test que falla antes y pasa después. Al final,
  los tests del proyecto enteros.
- Al terminar, devuelve tus commits, la salida de los tests, las decisiones
  que tomaste y lo que no pudiste comprobar.
