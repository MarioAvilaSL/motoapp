# Decisiones del proyecto (5 de diciembre de 2026)

- Android nativo en Kotlin y Compose, partiendo de ControlAceite.
- La web necesita Internet en la primera versión; el móvil funciona sin conexión.
- Interfaz solo para motos; la base conserva el campo de tipo de vehículo.
- Un solo concepto de plan de mantenimiento para rutinas, recordatorios y consumibles.
- Los costos se registran en el mantenimiento o la carga de combustible; no se duplican.
- Uso personal, APK instalado en teléfonos propios, repositorio público.
- Unidades: litros y dólares.

## Cambios respecto al plan inicial

- **Migraciones SQL propias en lugar de Prisma.** Ventajas: control total del SQL que necesita la sincronización (contador por usuario dentro de la transacción, índices parciales, borrado lógico); sin binarios que descargar; se pueden probar en este entorno. Desventajas: hay que escribir las consultas a mano, sin cliente generado. Se mantiene `pg` con consultas parametrizadas y Zod para validar.
- **Sincronización por fusión de campos** (fase 2): el cliente envía solo los campos que cambió y el servidor los escribe sobre su estado; el kilometraje actual combina con el máximo. Pros y contras en `docs/sync.md`.
- **Base de Room nueva con UUID** (fase 2) en lugar de migrar la anterior, porque no había datos que conservar.
- **Registro controlado por `ALLOW_REGISTRATION`**, porque el repositorio es público y la API será de uso personal.

## Fases

0 Base · 1 Cuentas y motos · 2 Sincronización · 3 Mantenimiento · 4 Viajes GPS · 5 Fotos · 6 Estadísticas · 7 Extras · 8 Publicación
