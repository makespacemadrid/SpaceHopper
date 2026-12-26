# Conocimiento del proyecto

Lo que se ha aprendido trabajando en este proyecto: por qué algo es así, cómo
se hace algo, qué falla, dónde está algo. Una entrada por cosa, en
`docs/knowledge/<tema>.md`; este índice lo genera el script y sólo lista las
vigentes. Léelo al empezar una tarea; abre una entrada sólo si te hace falta.

- Dentro de Fulcrum: `knowledge_search`, `knowledge_show`, `knowledge_add`,
  `knowledge_update`. Fuera: `python3 .fulcrum/bin/knowledge --help`.
- Tipos: `aprendizaje` (por qué es así), `receta` (cómo se hace), `problema`
  (algo que falla y no es una tarea), `decision` (enlaza su ADR) y
  `referencia` (dónde está algo).
- Escribe en el momento en que aprendes algo que costó encontrar, y corrige o
  marca obsoleta una entrada en cuanto veas que ya no es cierta. No edites
  este índice a mano.

## Datos de SpaceAPI y fablabs.io (`datos`)

- datos#1 [aprendizaje] El lastSeen del agregado no dice que el espacio haya contestado
- datos#2 [referencia] Qué fuentes de datos se miraron y con qué condiciones

## Probar en emulador (`emulador`)

- emulador#1 [problema] El mapa sale sin marcadores ni etiquetas en el emulador
- emulador#2 [receta] Probar el refresco de widgets sin esperar en el emulador
