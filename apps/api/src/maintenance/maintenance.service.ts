import { randomUUID } from 'node:crypto';
import { BadRequestException, Injectable, NotFoundException } from '@nestjs/common';
import { DatabaseService } from '../database.service.js';
import { OpRejected, SyncService, type OpResult } from '../sync/sync.service.js';
import type { PushOp } from '../sync/sync.schema.js';
import { SPECS } from '../sync/specs.js';
import { planStatus, type PlanStatus } from './status.js';

type Fields = Record<string, unknown>;
type PartBody = Fields & { id?: string };

const notFound = (what: string) => new NotFoundException({ code: 'not_found', message: `${what} no encontrado.` });

function fail(result: OpResult): never {
  if (result.code === 'parent_missing' || result.code === 'id_in_use') throw notFound('Elemento');
  throw new BadRequestException({
    code: result.code ?? 'validation_error',
    message: result.message ?? 'Datos inválidos',
    ...(result.errors ? { errors: result.errors } : {}),
  });
}

const op = (entity: PushOp['entity'], id: string, changes: Fields): PushOp => ({
  entity,
  kind: 'upsert',
  id,
  baseVersion: 0,
  changes,
});

@Injectable()
export class MaintenanceService {
  constructor(
    private readonly database: DatabaseService,
    private readonly sync: SyncService,
  ) {}

  /** Planes con su estado, historial con piezas y lo necesario para pintar la pantalla de una moto. */
  async overview(userId: string, motorcycleId: string, today: string) {
    const moto = await this.database.query<{ initial_km: number; current_km: number; acquired_on: string | null }>(
      'SELECT initial_km, current_km, acquired_on FROM motorcycles WHERE id = $1 AND user_id = $2 AND deleted_at IS NULL',
      [motorcycleId, userId],
    );
    if (!moto.rows[0]) throw notFound('Motocicleta');

    const plans = await this.database.query<Fields & { id: string; createdAt: Date }>(
      `SELECT ${SPECS.plan.select} FROM maintenance_plans
       WHERE motorcycle_id = $1 AND user_id = $2 AND deleted_at IS NULL ORDER BY name`,
      [motorcycleId, userId],
    );
    const records = await this.records(userId, motorcycleId);

    const input = { initialKm: moto.rows[0].initial_km, currentKm: moto.rows[0].current_km, acquiredOn: moto.rows[0].acquired_on };
    const status: PlanStatus[] = plans.rows.map((plan) =>
      planStatus(
        {
          id: plan.id,
          everyKm: plan.everyKm as number | null,
          everyDays: plan.everyDays as number | null,
          dueOn: plan.dueOn as string | null,
          warnKm: plan.warnKm as number,
          warnDays: plan.warnDays as number,
          active: plan.active as boolean,
          createdOn: new Date(plan.createdAt).toISOString().slice(0, 10),
        },
        records.map((r) => ({
          id: r.id as string,
          planId: r.planId as string | null,
          performedOn: r.performedOn as string,
          odometerKm: r.odometerKm as number,
        })),
        input,
        today,
      ),
    );
    return { today, plans: plans.rows, records, status };
  }

  async createPlan(userId: string, motorcycleId: string, body: Fields) {
    const id = randomUUID();
    const [result] = await this.run(userId, [op('plan', id, { ...body, motorcycleId })]);
    return result.record;
  }

  async updatePlan(userId: string, id: string, body: Fields) {
    await this.mustExist(userId, 'maintenance_plans', id, 'Plan');
    const [result] = await this.run(userId, [op('plan', id, body)]);
    return result.record;
  }

  async deletePlan(userId: string, id: string) {
    await this.mustExist(userId, 'maintenance_plans', id, 'Plan');
    await this.run(userId, [{ entity: 'plan', kind: 'delete', id, baseVersion: 0 }]);
  }

  async createRecord(userId: string, motorcycleId: string, body: Fields & { parts?: PartBody[] }) {
    const { parts = [], ...fields } = body;
    const id = randomUUID();
    const ops = [
      op('record', id, { ...fields, motorcycleId }),
      ...parts.map(({ id: partId, ...rest }) => op('part', partId ?? randomUUID(), { ...rest, recordId: id })),
    ];
    await this.run(userId, ops);
    return this.record(userId, id);
  }

