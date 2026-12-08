import { Injectable, UnauthorizedException } from '@nestjs/common';
import { DatabaseService, type Queryable } from '../database.service.js';
import { createMotorcycleSchema, syncChangesSchema } from '../motorcycles/motorcycles.schema.js';
import { COLUMNS, SELECT, type Motorcycle } from '../motorcycles/motorcycles.service.js';
import type { PushOp } from './sync.schema.js';

type Fields = Partial<Record<keyof typeof COLUMNS, unknown>>;

export interface PullChange {
  entity: 'motorcycle';
  id: string;
  seq: number;
  version: number;
  deleted: boolean;
  /** null cuando `deleted` es true. */
  record: Motorcycle | null;
}

export interface OpResult {
  id: string;
  /**
   * applied: se aplicó sobre la versión que el cliente conocía.
   * merged: el servidor tenía cambios más nuevos; solo se pisaron los campos enviados.
   * unchanged: no había nada que cambiar (reintento seguro).
   * deleted: la moto está borrada en el servidor; el cliente debe quitarla.
   * rejected: no se aplicó; ver `code`.
   */
  status: 'applied' | 'merged' | 'unchanged' | 'deleted' | 'rejected';
  record: Motorcycle | null;
  code?: string;
  message?: string;
  errors?: { field: string; message: string }[];
}

interface Row {
  id: string;
  user_id: string;
  version: number;
  deleted_at: Date | null;
  initial_km: number;
  current_km: number;
  [column: string]: unknown;
}

const reject = (id: string, code: string, message: string, errors?: OpResult['errors']): OpResult => ({
  id,
  status: 'rejected',
  record: null,
  code,
  message,
  ...(errors ? { errors } : {}),
});

@Injectable()
export class SyncService {
  constructor(private readonly database: DatabaseService) {}

  /** Cambios del usuario posteriores a `since`, en orden. `cursor` es el valor que el cliente guarda y envía la próxima vez. */
  async pull(userId: string, since: number, limit: number) {
    const { rows } = await this.database.query<Motorcycle & { seq: number; deletedAt: Date | null }>(
      `SELECT ${SELECT}, server_seq AS seq, deleted_at AS "deletedAt"
       FROM motorcycles WHERE user_id = $1 AND server_seq > $2 ORDER BY server_seq LIMIT $3`,
      [userId, since, limit + 1],
    );
    const hasMore = rows.length > limit;
    const page = rows.slice(0, limit);
    const changes: PullChange[] = page.map(({ seq, deletedAt, ...record }) => ({
      entity: 'motorcycle',
      id: record.id,
      seq,
      version: record.version,
      deleted: deletedAt !== null,
      record: deletedAt === null ? record : null,
    }));
    return { changes, cursor: page.length ? page[page.length - 1].seq : since, hasMore };
  }

  /** Aplica las operaciones una a una; cada una en su propia transacción, así una mala no arrastra a las demás. */
  async push(userId: string, ops: PushOp[]): Promise<{ results: OpResult[] }> {
    const results: OpResult[] = [];
    for (const op of ops) {
      try {
        results.push(await this.database.transaction((db) => this.apply(db, userId, op)));
      } catch (error) {
        if (error instanceof UnauthorizedException) throw error;
        if ((error as { constraint?: string }).constraint === 'motorcycles_plate_key') {
          results.push(reject(op.id, 'plate_in_use', 'Ya tienes otra motocicleta con esa placa.'));
        } else {
          throw error;
        }
      }
    }
    return { results };
  }

  private async apply(db: Queryable, userId: string, op: PushOp): Promise<OpResult> {
    // Mismo orden de bloqueo que la API REST: primero la fila del usuario, luego la moto.
    const user = await db.query('SELECT 1 FROM users WHERE id = $1 FOR UPDATE', [userId]);
    if (!user.rows[0]) throw new UnauthorizedException({ code: 'unauthorized', message: 'Debes iniciar sesión.' });

    const found = await db.query<Row>('SELECT * FROM motorcycles WHERE id = $1 FOR UPDATE', [op.id]);
    const row = found.rows[0];
    if (row && row.user_id !== userId) {
      return reject(op.id, 'id_in_use', 'Ese identificador no está disponible.');
    }

    if (op.kind === 'delete') {
      if (!row || row.deleted_at) return { id: op.id, status: 'deleted', record: null };
      const seq = await this.nextSeq(db, userId);
      await db.query(
        'UPDATE motorcycles SET deleted_at = now(), version = version + 1, server_seq = $1, updated_at = now() WHERE id = $2',
        [seq, op.id],
      );
      return { id: op.id, status: 'deleted', record: null };
    }

    if (row?.deleted_at) return { id: op.id, status: 'deleted', record: null };
    return row ? this.update(db, userId, op, row) : this.create(db, userId, op);
  }

