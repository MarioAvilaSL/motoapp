import assert from 'node:assert/strict';
import { after, before, describe, it } from 'node:test';
import { registerUser, startTestApp, type TestApp } from './helpers.js';

const minimal = { name: 'Mi moto', brand: 'Yamaha', model: 'MT-03' };

describe('motocicletas', () => {
  let api: TestApp;
  let ana: { token: string; id: string };
  let beto: { token: string; id: string };

  before(async () => {
    api = await startTestApp();
    ana = await registerUser(api);
    beto = await registerUser(api);
  });
  after(async () => { await api.close(); });

  const create = (token: string, body: object = minimal) => api.request('/motorcycles', { method: 'POST', token, body });

  it('exige iniciar sesión', async () => {
    assert.equal((await api.request('/motorcycles')).status, 401);
    assert.equal((await api.request('/motorcycles', { method: 'POST', body: minimal })).status, 401);
  });

  describe('crear', () => {
    it('con los datos mínimos, aplica los valores por defecto', async () => {
      const reply = await create(ana.token);
      assert.equal(reply.status, 201);
      assert.match(reply.body.id, /^[0-9a-f-]{36}$/);
      assert.equal(reply.body.vehicleType, 'motorcycle');
      assert.equal(reply.body.initialKm, 0);
      assert.equal(reply.body.version, 1);
      assert.equal(reply.body.year, null);
      assert.equal(reply.body.plate, null);
    });

    it('con todos los campos, devolviendo cada tipo correcto', async () => {
      const reply = await create(ana.token, {
        ...minimal,
        year: 2024,
        engineCc: 321,
        plate: ' abc-123 ',
        acquiredOn: '2026-11-20',
        initialKm: 12.5,
        recommendedOil: '10W-40 semisintético',
        oilCapacityL: 1.9,
        notes: 'Comprada nueva',
      });
      assert.equal(reply.status, 201);
      assert.equal(reply.body.plate, 'ABC-123');
      assert.equal(reply.body.acquiredOn, '2026-11-20', 'la fecha no cambia por zona horaria');
      assert.equal(reply.body.initialKm, 12.5);
      assert.equal(reply.body.oilCapacityL, 1.9);
      assert.equal(reply.body.engineCc, 321);
    });

    it('rechaza datos inválidos indicando el campo', async () => {
      const cases: [object, string][] = [
        [{ brand: 'X', model: 'Y' }, 'name'],
        [{ ...minimal, name: '   ' }, 'name'],
        [{ ...minimal, year: 1800 }, 'year'],
        [{ ...minimal, engineCc: 0 }, 'engineCc'],
        [{ ...minimal, initialKm: -1 }, 'initialKm'],
        [{ ...minimal, acquiredOn: '2026-02-30' }, 'acquiredOn'],
        [{ ...minimal, oilCapacityL: 0 }, 'oilCapacityL'],
        [{ ...minimal, vehicleType: 'bicicleta' }, 'vehicleType'],
      ];
      for (const [body, field] of cases) {
        const reply = await create(ana.token, body);
        assert.equal(reply.status, 400, JSON.stringify(body));
        assert.ok(reply.body.errors.some((e: { field: string }) => e.field === field), `${field}: ${JSON.stringify(reply.body)}`);
      }
    });

    it('rechaza campos desconocidos, como userId o version', async () => {
      assert.equal((await create(ana.token, { ...minimal, userId: beto.id })).status, 400);
      assert.equal((await create(ana.token, { ...minimal, version: 9 })).status, 400);
    });

    it('no permite repetir una placa activa, pero sí entre usuarios distintos', async () => {
      assert.equal((await create(ana.token, { ...minimal, plate: 'PLACA-1' })).status, 201);
      const dup = await create(ana.token, { ...minimal, plate: 'placa-1' });
      assert.equal(dup.status, 409);
      assert.equal(dup.body.code, 'plate_in_use');
      assert.equal((await create(beto.token, { ...minimal, plate: 'PLACA-1' })).status, 201);
    });
  });

  describe('separación por usuario', () => {
    it('cada usuario ve solo sus motos y no puede leer, editar ni borrar las ajenas', async () => {
      const own = (await create(ana.token, { ...minimal, name: 'Solo de Ana' })).body;
      const list = await api.request('/motorcycles', { token: beto.token });
      assert.ok(list.body.motorcycles.every((m: { id: string }) => m.id !== own.id));

      assert.equal((await api.request(`/motorcycles/${own.id}`, { token: beto.token })).status, 404);
      const patch = await api.request(`/motorcycles/${own.id}`, {
        method: 'PATCH', token: beto.token, body: { version: own.version, name: 'Robada' },
      });
      assert.equal(patch.status, 404);
      assert.equal((await api.request(`/motorcycles/${own.id}`, { method: 'DELETE', token: beto.token })).status, 404);

      const intact = await api.request(`/motorcycles/${own.id}`, { token: ana.token });
      assert.equal(intact.body.name, 'Solo de Ana');
      assert.equal(intact.body.version, 1);
    });

    it('un id mal formado responde 404', async () => {
      assert.equal((await api.request('/motorcycles/no-es-un-uuid', { token: ana.token })).status, 404);
    });
  });

  describe('editar', () => {
    it('cambia solo lo enviado y sube la versión', async () => {
      const moto = (await create(ana.token, { ...minimal, year: 2020, notes: 'nota' })).body;
      const reply = await api.request(`/motorcycles/${moto.id}`, {
        method: 'PATCH', token: ana.token, body: { version: moto.version, name: 'Renombrada' },
      });
      assert.equal(reply.status, 200);
      assert.equal(reply.body.name, 'Renombrada');
      assert.equal(reply.body.year, 2020);
      assert.equal(reply.body.notes, 'nota');
      assert.equal(reply.body.version, 2);
    });

    it('permite borrar un dato opcional con null o con texto vacío', async () => {
      const moto = (await create(ana.token, { ...minimal, year: 2020, notes: 'nota' })).body;
      const reply = await api.request(`/motorcycles/${moto.id}`, {
        method: 'PATCH', token: ana.token, body: { version: 1, year: null, notes: '  ' },
      });
      assert.equal(reply.status, 200);
      assert.equal(reply.body.year, null);
      assert.equal(reply.body.notes, null);
    });

    it('con una versión vieja responde 409 e incluye el estado actual', async () => {
      const moto = (await create(ana.token)).body;
      await api.request(`/motorcycles/${moto.id}`, { method: 'PATCH', token: ana.token, body: { version: 1, name: 'Primero' } });
      const stale = await api.request(`/motorcycles/${moto.id}`, {
        method: 'PATCH', token: ana.token, body: { version: 1, name: 'Segundo' },
      });
      assert.equal(stale.status, 409);
      assert.equal(stale.body.code, 'version_conflict');
      assert.equal(stale.body.current.name, 'Primero');
      assert.equal(stale.body.current.version, 2);
    });

    it('si dos ediciones llegan a la vez con la misma versión, solo una se aplica', async () => {
      const moto = (await create(ana.token)).body;
      const edit = (name: string) =>
        api.request(`/motorcycles/${moto.id}`, { method: 'PATCH', token: ana.token, body: { version: 1, name } });
      const results = await Promise.all([edit('A'), edit('B'), edit('C')]);
      assert.deepEqual(results.map((r) => r.status).sort(), [200, 409, 409]);
    });

    it('exige version y al menos un campo; no deja cambiar la placa a una repetida', async () => {
      const moto = (await create(ana.token, { ...minimal, plate: 'EDIT-1' })).body;
      const other = (await create(ana.token, { ...minimal, plate: 'EDIT-2' })).body;
      const url = (id: string) => `/motorcycles/${id}`;
      assert.equal((await api.request(url(moto.id), { method: 'PATCH', token: ana.token, body: { name: 'x' } })).status, 400);
      assert.equal((await api.request(url(moto.id), { method: 'PATCH', token: ana.token, body: { version: 1 } })).status, 400);
      const clash = await api.request(url(other.id), { method: 'PATCH', token: ana.token, body: { version: 1, plate: 'edit-1' } });
      assert.equal(clash.status, 409);
      assert.equal(clash.body.code, 'plate_in_use');
    });
  });

  describe('borrar', () => {
    it('la moto deja de aparecer, borrar de nuevo da 404 y la placa queda libre', async () => {
      const moto = (await create(ana.token, { ...minimal, plate: 'BORRA-1' })).body;
      assert.equal((await api.request(`/motorcycles/${moto.id}`, { method: 'DELETE', token: ana.token })).status, 204);
      assert.equal((await api.request(`/motorcycles/${moto.id}`, { token: ana.token })).status, 404);
      const list = await api.request('/motorcycles', { token: ana.token });
      assert.ok(list.body.motorcycles.every((m: { id: string }) => m.id !== moto.id));
      assert.equal((await api.request(`/motorcycles/${moto.id}`, { method: 'DELETE', token: ana.token })).status, 404);
      assert.equal((await create(ana.token, { ...minimal, plate: 'BORRA-1' })).status, 201);
    });

    it('es un borrado lógico: la fila sigue en la base, marcada, para la sincronización', async () => {
      const moto = (await create(ana.token)).body;
      await api.request(`/motorcycles/${moto.id}`, { method: 'DELETE', token: ana.token });
      const { rows } = await api.sql('SELECT deleted_at, version FROM motorcycles WHERE id = $1', [moto.id]);
      assert.ok(rows[0].deleted_at);
      assert.equal(rows[0].version, 2);
    });
  });

  describe('contador de cambios (server_seq)', () => {
    it('cada escritura recibe el siguiente número del usuario, sin saltos ni repetidos', async () => {
      const carla = await registerUser(api);
      const moto = (await create(carla.token)).body; // 1
      await api.request(`/motorcycles/${moto.id}`, { method: 'PATCH', token: carla.token, body: { version: 1, name: 'Z' } }); // 2
      const other = (await create(carla.token)).body; // 3
      await api.request(`/motorcycles/${other.id}`, { method: 'DELETE', token: carla.token }); // 4
      await api.request(`/motorcycles/${moto.id}`, { method: 'PATCH', token: carla.token, body: { version: 1, name: 'falla' } }); // 409: no consume número

      const { rows } = await api.sql('SELECT id, server_seq FROM motorcycles WHERE user_id = $1 ORDER BY server_seq', [carla.id]);
      assert.deepEqual(rows.map((r) => r.server_seq), [2, 4]);
      const user = await api.sql('SELECT last_seq FROM users WHERE id = $1', [carla.id]);
      assert.equal(user.rows[0].last_seq, 4);
    });
  });
});
