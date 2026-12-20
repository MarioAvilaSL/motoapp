import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { after, before, describe, it } from 'node:test';
import { registerUser, startTestApp, type TestApp } from './helpers.js';

const moto = { name: 'Mi moto', brand: 'Yamaha', model: 'MT-03', initialKm: 1000, acquiredOn: '2026-01-01' };

describe('mantenimiento (REST)', () => {
  let api: TestApp;
  let ana: { token: string; id: string };
  let beto: { token: string; id: string };
  let motoId: string;

  const req = (path: string, token: string, method = 'GET', body?: object) => api.request(path, { method, token, body });
  const plan = (body: object, token = ana.token, id = motoId) => req(`/motorcycles/${id}/maintenance-plans`, token, 'POST', body);
  const record = (body: object, token = ana.token, id = motoId) => req(`/motorcycles/${id}/maintenance-records`, token, 'POST', body);
  const overview = (token = ana.token, id = motoId, today = '2026-12-10') => req(`/motorcycles/${id}/maintenance?today=${today}`, token);

  before(async () => {
    api = await startTestApp();
    ana = await registerUser(api);
    beto = await registerUser(api);
  });
  after(async () => { await api.close(); });

  const newMoto = async (token = ana.token) => (await req('/motorcycles', token, 'POST', moto)).body.id as string;

  it('un plan necesita al menos una regla', async () => {
    motoId = await newMoto();
    const reply = await plan({ name: 'Cambio de aceite' });
    assert.equal(reply.status, 400);
    assert.equal(reply.body.errors[0].field, 'everyKm');
  });

  it('crea, lista con su estado, edita y borra un plan', async () => {
    const created = await plan({ name: 'Cambio de aceite', category: 'engine', consumableType: 'oil', everyKm: 3000, everyDays: 180 });
    assert.equal(created.status, 201);
    assert.equal(created.body.warnKm, 200);
    assert.equal(created.body.active, true);

    const view = (await overview()).body;
    assert.equal(view.plans.length, 1);
    assert.equal(view.status[0].planId, created.body.id);
    assert.equal(view.status[0].dueKm, 4000);
    assert.equal(view.status[0].state, 'overdue'); // 1 ene + 180 días ya pasó el 10 dic

    const patched = await req(`/maintenance-plans/${created.body.id}`, ana.token, 'PATCH', { everyDays: null, active: false });
    assert.equal(patched.status, 200);
    assert.equal(patched.body.everyDays, null);
    assert.equal((await overview()).body.status[0].state, 'inactive');

    assert.equal((await req(`/maintenance-plans/${created.body.id}`, ana.token, 'DELETE')).status, 204);
    assert.deepEqual((await overview()).body.plans, []);
    assert.equal((await req(`/maintenance-plans/${created.body.id}`, ana.token, 'DELETE')).status, 404);
  });

  it('quitar la última regla de un plan se rechaza', async () => {
    const created = (await plan({ name: 'Solo km', everyKm: 5000 })).body;
    const reply = await req(`/maintenance-plans/${created.id}`, ana.token, 'PATCH', { everyKm: null });
    assert.equal(reply.status, 400);
    assert.equal((await overview()).body.plans.find((p: any) => p.id === created.id).everyKm, 5000);
  });

  it('registra un mantenimiento con piezas, sube el odómetro y reinicia el plan', async () => {
    const id = await newMoto();
    const p = (await plan({ name: 'Aceite', everyKm: 3000 }, ana.token, id)).body;
    const reply = await record({
      planId: p.id, kind: 'consumable_change', performedOn: '2026-12-01', odometerKm: 2500, cost: 25.5, workDone: 'Cambio de aceite y filtro',
      parts: [
        { kind: 'consumable', brand: 'Motul', name: 'Aceite 5100', viscosity: '10W-40', oilType: 'semi_synthetic', quantity: 1.9, unit: 'l', cost: 18 },
        { kind: 'part', name: 'Filtro de aceite', quantity: 1, unit: 'unit' },
      ],
    }, ana.token, id);
    assert.equal(reply.status, 201);
    assert.equal(reply.body.parts.length, 2);
    assert.equal(reply.body.motorcycleId, id);

    const m = (await req(`/motorcycles/${id}`, ana.token)).body;
    assert.equal(m.currentKm, 2500);

    const view = (await overview(ana.token, id)).body;
    assert.equal(view.records.length, 1);
    assert.equal(view.records[0].parts[0].name, 'Aceite 5100');
    assert.equal(view.status[0].baseKm, 2500);
    assert.equal(view.status[0].dueKm, 5500);
    assert.equal(view.status[0].baseRecordId, reply.body.id);
    assert.equal(view.status[0].state, 'ok');
  });

  it('un registro con menos kilómetros no baja el odómetro', async () => {
    const id = await newMoto();
    await record({ performedOn: '2026-12-01', odometerKm: 5000 }, ana.token, id);
    await record({ performedOn: '2026-06-01', odometerKm: 2000, kind: 'initial' }, ana.token, id);
    assert.equal((await req(`/motorcycles/${id}`, ana.token)).body.currentKm, 5000);
  });

  it('el plan de un registro debe ser de la misma moto y no deja nada a medias', async () => {
    const a = await newMoto();
    const b = await newMoto();
    const planB = (await plan({ name: 'De B', everyKm: 1000 }, ana.token, b)).body;
    const reply = await record({ planId: planB.id, performedOn: '2026-12-01', odometerKm: 100, parts: [{ name: 'Pieza' }] }, ana.token, a);
    assert.equal(reply.status, 400);
    assert.deepEqual((await overview(ana.token, a)).body.records, []);
    const unknown = await record({ planId: randomUUID(), performedOn: '2026-12-01', odometerKm: 100 }, ana.token, a);
    assert.equal(unknown.status, 404);
  });

  it('editar un registro reconcilia sus piezas (crear, editar y quitar)', async () => {
    const id = await newMoto();
    const created = (await record({
      performedOn: '2026-12-01', odometerKm: 100,
      parts: [{ name: 'Uno' }, { name: 'Dos' }, { name: 'Tres' }],
    }, ana.token, id)).body;
    const [uno, dos] = created.parts;
    const reply = await req(`/maintenance-records/${created.id}`, ana.token, 'PATCH', {
      notes: 'revisado',
      parts: [{ id: uno.id, name: 'Uno editado', cost: 3 }, { name: 'Cuatro' }],
    });
    assert.equal(reply.status, 200);
    assert.equal(reply.body.notes, 'revisado');
    assert.deepEqual(reply.body.parts.map((p: any) => p.name).sort(), ['Cuatro', 'Uno editado']);
    assert.equal(reply.body.parts.find((p: any) => p.id === uno.id).cost, 3);
    assert.ok(!reply.body.parts.some((p: any) => p.id === dos.id));

    const stranger = await req(`/maintenance-records/${created.id}`, ana.token, 'PATCH', { parts: [{ id: randomUUID(), name: 'Ajena' }] });
    assert.equal(stranger.status, 400);
    assert.equal((await req(`/maintenance-records/${created.id}`, ana.token, 'PATCH', {})).status, 400);
  });

  it('borrar una moto o un registro borra también lo que cuelga de él', async () => {
    const user = await registerUser(api);
    const id = await newMoto(user.token);
    const p = (await plan({ name: 'P', everyKm: 1000 }, user.token, id)).body;
    const r = (await record({ planId: p.id, performedOn: '2026-12-01', odometerKm: 10, parts: [{ name: 'X' }] }, user.token, id)).body;

    await req(`/maintenance-records/${r.id}`, user.token, 'DELETE');
    let changes = (await req('/sync/pull', user.token)).body.changes;
    assert.equal(changes.find((c: any) => c.id === r.parts[0].id).deleted, true);
    assert.equal(changes.find((c: any) => c.id === r.id).deleted, true);

    const r2 = (await record({ performedOn: '2026-12-02', odometerKm: 20, parts: [{ name: 'Y' }] }, user.token, id)).body;
    assert.equal((await req(`/motorcycles/${id}`, user.token, 'DELETE')).status, 204);
    changes = (await req('/sync/pull', user.token)).body.changes;
    for (const gone of [p.id, r2.id, r2.parts[0].id, id]) {
      assert.equal(changes.find((c: any) => c.id === gone).deleted, true, `${gone} debería estar borrado`);
    }
    assert.equal((await overview(user.token, id)).status, 404);
  });

  it('cada usuario solo ve y toca lo suyo', async () => {
    const id = await newMoto();
    const p = (await plan({ name: 'Privado', everyKm: 1000 }, ana.token, id)).body;
    const r = (await record({ performedOn: '2026-12-01', odometerKm: 10 }, ana.token, id)).body;
    assert.equal((await overview(beto.token, id)).status, 404);
    assert.equal((await plan({ name: 'Intruso', everyKm: 1 }, beto.token, id)).status, 404);
    assert.equal((await record({ performedOn: '2026-12-01', odometerKm: 1 }, beto.token, id)).status, 404);
    assert.equal((await req(`/maintenance-plans/${p.id}`, beto.token, 'PATCH', { name: 'x' })).status, 404);
    assert.equal((await req(`/maintenance-plans/${p.id}`, beto.token, 'DELETE')).status, 404);
    assert.equal((await req(`/maintenance-records/${r.id}`, beto.token, 'PATCH', { notes: 'x' })).status, 404);
    assert.equal((await req(`/maintenance-records/${r.id}`, beto.token, 'DELETE')).status, 404);
    assert.equal((await req(`/maintenance-plans/no-es-uuid`, ana.token, 'DELETE')).status, 404);
    assert.equal((await req(`/motorcycles/${id}/maintenance`, '')).status, 401);
    const stillThere = (await overview(ana.token, id)).body;
    assert.equal(stillThere.plans[0].name, 'Privado');
    assert.equal(stillThere.records.length, 1);
  });

  it('valida los datos', async () => {
    const id = await newMoto();
    assert.equal((await record({ performedOn: 'ayer', odometerKm: 1 }, ana.token, id)).status, 400);
    assert.equal((await record({ performedOn: '2026-12-01', odometerKm: -5 }, ana.token, id)).status, 400);
    assert.equal((await record({ performedOn: '2026-12-01', odometerKm: 5, kind: 'otra' }, ana.token, id)).status, 400);
    assert.equal((await record({ performedOn: '2026-12-01', odometerKm: 5, parts: [{ name: 'X', quantity: 0 }] }, ana.token, id)).status, 400);
    assert.equal((await record({ performedOn: '2026-12-01', odometerKm: 5, motorcycleId: randomUUID() }, ana.token, id)).status, 400);
    assert.equal((await plan({ name: 'x', everyKm: -1 }, ana.token, id)).status, 400);
    assert.equal((await req(`/motorcycles/${id}/maintenance?today=ayer`, ana.token)).status, 400);
  });
});

