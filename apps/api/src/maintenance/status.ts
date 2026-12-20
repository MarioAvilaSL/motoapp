/**
 * Estado de los planes de mantenimiento: al día, próximo, vencido. Se calcula, no se guarda: así un cambio de
 * kilometraje, de fecha o un registro nuevo lo actualiza sin trabajo extra. Funciones puras, sin base de datos.
 */

export type PlanState = 'ok' | 'upcoming' | 'overdue' | 'inactive';

export interface PlanInput {
  id: string;
  everyKm: number | null;
  everyDays: number | null;
  dueOn: string | null;
  warnKm: number;
  warnDays: number;
  active: boolean;
  /** Fecha (AAAA-MM-DD) de creación del plan: referencia si la moto no tiene fecha de adquisición. */
  createdOn: string;
}

export interface RecordInput {
  id: string;
  planId: string | null;
  performedOn: string;
  odometerKm: number;
}

export interface MotoInput {
  initialKm: number;
  currentKm: number;
  acquiredOn: string | null;
}

export interface PlanStatus {
  planId: string;
  state: PlanState;
  /** Qué regla decide el estado: kilometraje, intervalo de días o fecha fija. */
  reason: 'km' | 'days' | 'date' | null;
  /** Desde dónde se cuenta: el último registro del plan, o la moto cuando no hay ninguno. */
  baseKm: number;
  baseOn: string;
  baseRecordId: string | null;
  dueKm: number | null;
  dueOn: string | null;
  remainingKm: number | null;
  remainingDays: number | null;
}

const DAY = 86_400_000;
const toTime = (date: string) => Date.parse(`${date}T00:00:00Z`);
const toDate = (time: number) => new Date(time).toISOString().slice(0, 10);
const round1 = (n: number) => Math.round(n * 10) / 10;

const RANK: Record<Exclude<PlanState, 'inactive'>, number> = { ok: 0, upcoming: 1, overdue: 2 };

function stateOf(remaining: number, warn: number): Exclude<PlanState, 'inactive'> {
  if (remaining <= 0) return 'overdue';
  if (remaining <= warn) return 'upcoming';
  return 'ok';
}

export function planStatus(plan: PlanInput, records: RecordInput[], moto: MotoInput, today: string): PlanStatus {
  // El último registro del plan fija el punto de partida (más reciente por fecha y, si empatan, por kilometraje).
  const last = records
    .filter((r) => r.planId === plan.id)
    .sort((a, b) => b.performedOn.localeCompare(a.performedOn) || b.odometerKm - a.odometerKm)[0];
  const baseKm = last ? last.odometerKm : moto.initialKm;
  const baseOn = last ? last.performedOn : (moto.acquiredOn ?? plan.createdOn);

  const dueKm = plan.everyKm != null ? round1(baseKm + plan.everyKm) : null;
  const dueByDays = plan.everyDays != null ? toDate(toTime(baseOn) + plan.everyDays * DAY) : null;
  const remainingKm = dueKm != null ? round1(dueKm - moto.currentKm) : null;
  const daysTo = (date: string) => Math.round((toTime(date) - toTime(today)) / DAY);

  // Cada regla da su propio estado; vale la peor ("lo que ocurra primero").
  const candidates: { reason: 'km' | 'days' | 'date'; state: Exclude<PlanState, 'inactive'>; remaining: number }[] = [];
  if (remainingKm != null) candidates.push({ reason: 'km', state: stateOf(remainingKm, plan.warnKm), remaining: remainingKm });
  if (dueByDays != null) {
    const remaining = daysTo(dueByDays);
    candidates.push({ reason: 'days', state: stateOf(remaining, plan.warnDays), remaining });
  }
  if (plan.dueOn != null) {
    const remaining = daysTo(plan.dueOn);
    candidates.push({ reason: 'date', state: stateOf(remaining, plan.warnDays), remaining });
  }

  // La fecha que se muestra es la más cercana entre el intervalo de días y la fecha fija.
  const dueDates = [dueByDays, plan.dueOn].filter((d): d is string => d != null).sort();
  const dueOn = dueDates[0] ?? null;

  let state: PlanState = 'ok';
  let reason: PlanStatus['reason'] = null;
  if (!plan.active) {
    state = 'inactive';
  } else {
    for (const c of candidates) {
      if (reason === null || RANK[c.state] > RANK[state as Exclude<PlanState, 'inactive'>]) {
        state = c.state;
        reason = c.reason;
      }
    }
  }

  return {
    planId: plan.id,
    state,
    reason: state === 'inactive' ? null : reason,
    baseKm,
    baseOn,
    baseRecordId: last?.id ?? null,
    dueKm,
    dueOn,
    remainingKm,
    remainingDays: dueOn != null ? daysTo(dueOn) : null,
  };
}
