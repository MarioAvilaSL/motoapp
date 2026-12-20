import assert from 'node:assert/strict';
import { after, before, describe, it } from 'node:test';
import { DatabaseService } from '../src/database.service.js';
import { runMigrations } from '../src/db/migrate.js';
import { registerUser, startTestApp, type TestApp } from './helpers.js';

describe('migraciones', () => {
  let api: TestApp;
  before(async () => { api = await startTestApp(); });
  after(async () => { await api.close(); });

  it('quedan registradas al arrancar', async () => {
    const { rows } = await api.sql('SELECT name FROM schema_migrations ORDER BY name');
    assert.deepEqual(rows.map((r) => r.name), ['001_cuentas_y_motos.sql', '002_kilometraje_actual.sql', '003_mantenimiento.sql']);
  });

  it('ejecutarlas otra vez no aplica nada', async () => {
    assert.deepEqual(await runMigrations(api.app.get(DatabaseService)), []);
  });

  it('crean las tablas dentro del esquema de pruebas', async () => {
    const { rows } = await api.sql(
      'SELECT table_name FROM information_schema.tables WHERE table_schema = $1 ORDER BY table_name',
      [api.schema],
    );
    assert.deepEqual(
      rows.map((r) => r.table_name),
      ['maintenance_plans', 'maintenance_records', 'motorcycles', 'record_parts', 'refresh_tokens', 'schema_migrations', 'users'],
    );
  });

  it('las pruebas no escriben en el esquema public', async () => {
    // Si public tiene las tablas (porque ejecutaste la API en desarrollo), sus datos no deben cambiar.
    const exists = await api.sql(`SELECT to_regclass('public.users') AS t`);
    if (!exists.rows[0].t) return;
    const count = () => api.sql('SELECT count(*)::int AS n FROM public.users');
    const before = (await count()).rows[0].n;
    await registerUser(api);
    assert.equal((await count()).rows[0].n, before);
    assert.equal((await api.sql('SELECT count(*)::int AS n FROM users')).rows[0].n, 1);
  });
});
