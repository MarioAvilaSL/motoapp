import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { after, before, describe, it } from 'node:test';
import { registerUser, startTestApp, type TestApp } from './helpers.js';

const base = { name: 'Mi moto', brand: 'Yamaha', model: 'MT-03' };

describe('odómetro (REST)', () => {
  let api: TestApp;
  let ana: { token: string };
  before(async () => {
    api = await startTestApp();
    ana = await registerUser(api);
  });
  after(async () => { await api.close(); });

  const create = (body: object) => api.request('/motorcycles', { method: 'POST', token: ana.token, body });

  it('el kilometraje actual parte del inicial si no se indica', async () => {
    const reply = await create({ ...base, initialKm: 1500 });
    assert.equal(reply.body.currentKm, 1500);
  });

  it('rechaza un actual menor que el inicial al crear', async () => {
    const reply = await create({ ...base, initialKm: 1500, currentKm: 10 });
    assert.equal(reply.status, 400);
    assert.equal(reply.body.errors[0].field, 'currentKm');
  });

  it('sube, pero no retrocede', async () => {
    const moto = (await create({ ...base, initialKm: 100 })).body;
    const up = await api.request(`/motorcycles/${moto.id}`, { method: 'PATCH', token: ana.token, body: { version: 1, currentKm: 250.5 } });
    assert.equal(up.status, 200);
    assert.equal(up.body.currentKm, 250.5);
    const down = await api.request(`/motorcycles/${moto.id}`, { method: 'PATCH', token: ana.token, body: { version: 2, currentKm: 200 } });
    assert.equal(down.status, 400);
    assert.equal(down.body.errors[0].field, 'currentKm');
  });

  it('subir el inicial por encima del actual arrastra al actual', async () => {
    const moto = (await create({ ...base, initialKm: 100 })).body;
    const reply = await api.request(`/motorcycles/${moto.id}`, { method: 'PATCH', token: ana.token, body: { version: 1, initialKm: 500 } });
    assert.equal(reply.body.currentKm, 500);
  });
});