describe('sincronización de mantenimiento', () => {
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
  const up = (entity: string, id: string, changes: object, baseVersion = 0) => ({ entity, kind: 'upsert', id, baseVersion, changes });
  const pull = (token: string, since = 0, limit = 200) => api.request(`/sync/pull?since=${since}&limit=${limit}`, { token });

  it('un teléfono envía moto, plan, registro y piezas en un solo lote y todo llega a otro dispositivo', async () => {
    const [m, p, r, part] = [randomUUID(), randomUUID(), randomUUID(), randomUUID()];
    const reply = await push(ana.token, [
      up('motorcycle', m, { name: 'M', brand: 'B', model: 'X', initialKm: 100 }),
      up('plan', p, { motorcycleId: m, name: 'Aceite', everyKm: 3000 }),
      up('record', r, { motorcycleId: m, planId: p, performedOn: '2026-12-01', odometerKm: 450, cost: 20 }),
      up('part', part, { recordId: r, name: 'Aceite', quantity: 1.5, unit: 'l' }),
    ]);
    assert.equal(reply.status, 201);
    assert.deepEqual(reply.body.results.map((x: any) => x.status), ['applied', 'applied', 'applied', 'applied']);

    const changes = (await pull(ana.token)).body.changes;
    const byEntity = Object.fromEntries(changes.map((c: any) => [c.entity, c]));
    assert.deepEqual(Object.keys(byEntity).sort(), ['motorcycle', 'part', 'plan', 'record']);
    // El registro subió el odómetro de la moto: la moto llega con su versión nueva.
    assert.equal(byEntity.motorcycle.record.currentKm, 450);
    assert.equal(byEntity.part.record.quantity, 1.5);
    const seqs = changes.map((c: any) => c.seq);
    assert.deepEqual(seqs, [...seqs].sort((a: number, b: number) => a - b));
  });

  it('la paginación mezcla los tipos en orden y no pierde ni repite cambios', async () => {
    const user = await registerUser(api);
    const m = randomUUID();
    const ops: object[] = [up('motorcycle', m, { name: 'M', brand: 'B', model: 'X' })];
    for (let i = 0; i < 5; i++) {
      const r = randomUUID();
      ops.push(up('plan', randomUUID(), { motorcycleId: m, name: `Plan ${i}`, everyDays: 30 }));
      ops.push(up('record', r, { motorcycleId: m, performedOn: '2026-12-01', odometerKm: i }));
      ops.push(up('part', randomUUID(), { recordId: r, name: `Pieza ${i}` }));
    }
    assert.equal((await push(user.token, ops)).body.results.every((x: any) => x.status === 'applied' || x.status === 'merged'), true);

    const seen: string[] = [];
    let cursor = 0;
    for (let guard = 0; guard < 50; guard++) {
      const page = (await pull(user.token, cursor, 4)).body;
      for (const c of page.changes) seen.push(`${c.entity}:${c.id}:${c.version}`);
      cursor = page.cursor;
      if (!page.hasMore) break;
    }
    // 1 moto + 5 planes + 5 registros + 5 piezas; la moto aparece una sola vez con su última versión.
    assert.equal(new Set(seen.map((s) => s.split(':').slice(0, 2).join(':'))).size, 16);
    assert.equal(seen.length, 16);
  });

  it('una pieza sin su registro, o un registro de una moto ajena, se rechaza solo a sí mismo', async () => {
    const m = randomUUID();
    await push(ana.token, [up('motorcycle', m, { name: 'M', brand: 'B', model: 'X' })]);
    const reply = await push(beto.token, [
      up('part', randomUUID(), { recordId: randomUUID(), name: 'Huérfana' }),
      up('plan', randomUUID(), { motorcycleId: m, name: 'En moto ajena', everyKm: 100 }),
      up('motorcycle', randomUUID(), { name: 'Propia', brand: 'B', model: 'X' }),
    ]);
    const [a, b, c] = reply.body.results;
    assert.equal(a.code, 'parent_missing');
    assert.equal(b.code, 'parent_missing');
    assert.equal(c.status, 'applied');
  });

  it('no se puede mover un registro a otra moto, pero sí cambiar el resto', async () => {
    const [m1, m2, r] = [randomUUID(), randomUUID(), randomUUID()];
    await push(ana.token, [
      up('motorcycle', m1, { name: 'M1', brand: 'B', model: 'X' }),
      up('motorcycle', m2, { name: 'M2', brand: 'B', model: 'X' }),
      up('record', r, { motorcycleId: m1, performedOn: '2026-12-01', odometerKm: 10 }),
    ]);
    const moved = (await push(ana.token, [up('record', r, { motorcycleId: m2 }, 1)])).body.results[0];
    assert.equal(moved.code, 'immutable_field');
    const same = (await push(ana.token, [up('record', r, { motorcycleId: m1, notes: 'ok' }, 1)])).body.results[0];
    assert.equal(same.status, 'applied');
    assert.equal(same.record.notes, 'ok');
  });

  it('fusiona por campos también en planes y registros, y reintentar es seguro', async () => {
    const [m, p] = [randomUUID(), randomUUID()];
    await push(ana.token, [
      up('motorcycle', m, { name: 'M', brand: 'B', model: 'X' }),
      up('plan', p, { motorcycleId: m, name: 'Plan', everyKm: 3000 }),
    ]);
    await push(ana.token, [up('plan', p, { name: 'Nombre A' }, 1)]);
    const merged = (await push(ana.token, [up('plan', p, { everyKm: 4000 }, 1)])).body.results[0];
    assert.equal(merged.status, 'merged');
    assert.equal(merged.record.name, 'Nombre A');
    assert.equal(merged.record.everyKm, 4000);
    const again = (await push(ana.token, [up('plan', p, { everyKm: 4000 }, 1)])).body.results[0];
    assert.equal(again.status, 'unchanged');
    assert.equal(again.record.version, merged.record.version);
  });

  it('borrar desde el teléfono una moto con historial borra todo y es idempotente', async () => {
    const [m, p, r, part] = [randomUUID(), randomUUID(), randomUUID(), randomUUID()];
    await push(ana.token, [
      up('motorcycle', m, { name: 'M', brand: 'B', model: 'X' }),
      up('plan', p, { motorcycleId: m, name: 'P', everyKm: 10 }),
      up('record', r, { motorcycleId: m, performedOn: '2026-12-01', odometerKm: 1 }),
      up('part', part, { recordId: r, name: 'X' }),
    ]);
    const del = { entity: 'motorcycle', kind: 'delete', id: m, baseVersion: 1 };
    assert.equal((await push(ana.token, [del])).body.results[0].status, 'deleted');
    assert.equal((await push(ana.token, [del])).body.results[0].status, 'deleted');
    const changes = (await pull(ana.token)).body.changes;
    for (const id of [m, p, r, part]) assert.equal(changes.find((c: any) => c.id === id).deleted, true);
    // Editar algo que ya se borró responde "deleted".
    assert.equal((await push(ana.token, [up('plan', p, { name: 'tarde' }, 1)])).body.results[0].status, 'deleted');
  });

  it('un id de plan no puede reutilizarse como moto de otro usuario, y los pull están aislados', async () => {
    const [m, p] = [randomUUID(), randomUUID()];
    await push(ana.token, [up('motorcycle', m, { name: 'M', brand: 'B', model: 'X' }), up('plan', p, { motorcycleId: m, name: 'P', everyKm: 10 })]);
    const steal = (await push(beto.token, [up('plan', p, { name: 'mío' }, 1)])).body.results[0];
    assert.equal(steal.code, 'id_in_use');
    const pulled = (await pull(beto.token)).body.changes;
    assert.equal(pulled.some((c: any) => c.id === p || c.id === m), false);
  });
});
