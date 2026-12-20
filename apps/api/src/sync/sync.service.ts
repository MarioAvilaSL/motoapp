import { Injectable, UnauthorizedException } from '@nestjs/common';
import { DatabaseService, type Queryable } from '../database.service.js';
import { softDeleteChildren } from './cascade.js';
import type { Ctx, EntityName, EntitySpec } from './entity-spec.js';
import type { PushOp } from './sync.schema.js';
import { SPEC_LIST, SPECS } from './specs.js';

type Fields = Record<string, unknown>;
type Row = Record<string, unknown> & { id: string; user_id: string; version: number; deleted_at: Date | null };

export interface PullChange {
  entity: EntityName;
  id: string;
  seq: number;
  version: number;
  deleted: boolean;
  /** null cuando `deleted` es true. */
  record: Fields | null;
}

export interface OpResult {
  id: string;
  /**
   * applied: se aplicó sobre la versión que el cliente conocía.
   * merged: el servidor tenía cambios más nuevos; solo se pisaron los campos enviados.
   * unchanged: no había nada que cambiar (reintento seguro).
   * deleted: el registro está borrado en el servidor; el cliente debe quitarlo.
   * rejected: no se aplicó; ver `code`.
   */
  status: 'applied' | 'merged' | 'unchanged' | 'deleted' | 'rejected';
  record: Fields | null;
  code?: string;
  message?: string;
  errors?: { field: string; message: string }[];
}

/** Una operación rechazada dentro de un grupo atómico: deshace todo el grupo. */
export class OpRejected extends Error {
  constructor(readonly result: OpResult) {
    super(result.message);
  }
}

const reject = (id: string, code: string, message: string, errors?: OpResult['errors']): OpResult => ({
  id,
  status: 'rejected',
  record: null,
  code,
  message,
  ...(errors ? { errors } : {}),
});

const CONSTRAINTS = Object.assign({}, ...SPEC_LIST.map((spec) => spec.constraintErrors)) as Record<
  string,
  { code: string; message: string }
>;

function invalid(id: string, issues: { path: PropertyKey[]; message: string }[]): OpResult {
  return reject(
    id,
    'validation_error',
    'Datos inválidos',
    issues.map((issue) => ({ field: issue.path.join('.'), message: issue.message })),
  );
}

@Injectable()
export class SyncService {
  constructor(private readonly database: DatabaseService) {}

  /**
   * Cambios del usuario posteriores a `since`, de todos los tipos y en orden. `cursor` es el valor que el
   * cliente guarda y envía la próxima vez. Se lee todo en una sola foto de la base: si se leyeran las tablas
   * por separado, un cambio confirmado entre dos lecturas podría quedar detrás del cursor y perderse.
   */
  async pull(userId: string, since: number, limit: number) {
    const all = await this.database.transaction(async (db) => {
      await db.query('SET TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY');
      const found: PullChange[] = [];
      for (const spec of SPEC_LIST) {
        const { rows } = await db.query<Fields & { seq: number; deletedAt: Date | null; version: number; id: string }>(
          `SELECT ${spec.select}, server_seq AS seq, deleted_at AS "deletedAt"
           FROM ${spec.table} WHERE user_id = $1 AND server_seq > $2 ORDER BY server_seq LIMIT $3`,
          [userId, since, limit + 1],
        );
        for (const { seq, deletedAt, ...record } of rows) {
          found.push({
            entity: spec.entity,
            id: record.id,
            seq,
            version: record.version,
            deleted: deletedAt !== null,
            record: deletedAt === null ? record : null,
          });
        }
      }
      return found;
    });
    all.sort((a, b) => a.seq - b.seq);
    const hasMore = all.length > limit;
    const changes = all.slice(0, limit);
    return { changes, cursor: changes.length ? changes[changes.length - 1].seq : since, hasMore };
  }