  async updateRecord(userId: string, id: string, body: Fields & { parts?: PartBody[] }) {
    await this.mustExist(userId, 'maintenance_records', id, 'Registro');
    const { parts, ...fields } = body;
    const ops: PushOp[] = [];
    if (Object.keys(fields).length > 0) ops.push(op('record', id, fields));

    if (parts) {
      const existing = await this.database.query<{ id: string }>(
        'SELECT id FROM record_parts WHERE record_id = $1 AND user_id = $2 AND deleted_at IS NULL',
        [id, userId],
      );
      const known = new Set(existing.rows.map((r) => r.id));
      const kept = new Set<string>();
      for (const { id: partId, ...rest } of parts) {
        if (partId === undefined) {
          ops.push(op('part', randomUUID(), { ...rest, recordId: id }));
        } else if (known.has(partId)) {
          kept.add(partId);
          ops.push(op('part', partId, rest));
        } else {
          throw new BadRequestException({
            code: 'validation_error',
            message: 'Datos inválidos',
            errors: [{ field: 'parts', message: 'Una de las piezas no pertenece a este registro.' }],
          });
        }
      }
      for (const partId of known) {
        if (!kept.has(partId)) ops.push({ entity: 'part', kind: 'delete', id: partId, baseVersion: 0 });
      }
    }

    if (ops.length === 0) {
      throw new BadRequestException({ code: 'validation_error', message: 'No hay ningún campo que cambiar' });
    }
    await this.run(userId, ops);
    return this.record(userId, id);
  }

  async deleteRecord(userId: string, id: string) {
    await this.mustExist(userId, 'maintenance_records', id, 'Registro');
    await this.run(userId, [{ entity: 'record', kind: 'delete', id, baseVersion: 0 }]);
  }

  // --- Internos ---

  private async run(userId: string, ops: PushOp[]): Promise<OpResult[]> {
    try {
      return await this.sync.applyAtomic(userId, ops);
    } catch (error) {
      if (error instanceof OpRejected) fail(error.result);
      throw error;
    }
  }

  private async mustExist(userId: string, table: string, id: string, what: string) {
    const { rows } = await this.database.query(
      `SELECT 1 FROM ${table} WHERE id = $1 AND user_id = $2 AND deleted_at IS NULL`,
      [id, userId],
    );
    if (!rows[0]) throw notFound(what);
  }

  private async records(userId: string, motorcycleId: string): Promise<Fields[]> {
    const { rows } = await this.database.query<Fields & { id: string }>(
      `SELECT ${SPECS.record.select} FROM maintenance_records
       WHERE motorcycle_id = $1 AND user_id = $2 AND deleted_at IS NULL
       ORDER BY performed_on DESC, odometer_km DESC, created_at DESC`,
      [motorcycleId, userId],
    );
    return this.withParts(userId, rows);
  }

  private async record(userId: string, id: string): Promise<Fields> {
    const { rows } = await this.database.query<Fields & { id: string }>(
      `SELECT ${SPECS.record.select} FROM maintenance_records WHERE id = $1 AND user_id = $2 AND deleted_at IS NULL`,
      [id, userId],
    );
    if (!rows[0]) throw notFound('Registro');
    return (await this.withParts(userId, rows))[0];
  }

  private async withParts(userId: string, records: (Fields & { id: string })[]): Promise<Fields[]> {
    if (records.length === 0) return [];
    const parts = await this.database.query<Fields & { recordId: string }>(
      `SELECT ${SPECS.part.select} FROM record_parts
       WHERE record_id = ANY($1::uuid[]) AND user_id = $2 AND deleted_at IS NULL ORDER BY created_at, name, id`,
      [records.map((r) => r.id), userId],
    );
    return records.map((record) => ({ ...record, parts: parts.rows.filter((p) => p.recordId === record.id) }));
  }
}
