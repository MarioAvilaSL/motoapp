import { parseNumber } from './motorcycleForm';
import type { MaintenanceRecord, Part, PartPayload, Plan, PlanPayload, RecordPayload } from './api/maintenance';

const text = (v: string | number | null | undefined) => (v === null || v === undefined ? '' : String(v));
const blank = (v: string) => v.trim() === '';
const orNull = (v: string) => (blank(v) ? null : v.trim());

/* ───────── Plan ───────── */

export interface PlanForm {
  name: string; description: string; category: string; consumableType: string;
  everyKm: string; everyDays: string; dueOn: string; warnKm: string; warnDays: string; active: boolean;
}
export type PlanErrors = Partial<Record<keyof PlanForm, string>>;

export const emptyPlanForm: PlanForm = {
  name: '', description: '', category: 'engine', consumableType: '',
  everyKm: '', everyDays: '', dueOn: '', warnKm: '200', warnDays: '15', active: true,
};

export function fromPlan(plan: Plan): PlanForm {
  return {
    name: plan.name, description: text(plan.description), category: plan.category, consumableType: text(plan.consumableType),
    everyKm: text(plan.everyKm), everyDays: text(plan.everyDays), dueOn: text(plan.dueOn),
    warnKm: text(plan.warnKm), warnDays: text(plan.warnDays), active: plan.active,
  };
}

export function validatePlan(form: PlanForm): PlanErrors {
  const errors: PlanErrors = {};
  if (blank(form.name)) errors.name = 'El nombre es obligatorio';
  else if (form.name.trim().length > 120) errors.name = 'Máximo 120 caracteres';
  const num = (key: 'everyKm' | 'everyDays' | 'warnKm' | 'warnDays', test: (n: number) => boolean, msg: string) => {
    const n = parseNumber(form[key]);
    if (n !== null && (Number.isNaN(n) || !test(n))) errors[key] = msg;
  };
  num('everyKm', (n) => n > 0 && n <= 999_999, 'Entre 1 y 999 999 km');
  num('everyDays', (n) => Number.isInteger(n) && n > 0 && n <= 36_500, 'Número entero de días, mínimo 1');
  num('warnKm', (n) => n >= 0 && n <= 99_999, 'Entre 0 y 99 999 km');
  num('warnDays', (n) => Number.isInteger(n) && n >= 0 && n <= 3_650, 'Número entero de días, 0 o más');
  if (blank(form.warnKm)) errors.warnKm = 'Indica con cuántos km avisar (0 para no avisar antes)';
  if (blank(form.warnDays)) errors.warnDays = 'Indica con cuántos días avisar (0 para no avisar antes)';
  if (blank(form.everyKm) && blank(form.everyDays) && blank(form.dueOn)) {
    errors.everyKm = 'Define al menos una regla: cada N km, cada N días o una fecha';
  }
  if (form.description.trim().length > 1000) errors.description = 'Máximo 1000 caracteres';
  return errors;
}

export function toPlanPayload(form: PlanForm): PlanPayload {
  return {
    name: form.name.trim(), description: orNull(form.description), category: form.category,
    consumableType: orNull(form.consumableType),
    everyKm: parseNumber(form.everyKm), everyDays: parseNumber(form.everyDays), dueOn: orNull(form.dueOn),
    warnKm: parseNumber(form.warnKm) ?? 200, warnDays: parseNumber(form.warnDays) ?? 15, active: form.active,
  };
}

/* ───────── Registro con piezas ───────── */

export interface PartForm {
  id?: string; kind: 'consumable' | 'part'; brand: string; name: string; viscosity: string; oilType: string;
  quantity: string; unit: string; cost: string;
}
export interface RecordForm {
  planId: string; kind: MaintenanceRecord['kind']; performedOn: string; odometerKm: string; cost: string;
  problem: string; workDone: string; notes: string; parts: PartForm[];
}
export type RecordErrors = Partial<Record<Exclude<keyof RecordForm, 'parts'>, string>> & { parts?: Record<number, string> };

export const emptyPart = (): PartForm => ({
  kind: 'consumable', brand: '', name: '', viscosity: '', oilType: '', quantity: '', unit: '', cost: '',
});