  /** Aplica las operaciones una a una; cada una en su propia transacción, así una mala no arrastra a las demás. */
  async push(userId: string, ops: PushOp[]): Promise<{ results: OpResult[] }> {
    const results: OpResult[] = [];
    for (const op of ops) {
      try {
        results.push(await this.database.transaction((db) => this.apply(this.ctx(db, userId), op)));
      } catch (error) {
        const mapped = this.constraintResult(op.id, error);
        if (!mapped) throw error;
        results.push(mapped);
      }
    }
    return { results };
  }

  /**
   * Aplica un grupo de operaciones como una sola unidad: si una se rechaza, no queda ninguna.
   * Lo usa la API REST (p. ej. un mantenimiento y sus piezas en una sola petición).
   */
  async applyAtomic(userId: string, ops: PushOp[]): Promise<OpResult[]> {
    try {
      return await this.database.transaction(async (db) => {
        const ctx = this.ctx(db, userId);
        const results: OpResult[] = [];
        for (const op of ops) {
          const result = await this.apply(ctx, op);
          if (result.status === 'rejected') throw new OpRejected(result);
          results.push(result);
        }
        return results;
      });
    } catch (error) {
      if (error instanceof OpRejected) throw error;
      const mapped = ops.length ? this.constraintResult(ops[0].id, error) : null;
      if (mapped) throw new OpRejected(mapped);
      throw error;
    }
  }

  private ctx(db: Queryable, userId: string): Ctx {
    return { db, userId, nextSeq: () => this.nextSeq(db, userId) };
  }

  private constraintResult(id: string, error: unknown): OpResult | null {
    const constraint = (error as { constraint?: string }).constraint;
    const known = constraint ? CONSTRAINTS[constraint] : undefined;
    return known ? reject(id, known.code, known.message) : null;
  }

  private async apply(ctx: Ctx, op: PushOp): Promise<OpResult> {
    const { db, userId } = ctx;
    const spec = SPECS[op.entity];
    // Mismo orden de bloqueo que la API REST: primero la fila del usuario, luego el registro.
    const user = await db.query('SELECT 1 FROM users WHERE id = $1 FOR UPDATE', [userId]);
    if (!user.rows[0]) throw new UnauthorizedException({ code: 'unauthorized', message: 'Debes iniciar sesión.' });

    const found = await db.query<Row>(`SELECT * FROM ${spec.table} WHERE id = $1 FOR UPDATE`, [op.id]);
    const row = found.rows[0];
    if (row && row.user_id !== userId) {
      return reject(op.id, 'id_in_use', 'Ese identificador no está disponible.');
    }

    if (op.kind === 'delete') {
      if (!row || row.deleted_at) return { id: op.id, status: 'deleted', record: null };
      await softDeleteChildren(db, userId, spec.table, op.id, ctx.nextSeq);
      const seq = await ctx.nextSeq();
      await db.query(
        `UPDATE ${spec.table} SET deleted_at = now(), version = version + 1, server_seq = $1, updated_at = now() WHERE id = $2`,
        [seq, op.id],
      );
      return { id: op.id, status: 'deleted', record: null };
    }

    if (row?.deleted_at) return { id: op.id, status: 'deleted', record: null };
    return row ? this.update(ctx, spec, op, row) : this.create(ctx, spec, op);
  }

