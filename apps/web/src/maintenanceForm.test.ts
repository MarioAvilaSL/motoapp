import { describe, expect, it } from 'vitest';
import {
  describeRemaining, emptyPart, emptyPlanForm, emptyRecordForm, toPlanPayload, toRecordPayload, validatePlan, validateRecord,
} from './maintenanceForm';
import { localToday } from './api/maintenance';

describe('formulario de plan', () => {
  it('exige nombre y al menos una regla', () => {
    const errors = validatePlan(emptyPlanForm);
    expect(errors.name).toBeDefined();
    expect(errors.everyKm).toMatch(/al menos una regla/);
  });
  it('acepta una sola regla y acepta coma decimal', () => {
    const form = { ...emptyPlanForm, name: 'Aceite', everyKm: '3000', warnKm: '150,5' };
    expect(validatePlan(form)).toEqual({});
    expect(toPlanPayload(form)).toMatchObject({ name: 'Aceite', everyKm: 3000, everyDays: null, dueOn: null, warnKm: 150.5 });
  });
  it('rechaza días con decimales y valores negativos', () => {
    const errors = validatePlan({ ...emptyPlanForm, name: 'x', everyDays: '1.5', warnKm: '-1' });
    expect(errors.everyDays).toBeDefined();
    expect(errors.warnKm).toBeDefined();
  });
});

describe('formulario de registro', () => {
  const base = emptyRecordForm('2026-12-10', '2500');
  it('es válido con fecha y kilometraje', () => expect(validateRecord(base)).toEqual({}));
  it('pide fecha y kilometraje', () => {
    const errors = validateRecord({ ...base, performedOn: '', odometerKm: '' });
    expect(errors.performedOn).toBeDefined();
    expect(errors.odometerKm).toBeDefined();
  });
  it('señala la pieza con problemas por su posición', () => {
    const errors = validateRecord({ ...base, parts: [{ ...emptyPart(), name: 'Aceite' }, { ...emptyPart(), name: '' }] });
    expect(errors.parts).toEqual({ 1: 'Cada pieza necesita nombre' });
  });
  it('arma el envío: vacíos a null, ids de piezas conservados', () => {
    const payload = toRecordPayload({
      ...base, cost: '25,5', workDone: ' Cambio ',
      parts: [{ ...emptyPart(), id: 'abc', name: ' Aceite ', quantity: '1,9', unit: 'l', oilType: 'synthetic' }, { ...emptyPart(), name: 'Filtro', kind: 'part' }],
    });
    expect(payload).toMatchObject({ planId: null, cost: 25.5, workDone: 'Cambio', problem: null, odometerKm: 2500 });
    expect(payload.parts?.[0]).toMatchObject({ id: 'abc', name: 'Aceite', quantity: 1.9, unit: 'l', oilType: 'synthetic', brand: null });
    expect(payload.parts?.[1]).not.toHaveProperty('id');
  });
});

describe('texto del estado', () => {
  const s = (o: object) => describeRemaining({ state: 'ok', reason: 'km', remainingKm: null, remainingDays: null, ...o });
  it('km', () => {
    expect(s({ remainingKm: 340 })).toBe('Faltan 340 km');
    expect(s({ remainingKm: -20 })).toBe('Pasado por 20 km');
  });
  it('días', () => {
    expect(s({ reason: 'days', remainingDays: 1 })).toBe('Faltan 1 día');
    expect(s({ reason: 'date', remainingDays: 0 })).toBe('Vence hoy');
    expect(s({ reason: 'days', remainingDays: -5 })).toBe('Vencido hace 5 días');
  });
  it('pausado', () => expect(s({ state: 'inactive', reason: null })).toBe('Plan pausado'));
});

describe('fecha local', () => {
  it('usa la fecha del reloj local, no la UTC', () => {
    expect(localToday(new Date(2026, 11, 10, 23, 30))).toBe('2026-12-10');
    expect(localToday(new Date(2026, 0, 5, 0, 5))).toBe('2026-01-05');
  });
});
