import { z } from 'zod';

export const CATEGORIES = ['engine', 'brakes', 'transmission', 'tires', 'electrical', 'suspension', 'body', 'other'] as const;
export const CONSUMABLES = [
  'oil', 'oil_filter', 'air_filter', 'spark_plug', 'chain', 'brake_pads', 'brake_fluid', 'coolant', 'tire', 'battery', 'other',
] as const;
export const RECORD_KINDS = ['initial', 'routine', 'consumable_change', 'repair'] as const;

const required = (max: number) => z.string().trim().min(1).max(max);
// Texto opcional: vacío = "sin dato" (null).
const optionalText = (max: number) =>
  z.string().trim().max(max).transform((value) => (value === '' ? null : value)).nullable();

const planFields = {
  motorcycleId: z.uuid(),
  name: required(120),
  description: optionalText(1000),
  category: z.enum(CATEGORIES),
  consumableType: z.enum(CONSUMABLES).nullable(),
  everyKm: z.number().positive().max(999_999).nullable(),
  everyDays: z.number().int().positive().max(36_500).nullable(),
  dueOn: z.iso.date().nullable(),
  warnKm: z.number().min(0).max(99_999),
  warnDays: z.number().int().min(0).max(3_650),
  active: z.boolean(),
};

const recordFields = {
  motorcycleId: z.uuid(),
  planId: z.uuid().nullable(),
  kind: z.enum(RECORD_KINDS),
  performedOn: z.iso.date(),
  odometerKm: z.number().min(0).max(9_999_999),
  cost: z.number().min(0).max(99_999_999).nullable(),
  problem: optionalText(2000),
  workDone: optionalText(2000),
  notes: optionalText(2000),
};

const partFields = {
  recordId: z.uuid(),
  kind: z.enum(['consumable', 'part']),
  brand: optionalText(80),
  name: required(120),
  viscosity: optionalText(20),
  oilType: z.enum(['mineral', 'semi_synthetic', 'synthetic']).nullable(),
  quantity: z.number().positive().max(99_999).nullable(),
  unit: z.enum(['l', 'ml', 'unit']).nullable(),
  cost: z.number().min(0).max(99_999_999).nullable(),
};

const optional = <T extends Record<string, z.ZodType>>(shape: T) =>
  Object.fromEntries(Object.entries(shape).map(([key, schema]) => [key, schema.optional()])) as {
    [K in keyof T]: z.ZodOptional<T[K]>;
  };

const hasRule = (value: { everyKm?: number | null; everyDays?: number | null; dueOn?: string | null }) =>
  value.everyKm != null || value.everyDays != null || value.dueOn != null;
const RULE_MESSAGE = 'El plan necesita al menos una regla: cada N km, cada N días o una fecha.';

export const createPlanSchema = z
  .strictObject({ ...optional(planFields), motorcycleId: planFields.motorcycleId, name: planFields.name })
  .refine(hasRule, { message: RULE_MESSAGE, path: ['everyKm'] });
export const patchPlanSchema = z.strictObject(optional(planFields));

export const createRecordSchema = z.strictObject({
  ...optional(recordFields),
  motorcycleId: recordFields.motorcycleId,
  performedOn: recordFields.performedOn,
  odometerKm: recordFields.odometerKm,
});
export const patchRecordSchema = z.strictObject(optional(recordFields));

export const createPartSchema = z.strictObject({
  ...optional(partFields),
  recordId: partFields.recordId,
  name: partFields.name,
});
export const patchPartSchema = z.strictObject(optional(partFields));

// --- Cuerpos de la API REST (la web) ---

const { motorcycleId: _m1, ...planBody } = planFields;
const { motorcycleId: _m2, ...recordBody } = recordFields;
const { recordId: _r, ...partBody } = partFields;

export const planBodySchema = z
  .strictObject({ ...optional(planBody), name: planBody.name })
  .refine(hasRule, { message: RULE_MESSAGE, path: ['everyKm'] });
export const planPatchBodySchema = z.strictObject(optional(planBody));

const partInRecord = z.strictObject({ ...optional(partBody), id: z.uuid().optional(), name: partBody.name });

export const recordBodySchema = z.strictObject({
  ...optional(recordBody),
  performedOn: recordBody.performedOn,
  odometerKm: recordBody.odometerKm,
  parts: z.array(partInRecord).max(30).optional(),
});
export const recordPatchBodySchema = z.strictObject({
  ...optional(recordBody),
  // Si viene, es la lista completa: las piezas que falten se borran, las que traen id se editan y las demás se crean.
  parts: z.array(partInRecord).max(30).optional(),
});

export const statusQuerySchema = z.object({ today: z.iso.date().optional() });