  private async create(db: Queryable, userId: string, op: PushOp): Promise<OpResult> {
    const parsed = createMotorcycleSchema.safeParse(op.changes ?? {});
    if (!parsed.success) return invalid(op.id, parsed.error.issues);
    const data: Fields = { ...parsed.data };
    const initial = parsed.data.initialKm ?? 0;
    data.currentKm = Math.max(parsed.data.currentKm ?? 0, initial);
    const entries = Object.entries(COLUMNS).filter(([key]) => data[key as keyof Fields] !== undefined);
    const seq = await this.nextSeq(db, userId);
    const columns = ['id', 'user_id', 'server_seq', ...entries.map(([, column]) => column)];
    const values = [op.id, userId, seq, ...entries.map(([key]) => data[key as keyof Fields])];
    const { rows } = await db.query<Motorcycle>(
      `INSERT INTO motorcycles (${columns.join(', ')})
       VALUES (${values.map((_, i) => `$${i + 1}`).join(', ')}) RETURNING ${SELECT}`,
      values,
    );
    return { id: op.id, status: 'applied', record: rows[0] };
  }

  /**
   * Fusión por campos: solo se escriben los campos que el cliente envía, sobre el estado actual del servidor.
   * Dos dispositivos que cambian campos distintos no se pisan; si cambian el mismo, gana el último en sincronizar.
   * El kilometraje actual nunca baja.
   */
  private async update(db: Queryable, userId: string, op: PushOp, row: Row): Promise<OpResult> {
    const parsed = syncChangesSchema.safeParse(op.changes ?? {});
    if (!parsed.success) return invalid(op.id, parsed.error.issues);
    const incoming: Fields = { ...parsed.data };

    const initial = (incoming.initialKm as number | undefined) ?? row.initial_km;
    const current = Math.max(row.current_km, (incoming.currentKm as number | undefined) ?? 0, initial);
    incoming.currentKm = current;

    const changed = Object.entries(COLUMNS).filter(([key, column]) => {
      const value = incoming[key as keyof Fields];
      return value !== undefined && value !== row[column];
    });

    if (changed.length === 0) {
      const { rows } = await db.query<Motorcycle>(`SELECT ${SELECT} FROM motorcycles WHERE id = $1`, [op.id]);
      return { id: op.id, status: 'unchanged', record: rows[0] };
    }

    const seq = await this.nextSeq(db, userId);
    const values = changed.map(([key]) => incoming[key as keyof Fields]);
    const sets = changed.map(([, column], i) => `${column} = $${i + 1}`);
    const n = values.length;
    const { rows } = await db.query<Motorcycle>(
      `UPDATE motorcycles SET ${sets.join(', ')}, version = version + 1, server_seq = $${n + 1}, updated_at = now()
       WHERE id = $${n + 2} RETURNING ${SELECT}`,
      [...values, seq, op.id],
    );
    return { id: op.id, status: op.baseVersion === row.version ? 'applied' : 'merged', record: rows[0] };
  }

  private async nextSeq(db: Queryable, userId: string): Promise<number> {
    const { rows } = await db.query<{ last_seq: number }>(
      'UPDATE users SET last_seq = last_seq + 1 WHERE id = $1 RETURNING last_seq',
      [userId],
    );
    return rows[0].last_seq;
  }
}

function invalid(id: string, issues: { path: PropertyKey[]; message: string }[]): OpResult {
  return reject(
    id,
    'validation_error',
    'Datos inválidos',
    issues.map((issue) => ({ field: issue.path.join('.'), message: issue.message })),
  );
}
