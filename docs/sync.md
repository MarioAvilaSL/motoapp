# Sincronización (fases 2 y 3)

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

## Lado Android (implementado)

- **Room con UUID**: las cuatro tablas usan un UUID de texto como clave. La base pasó a la versión 2 y es un archivo nuevo (`motoapp_v2.db`); como no había datos que conservar, la anterior se borra. A partir de ahora, cada cambio de esquema llevará su `Migration`.
- **Perfil de moto completo**: todos los campos de la API (cilindrada, fecha de adquisición, aceite recomendado, capacidad, notas) y el odómetro.
- **Estado de sincronización en cada moto**: `versionServidor` (0 = nunca enviada), `camposPendientes` (qué campos cambiaron aquí), `eliminado` (borrada, esperando confirmación) y `errorSync` (motivo de un rechazo).
- **Cambios locales**: cada guardado anota qué campos cambiaron y pide una sincronización; la app nunca espera al servidor. Una moto que el servidor nunca vio se borra de inmediato; una ya sincronizada se oculta y se borra al confirmarlo el servidor.
- **Motor** (`SyncRepository`): envía lo pendiente en lotes de 50 y luego trae los cambios por cursor, página a página, guardando el cursor tras cada una. Una sola sincronización a la vez.
- **Segundo plano** (WorkManager): se pide una al guardar y hay una periódica cada 15 minutos; solo corre con red y reintenta con espera creciente. Sin sesión no hace nada.
- **Sesión**: el refresh token se cifra con una clave del Android Keystore (AES-GCM); el token de acceso vive solo en memoria y se renueva solo al recibir 401, con una sola renovación a la vez.
- **Indicadores**: "Pendiente de sincronizar" o el motivo del rechazo en cada moto, y la pantalla *Configuración → Cuenta y sincronización* (estado, última vez, pendientes, sincronizar ahora).
- **Una cuenta por teléfono**: si inicias sesión con otra cuenta distinta a la que ya sincronizó, la app lo rechaza para no mezclar datos.

### Decisiones y límites
| Decisión | A favor | En contra |
|---|---|---|
| Conexión `http` permitida (`usesCleartextTraffic`) | Funciona con tu PC en la red local sin certificados. | El tráfico (incluida la contraseña al iniciar sesión) va sin cifrar: solo para redes de confianza. Para usarlo fuera de casa hace falta HTTPS (fase de despliegue). |
| Base nueva en vez de migrar | Cero riesgo de datos corruptos; no había nada que conservar. | Quien tuviera datos de la versión anterior los pierde (no es tu caso). |
| Solo las motos se sincronizan por ahora | Se pudo probar de punta a punta con el servidor. | Aceites, mantenimientos y viajes siguen solo locales hasta que tengan su tabla en el servidor (siguientes fases). Si borras una moto sincronizada, su historial local se conserva hasta que el servidor confirme. |
| Lectura-modificación-escritura sin transacción en las ediciones | Código simple. | Una edición hecha exactamente mientras llega una respuesta del servidor podría perder un campo (ventana de milisegundos, uso de una sola persona). |

### Cómo se probó
- API: 66 pruebas (incluye sincronización con concurrencia, reintentos, fusión y aislamiento entre usuarios).
- Android, lógica pura (traducción de campos, fusión, JSON): 30 pruebas JUnit (`./gradlew testDebugUnitTest`).
- Simulación de un teléfono contra la API real (Kotlin compilado con las mismas clases de la app): 14 escenarios de punta a punta. Pantallas, WorkManager y Keystore **solo se verifican en tu teléfono o emulador**.

## Entidades de mantenimiento (fase 3, servidor)
`push`/`pull` manejan cuatro entidades: `motorcycle`, `plan`, `record` y `part`. Cada una se describe con una especificación (tabla, campos, esquema de validación, padres, campos inmutables) y comparten el mismo motor de fusión por campos y de idempotencia.
- **Orden de envío**: el padre antes que el hijo (moto → plan/registro → pieza). Un hijo cuyo padre no existe (o es de otro usuario) se rechaza con `parent_missing`, sin afectar al resto.
- **Inmutables**: `motorcycleId` de plan/registro y `recordId` de pieza no se pueden cambiar (`immutable_field`).
- **Borrado en cascada**: borrar una moto o un registro marca como borrados a sus hijos, cada uno con su propio número de cambio, para que los demás dispositivos los reciban.
- **Odómetro**: al aplicar un registro, el servidor sube `currentKm` de la moto (nunca lo baja); la moto llega en el siguiente `pull` con su versión nueva.
- **`pull` consistente**: se lee todo en una sola transacción de lectura con instantánea, así el cursor no puede saltarse un cambio confirmado a mitad de la lectura; los resultados de todas las tablas se mezclan por número de cambio.

## Mantenimiento en Android (fase 3B)
- **Base local v3.** `planes`, `registros` y `piezas` (ids UUID, columnas de sincronización iguales a las de las motos). La migración 2→3 borra las tablas antiguas `aceites` y `mantenimientos` y crea las nuevas; las motos y los viajes se conservan. Como el teléfono ya había sincronizado antes, `SesionStore.prepararEsquema` reinicia el cursor una vez para volver a descargar todo (lo que ya se conocía se ignora por su versión).
- **Motor genérico.** `EsquemaSync` traduce cada entidad a los nombres de campo de la API y `MotorSync` aplica las mismas reglas que las motos: se envía solo lo cambiado, un campo editado mientras se enviaba sigue pendiente, lo recibido no pisa lo pendiente, el borrado gana. Las motos siguen con su propio código (`SyncLogic`), ya probado.
- **Orden de envío:** moto → plan → registro → pieza. Un rechazo (por ejemplo `parent_missing`) marca solo esa fila con su motivo.
- **Borrados.** Una fila nunca enviada se borra del todo; una ya sincronizada se marca y se borra al confirmarlo el servidor. Las piezas de un registro borrado no se envían (el servidor las borra en cascada). Al borrar un plan, sus registros se desvinculan (`planId = null`).
- **Estado de los planes.** `CalculoPlan` (Kotlin puro) es el mismo cálculo que `apps/api/src/maintenance/status.ts`; las pruebas verifican que teléfono y API den el mismo estado, fechas y km restantes.
- **Avisos.** `AvisosWorker` (cada 6 h) y la apertura de la app revisan los planes y notifican una vez al pasar a "próximo" y otra al pasar a "vencido"; al cumplirse el plan, el aviso se rearma.