  private async create(ctx: Ctx, spec: EntitySpec, op: PushOp): Promise<OpResult> {
    const { db } = ctx;
    const parsed = spec.create.safeParse(op.changes ?? {});
    if (!parsed.success) return invalid(op.id, parsed.error.issues);
    const data: Fields = spec.prepareCreate ? spec.prepareCreate({ ...parsed.data }) : { ...parsed.data };

    const problem = (await this.checkParents(ctx, spec, data)) ?? (await spec.validate?.(ctx, data)) ?? null;
    if (problem) return reject(op.id, problem.code, problem.message);

    const entries = Object.entries(spec.columns).filter(([field]) => data[field] !== undefined);
    const seq = await ctx.nextSeq();
    const columns = ['id', 'user_id', 'server_seq', ...entries.map(([, column]) => column)];
    const values = [op.id, ctx.userId, seq, ...entries.map(([field]) => data[field])];
    const { rows } = await db.query<Fields>(
      `INSERT INTO ${spec.table} (${columns.join(', ')})
       VALUES (${values.map((_, i) => `$${i + 1}`).join(', ')}) RETURNING ${spec.select}`,
      values,
    );
    await spec.afterWrite?.(ctx, rows[0]);
    return { id: op.id, status: 'applied', record: rows[0] };
  }

  /**
   * Fusión por campos: solo se escriben los campos que el cliente envía, sobre el estado actual del servidor.
   * Dos dispositivos que cambian campos distintos no se pisan; si cambian el mismo, gana el último en sincronizar.
   */
  private async update(ctx: Ctx, spec: EntitySpec, op: PushOp, row: Row): Promise<OpResult> {
    const { db } = ctx;
    const parsed = spec.patch.safeParse(op.changes ?? {});
    if (!parsed.success) return invalid(op.id, parsed.error.issues);
    let incoming: Fields = { ...parsed.data };

    for (const field of spec.immutable) {
      if (incoming[field] === undefined) continue;
      if (incoming[field] !== row[spec.columns[field]]) {
        return reject(op.id, 'immutable_field', `El campo ${field} no se puede cambiar.`);
      }
      delete incoming[field];
    }
    if (spec.prepareUpdate) incoming = spec.prepareUpdate(row, incoming);

    const changed = Object.entries(spec.columns).filter(([field, column]) => {
      const value = incoming[field];
      return value !== undefined && value !== row[column];
    });

    if (changed.length === 0) {
      const { rows } = await db.query<Fields>(`SELECT ${spec.select} FROM ${spec.table} WHERE id = $1`, [op.id]);
      return { id: op.id, status: 'unchanged', record: rows[0] };
    }

    // Reglas entre campos, sobre cómo quedaría el registro.
    const merged: Fields = {};
    for (const [field, column] of Object.entries(spec.columns)) {
      merged[field] = incoming[field] !== undefined ? incoming[field] : row[column];
    }
    const problem = await spec.validate?.(ctx, merged);
    if (problem) return reject(op.id, problem.code, problem.message);

    const seq = await ctx.nextSeq();
    const values = changed.map(([field]) => incoming[field]);
    const sets = changed.map(([, column], i) => `${column} = $${i + 1}`);
    const n = values.length;
    const { rows } = await db.query<Fields>(
      `UPDATE ${spec.table} SET ${sets.join(', ')}, version = version + 1, server_seq = $${n + 1}, updated_at = now()
       WHERE id = $${n + 2} RETURNING ${spec.select}`,
      [...values, seq, op.id],
    );
    await spec.afterWrite?.(ctx, rows[0]);
    return { id: op.id, status: op.baseVersion === row.version ? 'applied' : 'merged', record: rows[0] };
  }

  private async checkParents(ctx: Ctx, spec: EntitySpec, data: Fields) {
    for (const parent of spec.parents) {
      const { rows } = await ctx.db.query(
        `SELECT 1 FROM ${parent.table} WHERE id = $1 AND user_id = $2 AND deleted_at IS NULL`,
        [data[parent.field], ctx.userId],
      );
      if (!rows[0]) return { code: 'parent_missing', message: 'El elemento al que pertenece no existe.' };
    }
    return null;
  }

  private async nextSeq(db: Queryable, userId: string): Promise<number> {
    const { rows } = await db.query<{ last_seq: number }>(
      'UPDATE users SET last_seq = last_seq + 1 WHERE id = $1 RETURNING last_seq',
      [userId],
    );
    return rows[0].last_seq;
  }
}
