import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import { planStatus, type MotoInput, type PlanInput, type RecordInput } from '../src/maintenance/status.js';

const moto = (currentKm: number, over: Partial<MotoInput> = {}): MotoInput => ({
  initialKm: 1000, currentKm, acquiredOn: '2026-01-01', ...over,
});
const plan = (over: Partial<PlanInput> = {}): PlanInput => ({
  id: 'p1', everyKm: 3000, everyDays: null, dueOn: null, warnKm: 200, warnDays: 15, active: true, createdOn: '2026-02-01', ...over,
});
const record = (over: Partial<RecordInput> = {}): RecordInput => ({
  id: 'r1', planId: 'p1', performedOn: '2026-06-01', odometerKm: 5000, ...over,
});
const TODAY = '2026-12-10';

describe('estado de un plan', () => {
  it('sin registros cuenta desde el kilometraje inicial de la moto', () => {
    const s = planStatus(plan(), [], moto(1500), TODAY);
    assert.equal(s.baseKm, 1000);
    assert.equal(s.dueKm, 4000);
    assert.equal(s.remainingKm, 2500);
    assert.equal(s.state, 'ok');
    assert.equal(s.baseRecordId, null);
  });

  it('con registros cuenta desde el último del plan, ignorando los de otros planes', () => {
    const records = [record({ id: 'a', odometerKm: 4000, performedOn: '2026-03-01' }), record({ id: 'b', odometerKm: 5000 }), record({ id: 'c', planId: 'otro', odometerKm: 9000, performedOn: '2026-11-01' })];
    const s = planStatus(plan(), records, moto(5500), TODAY);
    assert.equal(s.baseKm, 5000);
    assert.equal(s.baseRecordId, 'b');
    assert.equal(s.dueKm, 8000);
  });

  it('pasa a próximo dentro del margen de aviso y a vencido al llegar', () => {
    const r = [record()];
    assert.equal(planStatus(plan(), r, moto(7700), TODAY).state, 'ok');
    assert.equal(planStatus(plan(), r, moto(7800), TODAY).state, 'upcoming');
    assert.equal(planStatus(plan(), r, moto(7999.9), TODAY).state, 'upcoming');
    const due = planStatus(plan(), r, moto(8000), TODAY);
    assert.equal(due.state, 'overdue');
    assert.equal(due.reason, 'km');
    assert.equal(planStatus(plan(), r, moto(8400), TODAY).remainingKm, -400);
  });

  it('por días: cuenta desde el registro y avisa con margen', () => {
    const p = plan({ everyKm: null, everyDays: 180 });
    const r = [record({ performedOn: '2026-06-20' })];
    const s = planStatus(p, r, moto(5100), '2026-12-10');
    assert.equal(s.dueOn, '2026-12-17');
    assert.equal(s.remainingDays, 7);
    assert.equal(s.state, 'upcoming');
    assert.equal(s.reason, 'days');
    assert.equal(planStatus(p, r, moto(5100), '2026-12-17').state, 'overdue');
    assert.equal(planStatus(p, r, moto(5100), '2026-11-01').state, 'ok');
  });

  it('fecha fija', () => {
    const p = plan({ everyKm: null, dueOn: '2026-12-20' });
    const s = planStatus(p, [], moto(1000), TODAY);
    assert.equal(s.reason, 'date');
    assert.equal(s.remainingDays, 10);
    assert.equal(s.state, 'upcoming');
    assert.equal(planStatus(p, [], moto(1000), '2026-12-21').state, 'overdue');
  });

  it('combinado: vale lo que ocurra primero', () => {
    const p = plan({ everyKm: 3000, everyDays: 90 });
    const r = [record({ performedOn: '2026-09-01', odometerKm: 5000 })];
    // Pocos km recorridos, pero los 90 días ya pasaron (1 sep + 90 = 30 nov).
    const s = planStatus(p, r, moto(5200), TODAY);
    assert.equal(s.state, 'overdue');
    assert.equal(s.reason, 'days');
    // Pocos días, pero los km se pasaron.
    const q = planStatus(p, [record({ performedOn: '2026-12-01', odometerKm: 5000 })], moto(8100), TODAY);
    assert.equal(q.state, 'overdue');
    assert.equal(q.reason, 'km');
  });

  it('un plan inactivo no avisa', () => {
    const s = planStatus(plan({ active: false }), [], moto(99999), TODAY);
    assert.equal(s.state, 'inactive');
    assert.equal(s.reason, null);
  });

  it('sin fecha de adquisición usa la de creación del plan', () => {
    const p = plan({ everyKm: null, everyDays: 30, createdOn: '2026-11-20' });
    const s = planStatus(p, [], moto(1000, { acquiredOn: null }), TODAY);
    assert.equal(s.baseOn, '2026-11-20');
    assert.equal(s.dueOn, '2026-12-20');
  });

  it('redondea los kilómetros a un decimal', () => {
    const s = planStatus(plan({ everyKm: 1000.25 }), [], moto(1000.1), TODAY);
    assert.equal(s.dueKm, 2000.3);
    assert.equal(s.remainingKm, 1000.2);
  });
});
