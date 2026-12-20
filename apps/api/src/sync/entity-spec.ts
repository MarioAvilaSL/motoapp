import type { z } from 'zod';
import type { Queryable } from '../database.service.js';

export type EntityName = 'motorcycle' | 'plan' | 'record' | 'part';

export interface Ctx {
  db: Queryable;
  userId: string;
  /** Siguiente número de cambio del usuario (bloquea su fila). */
  nextSeq(): Promise<number>;
}

/** Lo que un tipo de dato necesita para sincronizarse: tabla, campos, validación y reglas propias. */
export interface EntitySpec {
  entity: EntityName;
  table: string;
  /** Lista de columnas para devolver el registro con los nombres de la API. */
  select: string;
  /** Campo de la API → columna. */
  columns: Record<string, string>;
  create: z.ZodType<Record<string, unknown>>;
  patch: z.ZodType<Record<string, unknown>>;
  /** Registros de los que depende: deben existir, ser del usuario y no estar borrados. */
  parents: { field: string; table: string }[];
  /** Campos que no pueden cambiar después de crear el registro. */
  immutable: string[];
  prepareCreate?(data: Record<string, unknown>): Record<string, unknown>;
  prepareUpdate?(row: Record<string, unknown>, incoming: Record<string, unknown>): Record<string, unknown>;
  /** Reglas entre campos o con otras tablas. Devuelve un mensaje si se incumple. */
  validate?(ctx: Ctx, data: Record<string, unknown>): Promise<{ code: string; message: string } | null>;
  afterWrite?(ctx: Ctx, record: Record<string, unknown>): Promise<void>;
  /** Restricción de la base de datos → motivo del rechazo. */
  constraintErrors: Record<string, { code: string; message: string }>;
}

/** `id, <col> AS "campo", …, version, createdAt, updatedAt` */
export function buildSelect(columns: Record<string, string>): string {
  const fields = Object.entries(columns).map(([field, column]) => `${column} AS "${field}"`);
  return ['id', ...fields, 'version', 'created_at AS "createdAt"', 'updated_at AS "updatedAt"'].join(', ');
}
