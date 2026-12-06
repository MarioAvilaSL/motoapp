# MotoApp

Gestión de motocicletas: mantenimientos, aceite y consumibles, kilometraje, viajes con GPS, recordatorios y gastos.
App Android que funciona sin conexión, web y API con PostgreSQL, sincronizadas entre sí.

Estado: **fase 0 (base del proyecto)**. Plan completo en `docs/`.

| Carpeta | Contenido |
| --- | --- |
| `apps/android` | App Android (Kotlin, Compose, Room). Parte de ControlAceite, con su historial |
| `apps/api` | API REST (NestJS) |
| `apps/web` | Web (React, TypeScript, Vite) |
| `infra` | PostgreSQL con Docker |

## Requisitos en Windows

1. [Node.js 22 LTS](https://nodejs.org) (incluye npm)
2. [Docker Desktop](https://www.docker.com/products/docker-desktop/) (para PostgreSQL)
3. [Git](https://git-scm.com/download/win)
4. [Android Studio](https://developer.android.com/studio) (incluye JDK 17+ y el SDK)

## Arrancar API y web

En PowerShell, dentro de la carpeta del proyecto:

```powershell
npm install
Copy-Item apps\api\.env.example apps\api\.env
npm run db:up        # inicia PostgreSQL (puerto 5433)
npm run dev:api      # API en http://127.0.0.1:3000/api/health
```

En otra ventana de PowerShell:

```powershell
npm run dev:web      # web en http://localhost:5173
```

La web debe mostrar "API y base de datos funcionando". Si apagas Docker, mostrará que PostgreSQL no responde.

## Pruebas

```powershell
npm run db:up
npm test             # API (necesita PostgreSQL) y web
```

## Android

1. En Android Studio: *Open* y elige la carpeta `apps\android`. Espera a que termine la sincronización de Gradle.
2. Conecta el teléfono con depuración USB y pulsa *Run*.
3. Desde terminal: `cd apps\android` y `.\gradlew.bat testDebugUnitTest assembleDebug`.
   El APK queda en `app\build\outputs\apk\debug\app-debug.apk`.

GitHub Actions compila el APK en cada subida (pestaña *Actions*, artefacto `motoapp-debug-apk`).

## Seguridad del repositorio

El repositorio es público. `apps/api/.env` y las claves de firma están en `.gitignore`; no subas contraseñas reales.
La contraseña de `docker-compose.yml` es solo para desarrollo local y la base escucha únicamente en `127.0.0.1`.
