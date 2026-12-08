# Sincronización (fase 2)

## Objetivo
La app Android funciona sin conexión y la web necesita Internet. Cuando hay red, los dos lados se igualan contra la API (PostgreSQL es la fuente de verdad).

## Piezas ya implementadas en el servidor
- **UUID generados en el cliente**: crear una moto sin conexión no necesita al servidor para tener identificador.
- **Cursor por usuario** (`users.last_seq`): cada escritura recibe el siguiente número dentro de su transacción. `GET /sync/pull?since=N` devuelve lo que tenga un número mayor que N. Como las escrituras de un usuario se serializan, los números nunca se "cuelan" por detrás del cursor.
- **Borrado lógico**: un borrado es un cambio más (`deleted: true`), así los demás dispositivos se enteran.
- **Operaciones idempotentes**: reenviar lo mismo no crea versiones nuevas ni gasta números de cambio. Un reintento tras un corte de red es seguro.
- **Un resultado por operación**: una operación inválida (p. ej. placa repetida) no tumba el lote.

## Política de conflictos: fusión por campos
El cliente envía solo los campos que cambió. El servidor los escribe sobre su estado actual:

- Dos dispositivos que cambian campos distintos → se conservan ambos cambios (`merged`).
- Dos dispositivos que cambian el mismo campo → gana el último en sincronizar.
- **Kilometraje actual**: se combina con el máximo; nunca retrocede (RNF11).
- **Editar algo ya borrado** → gana el borrado (`deleted`).

| A favor | En contra |
|---|---|
| Sin historial de versiones ni pantalla de resolución: no se pierde trabajo si se tocan campos distintos. | Si dos dispositivos cambian el mismo campo, el cambio anterior se pierde sin aviso. |
| Simple de probar y de razonar. | La restricción entre campos relacionados (p. ej. inicial y actual) la garantiza el servidor al final, no el cliente. |

Se eligió así porque el uso es de una sola persona con dos dispositivos: los choques reales son raros y el "último gana" es lo que se espera. Si más adelante hiciera falta avisar al usuario, `merged` ya permite mostrarlo.

## Pendiente (siguiente paso: Android)
1. Room con UUID como clave, y columnas de estado de sincronización (`pendiente`, `versión del servidor`, `borrado`).
2. Perfil de moto completo en Android (hoy tiene menos campos que la API) y odómetro.
3. Inicio de sesión en la app y almacenamiento seguro del token.
4. Cola de cambios pendientes, WorkManager con reintentos y indicador de "pendiente de sincronizar".
5. Mantenimientos, aceites y viajes: se sincronizarán cuando existan en el servidor (cada uno con su tabla y la misma mecánica).
