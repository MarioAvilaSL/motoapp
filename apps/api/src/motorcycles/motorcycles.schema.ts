import { z } from 'zod';

const required = (max: number) => z.string().trim().min(1).max(max);
// Texto opcional: un campo vacío equivale a "sin dato" (null).
const optionalText = (max: number) =>
  z.string().trim().max(max).transform((value) => (value === '' ? null : value)).nullable();

const fields = {
  name: required(80),
  vehicleType: z.enum(['motorcycle', 'car']),
  brand: required(60),
  model: required(60),
  year: z.number().int().min(1885).max(2100).nullable(),
  engineCc: z.number().int().min(1).max(10000).nullable(),
  plate: z.string().trim().toUpperCase().max(20).transform((value) => (value === '' ? null : value)).nullable(),
  acquiredOn: z.iso.date().nullable(),
  initialKm: z.number().min(0).max(9_999_999),
  currentKm: z.number().min(0).max(9_999_999),
  recommendedOil: optionalText(80),
  oilCapacityL: z.number().positive().max(99).nullable(),
  notes: optionalText(2000),
};

const optionalFields = {
  name: fields.name.optional(),
  vehicleType: fields.vehicleType.optional(),
  brand: fields.brand.optional(),
  model: fields.model.optional(),
  year: fields.year.optional(),
  engineCc: fields.engineCc.optional(),
  plate: fields.plate.optional(),
  acquiredOn: fields.acquiredOn.optional(),
  initialKm: fields.initialKm.optional(),
  currentKm: fields.currentKm.optional(),
  recommendedOil: fields.recommendedOil.optional(),
  oilCapacityL: fields.oilCapacityL.optional(),
  notes: fields.notes.optional(),
};

export const createMotorcycleSchema = z.strictObject({
  ...optionalFields,
  name: fields.name,
  brand: fields.brand,
  model: fields.model,
});

/** Campos que una operación de sincronización puede traer (todos opcionales; el servidor valida lo que falte). */
export const syncChangesSchema = z.strictObject({ ...optionalFields });

export const updateMotorcycleSchema = z
  .strictObject({ ...optionalFields, version: z.number().int().min(1) })
  .refine((value) => Object.keys(value).some((key) => key !== 'version'), {
    message: 'No hay ningún campo que cambiar',
  });

export type CreateMotorcycle = z.output<typeof createMotorcycleSchema>;
export type UpdateMotorcycle = z.output<typeof updateMotorcycleSchema>;