describe('sincronización', () => {
  let api: TestApp;
  let ana: { token: string; id: string };
  let beto: { token: string; id: string };

  before(async () => {
    api = await startTestApp();
    ana = await registerUser(api);
    beto = await registerUser(api);
  });
  after(async () => { await api.close(); });

  const push = (token: string, ops: object[]) => api.request('/sync/push', { method: 'POST', token, body: { ops } });
  const upsert = (id: string, changes: object, baseVersion = 0) => ({ entity: 'motorcycle', kind: 'upsert', id, baseVersion, changes });
  const pull = (token: string, since = 0, limit = 200) => api.request(`/sync/pull?since=${since}&limit=${limit}`, { token });

  it('exige iniciar sesión', async () => {
    assert.equal((await api.request('/sync/pull')).status, 401);
    assert.equal((await api.request('/sync/push', { method: 'POST', body: { ops: [] } })).status, 401);
  });

  it('crea con el UUID que trae el cliente', async () => {
    const id = randomUUID();
    const reply = await push(ana.token, [upsert(id, { ...base, initialKm: 10 })]);
    assert.equal(reply.status, 201);
    const [result] = reply.body.results;
    assert.equal(result.status, 'applied');
    assert.equal(result.record.id, id);
    assert.equal(result.record.version, 1);
    assert.equal(result.record.currentKm, 10);
    assert.equal((await api.request(`/motorcycles/${id}`, { token: ana.token })).status, 200);
  });

  it('reintentar la misma operación es seguro: no crea otra versión', async () => {
    const id = randomUUID();
    const op = upsert(id, base);
    await push(ana.token, [op]);
    const again = (await push(ana.token, [op])).body.results[0];
    assert.equal(again.status, 'unchanged');
    assert.equal(again.record.version, 1);
    const list = await api.request('/motorcycles', { token: ana.token });
    assert.equal(list.body.motorcycles.filter((m: any) => m.id === id).length, 1);
  });

  it('fusiona por campos: dos dispositivos con campos distintos no se pisan', async () => {
    const id = randomUUID();
    await push(ana.token, [upsert(id, base)]);
    // El dispositivo A cambió el nombre sobre la versión 1; el B cambió las notas sobre la misma versión 1.
    const a = (await push(ana.token, [upsert(id, { name: 'Nombre A' }, 1)])).body.results[0];
    assert.equal(a.status, 'applied');
    const b = (await push(ana.token, [upsert(id, { notes: 'Notas B' }, 1)])).body.results[0];
    assert.equal(b.status, 'merged');
    assert.equal(b.record.name, 'Nombre A');
    assert.equal(b.record.notes, 'Notas B');
    assert.equal(b.record.version, 3);
  });

  it('si ambos cambian el mismo campo, gana el último en sincronizar', async () => {
    const id = randomUUID();
    await push(ana.token, [upsert(id, base)]);
    await push(ana.token, [upsert(id, { name: 'Primero' }, 1)]);
    const second = (await push(ana.token, [upsert(id, { name: 'Segundo' }, 1)])).body.results[0];
    assert.equal(second.status, 'merged');
    assert.equal(second.record.name, 'Segundo');
  });

  it('el kilometraje actual nunca retrocede al sincronizar', async () => {
    const id = randomUUID();
    await push(ana.token, [upsert(id, { ...base, currentKm: 900 })]);
    const result = (await push(ana.token, [upsert(id, { currentKm: 400, notes: 'x' }, 1)])).body.results[0];
    assert.equal(result.record.currentKm, 900);
    assert.equal(result.record.notes, 'x');
    const higher = (await push(ana.token, [upsert(id, { currentKm: 1200 }, 2)])).body.results[0];
    assert.equal(higher.record.currentKm, 1200);
  });

  it('borrar es idempotente y deja una marca que llega por pull', async () => {
    const id = randomUUID();
    await push(ana.token, [upsert(id, base)]);
    const del = { entity: 'motorcycle', kind: 'delete', id, baseVersion: 1 };
    assert.equal((await push(ana.token, [del])).body.results[0].status, 'deleted');
    assert.equal((await push(ana.token, [del])).body.results[0].status, 'deleted');
    const change = (await pull(ana.token)).body.changes.find((c: any) => c.id === id);
    assert.equal(change.deleted, true);
    assert.equal(change.record, null);
    assert.equal((await api.request(`/motorcycles/${id}`, { token: ana.token })).status, 404);
  });

  it('editar una moto que ya se borró en el servidor responde "deleted"', async () => {
    const id = randomUUID();
    await push(ana.token, [upsert(id, base)]);
    await push(ana.token, [{ entity: 'motorcycle', kind: 'delete', id, baseVersion: 1 }]);
    const result = (await push(ana.token, [upsert(id, { name: 'Tarde' }, 1)])).body.results[0];
    assert.equal(result.status, 'deleted');
  });

  it('una operación mala no afecta a las demás', async () => {
    const good = randomUUID();
    const bad = randomUUID();
    const reply = await push(ana.token, [upsert(bad, { name: 'Sin marca' }), upsert(good, base)]);
    const [r1, r2] = reply.body.results;
    assert.equal(r1.status, 'rejected');
    assert.equal(r1.code, 'validation_error');
    assert.ok(r1.errors.some((e: any) => e.field === 'brand'));
    assert.equal(r2.status, 'applied');
  });

  it('rechaza una placa repetida solo en esa operación', async () => {
    await push(ana.token, [upsert(randomUUID(), { ...base, plate: 'SYN-001' })]);
    const reply = await push(ana.token, [upsert(randomUUID(), { ...base, plate: 'syn-001' }), upsert(randomUUID(), base)]);
    assert.equal(reply.body.results[0].code, 'plate_in_use');
    assert.equal(reply.body.results[1].status, 'applied');
  });

  it('no deja usar ni tocar el id de otro usuario', async () => {
    const id = randomUUID();
    await push(ana.token, [upsert(id, base)]);
    const steal = (await push(beto.token, [upsert(id, { name: 'Mía' }, 1)])).body.results[0];
    assert.equal(steal.status, 'rejected');
    assert.equal(steal.code, 'id_in_use');
    const erase = (await push(beto.token, [{ entity: 'motorcycle', kind: 'delete', id, baseVersion: 1 }])).body.results[0];
    assert.equal(erase.code, 'id_in_use');
    const still = await api.request(`/motorcycles/${id}`, { token: ana.token });
    assert.equal(still.body.name, 'Mi moto');
    assert.equal((await pull(beto.token)).body.changes.some((c: any) => c.id === id), false);
  });

  it('valida el formato de la petición', async () => {
    assert.equal((await push(ana.token, [])).status, 400);
    assert.equal((await push(ana.token, [{ entity: 'motorcycle', kind: 'upsert', id: 'no-es-uuid' }])).status, 400);
    assert.equal((await api.request('/sync/pull?since=-1', { token: ana.token })).status, 400);
  });

  describe('pull', () => {
    it('entrega los cambios en orden, pagina con el cursor y no repite lo ya recibido', async () => {
      const user = await registerUser(api);
      const ids = [randomUUID(), randomUUID(), randomUUID()];
      await push(user.token, ids.map((id, i) => upsert(id, { ...base, name: `Moto ${i}` })));

      const first = (await pull(user.token, 0, 2)).body;
      assert.equal(first.changes.length, 2);
      assert.equal(first.hasMore, true);
      assert.deepEqual(first.changes.map((c: any) => c.id), ids.slice(0, 2));

      const second = (await pull(user.token, first.cursor, 2)).body;
      assert.equal(second.changes.length, 1);
      assert.equal(second.hasMore, false);
      assert.equal(second.changes[0].id, ids[2]);

      const empty = (await pull(user.token, second.cursor)).body;
      assert.deepEqual(empty.changes, []);
      assert.equal(empty.cursor, second.cursor);

      // Un cambio posterior aparece una sola vez, con el cursor ya guardado.
      await push(user.token, [upsert(ids[0], { notes: 'nuevo' }, 1)]);
      const later = (await pull(user.token, second.cursor)).body;
      assert.equal(later.changes.length, 1);
      assert.equal(later.changes[0].record.notes, 'nuevo');
    });

    it('también entrega lo creado por la API REST (la web)', async () => {
      const user = await registerUser(api);
      const moto = (await api.request('/motorcycles', { method: 'POST', token: user.token, body: base })).body;
      const changes = (await pull(user.token)).body.changes;
      assert.equal(changes[0].id, moto.id);
      await api.request(`/motorcycles/${moto.id}`, { method: 'DELETE', token: user.token });
      const after = (await pull(user.token, changes[0].seq)).body.changes;
      assert.equal(after[0].deleted, true);
    });

    it('solo entrega lo del propio usuario', async () => {
      const user = await registerUser(api);
      assert.deepEqual((await pull(user.token)).body.changes, []);
    });
  });

  it('un reintento no gasta números de cambio', async () => {
    const user = await registerUser(api);
    const id = randomUUID();
    await push(user.token, [upsert(id, base)]);
    const { rows: [before] } = await api.sql('SELECT last_seq FROM users WHERE id = $1', [user.id]);
    await push(user.token, [upsert(id, base)]);
    const { rows: [after] } = await api.sql('SELECT last_seq FROM users WHERE id = $1', [user.id]);
    assert.equal(after.last_seq, before.last_seq);
  });

  it('envíos y escrituras REST simultáneos no se bloquean entre sí y los cambios quedan numerados sin repetir', async () => {
    const user = await registerUser(api);
    const ids = Array.from({ length: 8 }, () => randomUUID());
    const replies = await Promise.all([
      ...ids.map((id) => push(user.token, [upsert(id, base)])),
      ...ids.slice(0, 4).map(() => api.request('/motorcycles', { method: 'POST', token: user.token, body: base })),
    ]);
    assert.ok(replies.every((r) => r.status === 201));
    const { changes } = (await pull(user.token)).body;
    assert.equal(changes.length, 12);
    assert.equal(new Set(changes.map((c: any) => c.seq)).size, 12);
  });
});
