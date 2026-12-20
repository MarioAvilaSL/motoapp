import { COLUMNS, SELECT } from '../motorcycles/motorcycles.service.js';
import { createMotorcycleSchema, syncChangesSchema } from '../motorcycles/motorcycles.schema.js';
import {
  createPartSchema, createPlanSchema, createRecordSchema, patchPartSchema, patchPlanSchema, patchRecordSchema,
} from '../maintenance/maintenance.schema.js';
import { buildSelect, type EntityName, type EntitySpec } from './entity-spec.js';

const motorcycle: EntitySpec = {
  entity: 'motorcycle',
  table: 'motorcycles',
  select: SELECT,
  columns: COLUMNS,
  create: createMotorcycleSchema,
  patch: syncChangesSchema,
  parents: [],
  immutable: [],
  // El kilometraje actual nunca baja y nunca queda por debajo del inicial.
  prepareCreate: (data) => ({ ...data, currentKm: Math.max((data.currentKm as number) ?? 0, (data.initialKm as number) ?? 0) }),
  prepareUpdate: (row, incoming) => {
    const initial = (incoming.initialKm as number | undefined) ?? (row.initial_km as number);
    const current = Math.max(row.current_km as number, (incoming.currentKm as number | undefined) ?? 0, initial);
    return { ...incoming, currentKm: current };
  },
  constraintErrors: {
    motorcycles_plate_key: { code: 'plate_in_use', message: 'Ya tienes otra motocicleta con esa placa.' },
  },
};

const planColumns = {
  motorcycleId: 'motorcycle_id',
  name: 'name',
  description: 'description',
  category: 'category',
  consumableType: 'consumable_type',
  everyKm: 'every_km',
  everyDays: 'every_days',
  dueOn: 'due_on',
  warnKm: 'warn_km',
  warnDays: 'warn_days',
  active: 'active',
};

const plan: EntitySpec = {
  entity: 'plan',
  table: 'maintenance_plans',
  select: buildSelect(planColumns),
  columns: planColumns,
  create: createPlanSchema,
  patch: patchPlanSchema,
  parents: [{ field: 'motorcycleId', table: 'motorcycles' }],
  immutable: ['motorcycleId'],
  constraintErrors: {
    maintenance_plans_has_rule: {
      code: 'validation_error',
      message: 'El plan necesita al menos una regla: cada N km, cada N días o una fecha.',
    },
  },
};

const recordColumns = {
  motorcycleId: 'motorcycle_id',
  planId: 'plan_id',
  kind: 'kind',
  performedOn: 'performed_on',
  odometerKm: 'odometer_km',
  cost: 'cost',
  problem: 'problem',
  workDone: 'work_done',
  notes: 'notes',
};

const record: EntitySpec = {
  entity: 'record',
  table: 'maintenance_records',
  select: buildSelect(recordColumns),
  columns: recordColumns,
  create: createRecordSchema,
  patch: patchRecordSchema,
  parents: [{ field: 'motorcycleId', table: 'motorcycles' }],
  immutable: ['motorcycleId'],
  // El plan, si se indica, debe ser de la misma moto.
  validate: async ({ db, userId }, data) => {
    if (!data.planId) return null;
    const { rows } = await db.query<{ motorcycle_id: string }>(
      'SELECT motorcycle_id FROM maintenance_plans WHERE id = $1 AND user_id = $2 AND deleted_at IS NULL',
      [data.planId, userId],
    );
    if (!rows[0]) return { code: 'parent_missing', message: 'El plan indicado no existe.' };
    if (data.motorcycleId && rows[0].motorcycle_id !== data.motorcycleId) {
      return { code: 'validation_error', message: 'El plan pertenece a otra motocicleta.' };
    }
    return null;
  },
  // Un mantenimiento con más kilómetros que el odómetro lo sube (nunca lo baja).
  afterWrite: async ({ db, userId, nextSeq }, saved) => {
    const { rows } = await db.query<{ id: string }>(
      `SELECT id FROM motorcycles WHERE id = $1 AND user_id = $2 AND deleted_at IS NULL AND current_km < $3 FOR UPDATE`,
      [saved.motorcycleId, userId, saved.odometerKm],
    );
    if (!rows[0]) return;
    const seq = await nextSeq();
    await db.query(
      'UPDATE motorcycles SET current_km = $1, version = version + 1, server_seq = $2, updated_at = now() WHERE id = $3',
      [saved.odometerKm, seq, saved.motorcycleId],
    );
  },
  constraintErrors: {},
};

const partColumns = {
  recordId: 'record_id',
  kind: 'kind',
  brand: 'brand',
  name: 'name',
  viscosity: 'viscosity',
  oilType: 'oil_type',
  quantity: 'quantity',
  unit: 'unit',
  cost: 'cost',
};

const part: EntitySpec = {
  entity: 'part',
  table: 'record_parts',
  select: buildSelect(partColumns),
  columns: partColumns,
  create: createPartSchema,
  patch: patchPartSchema,
  parents: [{ field: 'recordId', table: 'maintenance_records' }],
  immutable: ['recordId'],
  constraintErrors: {},
};

export const SPECS: Record<EntityName, EntitySpec> = { motorcycle, plan, record, part };
export const SPEC_LIST: EntitySpec[] = Object.values(SPECS);
