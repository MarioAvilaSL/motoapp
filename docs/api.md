# API REST (fase 1)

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

Campos: `name`, `vehicleType` (`motorcycle` por defecto), `brand`, `model`, `year`, `engineCc`, `plate` (se guarda en mayúsculas; única entre motos activas del usuario, 409 `plate_in_use`), `acquiredOn` (`YYYY-MM-DD`), `initialKm` (0 por defecto), `recommendedOil`, `oilCapacityL`, `notes`. Un texto vacío equivale a `null`. Se rechazan campos desconocidos.

Cada escritura toma el siguiente `server_seq` del usuario dentro de la misma transacción; la sincronización (fase 2) lo usará como cursor.