export const emptyRecordForm = (today: string, odometerKm = ''): RecordForm => ({
  planId: '', kind: 'routine', performedOn: today, odometerKm, cost: '', problem: '', workDone: '', notes: '', parts: [],
});

const fromPart = (p: Part): PartForm => ({
  id: p.id, kind: p.kind, brand: text(p.brand), name: p.name, viscosity: text(p.viscosity), oilType: text(p.oilType),
  quantity: text(p.quantity), unit: text(p.unit), cost: text(p.cost),
});

export function fromRecord(r: MaintenanceRecord): RecordForm {
  return {
    planId: text(r.planId), kind: r.kind, performedOn: r.performedOn, odometerKm: text(r.odometerKm), cost: text(r.cost),
    problem: text(r.problem), workDone: text(r.workDone), notes: text(r.notes), parts: r.parts.map(fromPart),
  };
}

export function validateRecord(form: RecordForm): RecordErrors {
  const errors: RecordErrors = {};
  if (!/^\d{4}-\d{2}-\d{2}$/.test(form.performedOn)) errors.performedOn = 'Indica la fecha';
  const km = parseNumber(form.odometerKm);
  if (km === null) errors.odometerKm = 'Indica el kilometraje al que se hizo';
  else if (Number.isNaN(km) || km < 0 || km > 9_999_999) errors.odometerKm = 'Kilometraje entre 0 y 9 999 999';
  const cost = parseNumber(form.cost);
  if (cost !== null && (Number.isNaN(cost) || cost < 0)) errors.cost = 'El costo no puede ser negativo';
  for (const key of ['problem', 'workDone', 'notes'] as const) {
    if (form[key].trim().length > 2000) errors[key] = 'Máximo 2000 caracteres';
  }
  const parts: Record<number, string> = {};
  form.parts.forEach((p, i) => {
    if (blank(p.name)) parts[i] = 'Cada pieza necesita nombre';
    else {
      const q = parseNumber(p.quantity);
      const c = parseNumber(p.cost);
      if (q !== null && (Number.isNaN(q) || q <= 0)) parts[i] = 'La cantidad debe ser mayor que 0';
      else if (c !== null && (Number.isNaN(c) || c < 0)) parts[i] = 'El costo no puede ser negativo';
    }
  });
  if (Object.keys(parts).length > 0) errors.parts = parts;
  return errors;
}

export function toRecordPayload(form: RecordForm): RecordPayload {
  return {
    planId: orNull(form.planId), kind: form.kind, performedOn: form.performedOn,
    odometerKm: parseNumber(form.odometerKm) ?? 0, cost: parseNumber(form.cost),
    problem: orNull(form.problem), workDone: orNull(form.workDone), notes: orNull(form.notes),
    parts: form.parts.map((p): PartPayload => ({
      ...(p.id ? { id: p.id } : {}),
      kind: p.kind, brand: orNull(p.brand), name: p.name.trim(), viscosity: orNull(p.viscosity),
      oilType: (orNull(p.oilType) as PartPayload['oilType']), quantity: parseNumber(p.quantity),
      unit: (orNull(p.unit) as PartPayload['unit']), cost: parseNumber(p.cost),
    })),
  };
}

/* ───────── Presentación del estado de un plan ───────── */

const nf = new Intl.NumberFormat('es-EC', { maximumFractionDigits: 1 });
const plural = (n: number, one: string, many: string) => `${nf.format(n)} ${Math.abs(n) === 1 ? one : many}`;

/** Frase corta: "faltan 340 km", "vencido hace 5 días", "vence hoy". */
export function describeRemaining(status: { state: string; reason: string | null; remainingKm: number | null; remainingDays: number | null }): string {
  if (status.state === 'inactive') return 'Plan pausado';
  if (status.reason === 'km' && status.remainingKm !== null) {
    const km = status.remainingKm;
    return km > 0 ? `Faltan ${plural(km, 'km', 'km')}` : km === 0 ? 'Toca ahora (km)' : `Pasado por ${plural(-km, 'km', 'km')}`;
  }
  if (status.remainingDays !== null) {
    const d = status.remainingDays;
    return d > 0 ? `Faltan ${plural(d, 'día', 'días')}` : d === 0 ? 'Vence hoy' : `Vencido hace ${plural(-d, 'día', 'días')}`;
  }
  return 'Sin datos';
}
