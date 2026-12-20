# MotoApp

Gestión de motocicletas: mantenimientos, aceite y consumibles, kilometraje, viajes con GPS, recordatorios y gastos.
App Android que funciona sin conexión, web y API con PostgreSQL, sincronizadas entre sí.

Estado: **fase 3A completa** (mantenimiento en API y web; falta la parte Android, fase 3B). Fase 2: sincronización bidireccional de motos entre la app Android (sin conexión) y la API/web, con odómetro. Fase 1: cuentas y motos en API y web. Plan en `docs/decisiones.md`; endpoints en `docs/api.md`; sincronización en `docs/sync.md`.

| Carpeta | Contenido |
| --- | --- |
| `apps/android` | App Android (Kotlin, Compose, Room). Parte de ControlAceite, con su historial |
| `apps/api` | API REST (NestJS) |
| `apps/web` | Web (React, TypeScript, Vite) |
| `infra` | PostgreSQL con Docker |

## Requisitos en Windows

1. [Node.js 22 LTS](https://nodejs.org) (incluye npm)
2. [PostgreSQL 16 o superior](https://www.postgresql.org/download/windows/) instalado, con `psql` disponible (o Docker Desktop, ver más abajo)
3. [Git](https://git-scm.com/download/win)
4. [Android Studio](https://developer.android.com/studio) (incluye JDK 17+ y el SDK)

## Preparar la base de datos (una sola vez)

Con tu PostgreSQL instalado, en PowerShell dentro de la carpeta del proyecto (te pedirá la clave del usuario `postgres`):

```powershell
psql -U postgres -v clave="ELIGE_UNA_CLAVE" -f infra/crear-base.sql
```

Si `psql` no se reconoce, usa la ruta completa, por ejemplo `& "C:\Program Files\PostgreSQL\17\bin\psql.exe" ...`.
Después copia la configuración y pon tu clave en `DATABASE_URL`:

```powershell
Copy-Item apps\api\.env.example apps\api\.env
notepad apps\api\.env
```

*Alternativa con Docker:* `npm run db:up` crea una base con el usuario `motoapp` en el puerto 5433; usa
`DATABASE_URL=postgresql://motoapp:motoapp_dev_only@localhost:5433/motoapp`.

## Configurar la API

En `apps\api\.env` hacen falta, además de `DATABASE_URL`, estas dos líneas (ver `.env.example`):

```powershell
# Genera un secreto y pégalo como JWT_SECRET=...
node -e "console.log(require('crypto').randomBytes(48).toString('base64url'))"
```

- `JWT_SECRET`: firma las sesiones; mínimo 32 caracteres, secreto, distinto en cada instalación.
- `ALLOW_REGISTRATION`: déjalo en `true` para crear tu cuenta y cámbialo a `false` después.

Al arrancar, la API crea o actualiza sola las tablas (migraciones en `apps/api/migrations`).

## Arrancar API y web

```powershell
npm install
npm run dev:api      # API en http://127.0.0.1:3000/api/health
```

En otra ventana de PowerShell:

```powershell
npm run dev:web      # web en http://localhost:5173
```

Abre la web, pulsa *Regístrate* y crea tu cuenta. Abajo de cada pantalla se ve si el servidor responde.

## Pruebas

```powershell
npm test             # API (necesita PostgreSQL y apps\api\.env) y web

Las pruebas de la API crean un esquema temporal aleatorio dentro de tu base y lo borran al terminar; no tocan tus datos.
```

## Android

1. En Android Studio: *Open* y elige la carpeta `apps\android`. Espera a que termine la sincronización de Gradle.
2. Conecta el teléfono con depuración USB y pulsa *Run*.
3. Desde terminal: `cd apps\android` y `.\gradlew.bat testDebugUnitTest assembleDebug`.
   El APK queda en `app\build\outputs\apk\debug\app-debug.apk`.

GitHub Actions compila el APK en cada subida (pestaña *Actions*, artefacto `motoapp-debug-apk`).

## Seguridad del repositorio

El repositorio es público. `apps/api/.env` y las claves de firma están en `.gitignore`; no subas contraseñas reales.
La contraseña de `docker-compose.yml` es solo para desarrollo local y esa base escucha únicamente en `127.0.0.1`.

## Usar la app Android con la API (fase 2)

1. En `apps\api\.env` pon `HOST=0.0.0.0` para que el teléfono pueda llegar a la API, y reinicia `npm run dev:api`.
2. Permite el puerto 3000 en el Firewall de Windows (red privada) cuando lo pregunte.
3. Averigua la IP de tu PC con `ipconfig` (por ejemplo `192.168.1.10`). El teléfono debe estar en la misma red Wi-Fi.
4. En la app: Perfil → ⚙ Configuración → **Cuenta y sincronización**. Escribe `http://192.168.1.10:3000` (en el emulador de Android Studio: `http://10.0.2.2:3000`), tu correo y contraseña, y pulsa *Crear cuenta* (o *Iniciar sesión* si ya la creaste en la web).
5. Las motos se sincronizan solas. Crea una moto sin conexión, vuelve a conectarte y aparecerá en la web (y al revés).

La conexión usa `http` sin cifrar: úsala solo en tu red de casa. Detalles y límites en `docs/sync.md`.
