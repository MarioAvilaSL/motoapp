# API REST (fases 1 a 3)

Prefijo `/api`. Cuerpos y respuestas en JSON. Los errores llevan `code` y `message`; los de validación (400) añaden `errors: [{ field, message }]`.

## Sesiones

| Método y ruta | Descripción |
| --- | --- |
| `POST /auth/register` | `{ email, password, client? }`. Contraseña de 10 a 128 caracteres. 201. 403 si `ALLOW_REGISTRATION=false`; 409 si el correo existe |
| `POST /auth/login` | `{ email, password, client? }`. 200; 401 con el mismo mensaje para clave incorrecta y correo inexistente |
| `POST /auth/refresh` | Cambia el refresh token por uno nuevo. Web: cookie. Móvil: `{ refreshToken }` |
| `POST /auth/logout` | Revoca la sesión (204, aunque ya estuviera cerrada) |
| `GET /auth/me` | Usuario de la sesión (requiere token de acceso) |

`client` es `"web"` (por defecto) o `"mobile"`.

- **Web:** el refresh token va en la cookie `motoapp_rt` (HttpOnly, SameSite=Strict, ruta `/api/auth`, 30 días). El cuerpo solo trae `accessToken`.
- **Móvil:** el cuerpo trae `accessToken` (15 minutos) y `refreshToken`, que la app guarda cifrado.
- Cada refresh rota el token. Si se reutiliza uno ya rotado pasados 10 segundos, se revoca toda la sesión.
- Login, registro y refresh tienen límite de intentos por IP (`AUTH_ATTEMPTS_PER_MINUTE`, 10 por defecto; refresh, 6 veces más). Responde 429.

Las rutas protegidas piden `Authorization: Bearer <accessToken>`.

## Motocicletas

| Método y ruta | Descripción |
| --- | --- |
| `GET /motorcycles` | `{ motorcycles: [...] }` solo del usuario |
| `POST /motorcycles` | Obligatorios: `name`, `brand`, `model`. 201 |
| `GET /motorcycles/:id` | 404 si no existe o es de otro usuario |
| `PATCH /motorcycles/:id` | Requiere `version` y al menos un campo. 409 `version_conflict` (con `current`) si la versión no coincide |
| `DELETE /motorcycles/:id` | Borrado lógico, 204 |

Campos: `name`, `vehicleType` (`motorcycle` por defecto), `brand`, `model`, `year`, `engineCc`, `plate` (se guarda en mayúsculas; única entre motos activas del usuario, 409 `plate_in_use`), `acquiredOn` (`YYYY-MM-DD`), `initialKm` (0 por defecto), `currentKm` (kilometraje actual; si no se envía, igual al inicial; nunca menor que el inicial; un PATCH que lo baje responde 400), `recommendedOil`, `oilCapacityL`, `notes`. Un texto vacío equivale a `null`. Se rechazan campos desconocidos.

Cada escritura toma el siguiente `server_seq` del usuario dentro de la misma transacción; la sincronización (fase 2) lo usará como cursor.

## Sincronización (fase 2)

Pensada para clientes sin conexión permanente (la app Android). Todo requiere `Authorization: Bearer <token>`. El protocolo completo y sus decisiones están en `docs/sync.md`.

### `GET /api/sync/pull?since=<cursor>&limit=<1-500>`
Devuelve los cambios del usuario posteriores a `since` (0 la primera vez), ordenados:

```json
{ "changes": [ { "entity": "motorcycle", "id": "…", "seq": 7, "version": 3, "deleted": false, "record": { … } } ],
  "cursor": 7, "hasMore": false }
```
Un borrado llega con `deleted: true` y `record: null`. El cliente guarda `cursor` y lo envía la próxima vez; si `hasMore` es true, pide otra página enseguida.

### `POST /api/sync/push`
Cuerpo: `{ "ops": [ { "entity": "motorcycle" | "plan" | "record" | "part", "kind": "upsert" | "delete", "id": "<uuid del cliente>", "baseVersion": 0, "changes": { …solo los campos cambiados… } } ] }` (1 a 100 operaciones). Responde 201 con un resultado por operación, en el mismo orden:

| `status` | Significado |
|---|---|
| `applied` | Aplicada sobre la versión que el cliente conocía. `record` trae el estado final. |
| `merged` | El servidor tenía cambios más nuevos; solo se escribieron los campos enviados. |
| `unchanged` | No había nada que cambiar: reintentar es seguro. |
| `deleted` | La moto está borrada en el servidor: el cliente debe quitarla. |
| `rejected` | No se aplicó. `code`: `validation_error` (con `errors`), `plate_in_use`, `id_in_use`, `parent_missing` (el padre no existe o es de otro usuario), `immutable_field` (p. ej. mover un registro a otra moto). |

Una operación rechazada no afecta a las demás.

## Mantenimiento (fase 3)

Todo requiere `Authorization: Bearer <token>`. Un id ajeno, inexistente o mal formado responde 404.

| Método y ruta | Qué hace |
|---|---|
| `GET /api/motorcycles/:id/maintenance?today=YYYY-MM-DD` | Planes, historial (con piezas) y `status` calculado de cada plan. `today` es la fecha local del cliente. |
| `POST /api/motorcycles/:id/maintenance-plans` | Crea un plan. Necesita al menos una regla: `everyKm`, `everyDays` o `dueOn`. `warnKm` (200) y `warnDays` (15) son opcionales. |
| `PATCH /api/maintenance-plans/:id` | Edita campos sueltos. Quitar la última regla da 400. |
| `DELETE /api/maintenance-plans/:id` | Borra el plan; los registros ya hechos se conservan. |
| `POST /api/motorcycles/:id/maintenance-records` | Crea un registro con su lista `parts` en una sola transacción. |
| `PATCH /api/maintenance-records/:id` | Edita el registro; si viene `parts`, es la lista completa (sin id = crear, con id = editar, faltante = borrar). |
| `DELETE /api/maintenance-records/:id` | Borra el registro y sus piezas. |

**Estado de un plan** (`status[]`): `state` = `ok | upcoming | overdue | inactive`, `reason` (`km | days | date`), `baseKm/baseOn` (último registro del plan, o la moto si no hay), `dueKm`, `dueOn`, `remainingKm`, `remainingDays`. Con varias reglas manda la peor ("lo que ocurra primero"). Se calcula al pedirlo; no se guarda.

**Odómetro**: un registro con `odometerKm` mayor al de la moto lo sube; nunca lo baja. **Costos**: el `cost` del registro es el único que cuentan las estadísticas; el de cada pieza es informativo. Borrar una moto borra en cascada sus planes, registros y piezas (los demás dispositivos los reciben como borrados en `pull`).
