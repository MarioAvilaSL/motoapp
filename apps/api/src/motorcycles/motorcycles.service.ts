import { BadRequestException, ConflictException, Injectable, NotFoundException, UnauthorizedException } from '@nestjs/common';
import { softDeleteChildren } from '../sync/cascade.js';
import { DatabaseService, type Queryable } from '../database.service.js';
import type { CreateMotorcycle, UpdateMotorcycle } from './motorcycles.schema.js';

/** Campo de la API -> columna de la base. Solo estos campos se pueden escribir. */
export const COLUMNS = {
  name: 'name',
  vehicleType: 'vehicle_type',
  brand: 'brand',
  model: 'model',
  year: 'year',
  engineCc: 'engine_cc',
  plate: 'plate',
  acquiredOn: 'acquired_on',
  initialKm: 'initial_km',
  currentKm: 'current_km',
  recommendedOil: 'recommended_oil',
  oilCapacityL: 'oil_capacity_l',
  notes: 'notes',
} as const;

export const SELECT = `id, name, vehicle_type AS "vehicleType", brand, model, year, engine_cc AS "engineCc", plate,
  acquired_on AS "acquiredOn", initial_km AS "initialKm", current_km AS "currentKm", recommended_oil AS "recommendedOil",
  oil_capacity_l AS "oilCapacityL", notes, version, created_at AS "createdAt", updated_at AS "updatedAt"`;

export interface Motorcycle {
  id: string;
  name: string;
  vehicleType: 'motorcycle' | 'car';
  brand: string;
  model: string;
  year: number | null;
  engineCc: number | null;
  plate: string | null;
  acquiredOn: string | null;
  initialKm: number;
  currentKm: number;
  recommendedOil: string | null;
  oilCapacityL: number | null;
  notes: string | null;
  version: number;
  createdAt: Date;
  updatedAt: Date;
}

type Fields = Partial<Record<keyof typeof COLUMNS, unknown>>;

const kmError = (message: string) =>
  new BadRequestException({
    code: 'validation_error',
    message: 'Datos inválidos',
    errors: [{ field: 'currentKm', message }],
  });

const notFound = () => new NotFoundException({ code: 'not_found', message: 'Motocicleta no encontrada.' });

@Injectable()
export class MotorcyclesService {
  constructor(private readonly database: DatabaseService) {}

  async list(userId: string): Promise<Motorcycle[]> {
    const { rows } = await this.database.query<Motorcycle>(
      `SELECT ${SELECT} FROM motorcycles WHERE user_id = $1 AND deleted_at IS NULL ORDER BY created_at, id`,
      [userId],
    );
    return rows;
  }

  async get(userId: string, id: string): Promise<Motorcycle> {
    const { rows } = await this.database.query<Motorcycle>(
      `SELECT ${SELECT} FROM motorcycles WHERE id = $1 AND user_id = $2 AND deleted_at IS NULL`,
      [id, userId],
    );
    if (!rows[0]) throw notFound();
    return rows[0];
  }

  create(userId: string, input: CreateMotorcycle): Promise<Motorcycle> {
    return this.write(async (db) => {
      const seq = await this.nextSeq(db, userId);
      const initial = input.initialKm ?? 0;
      const current = input.currentKm ?? initial;
      if (current < initial) throw kmError('El kilometraje actual no puede ser menor que el inicial.');
      const data: Fields = { ...input, currentKm: current };
      const entries = Object.entries(COLUMNS).filter(([key]) => data[key as keyof Fields] !== undefined);
      const columns = ['user_id', 'server_seq', ...entries.map(([, column]) => column)];
      const values = [userId, seq, ...entries.map(([key]) => data[key as keyof Fields])];
      const { rows } = await db.query<Motorcycle>(
        `INSERT INTO motorcycles (${columns.join(', ')})
         VALUES (${values.map((_, i) => `$${i + 1}`).join(', ')}) RETURNING ${SELECT}`,
        values,
      );
      return rows[0];
    });
  }

  /** Actualiza solo si `version` coincide con la guardada; si no, responde 409 con el estado actual. */
  update(userId: string, id: string, input: UpdateMotorcycle): Promise<Motorcycle> {
    const { version, ...changes } = input;
    return this.write(async (db) => {
      const seq = await this.nextSeq(db, userId);
      const before = await db.query<{ initial_km: number; current_km: number }>(
        'SELECT initial_km, current_km FROM motorcycles WHERE id = $1 AND user_id = $2 AND deleted_at IS NULL FOR UPDATE',
        [id, userId],
      );
      if (!before.rows[0]) throw notFound();
      const stored = before.rows[0];
      if (changes.currentKm !== undefined && changes.currentKm < stored.current_km) {
        throw kmError(`El kilometraje no puede retroceder (actual: ${stored.current_km}).`);
      }
      // El actual nunca baja de lo ya registrado ni del inicial nuevo.
      (changes as Fields).currentKm = Math.max(stored.current_km, changes.currentKm ?? 0, changes.initialKm ?? 0);
      const entries = Object.entries(COLUMNS).filter(([key]) => (changes as Fields)[key as keyof Fields] !== undefined);
      const values: unknown[] = entries.map(([key]) => (changes as Fields)[key as keyof Fields]);
      const sets = entries.map(([, column], i) => `${column} = $${i + 1}`);
      const n = values.length;
      const { rows } = await db.query<Motorcycle>(
        `UPDATE motorcycles SET ${sets.join(', ')}, version = version + 1, server_seq = $${n + 1}, updated_at = now()
         WHERE id = $${n + 2} AND user_id = $${n + 3} AND deleted_at IS NULL AND version = $${n + 4}
         RETURNING ${SELECT}`,
        [...values, seq, id, userId, version],
      );
      if (rows[0]) return rows[0];
      const current = await db.query<Motorcycle>(
        `SELECT ${SELECT} FROM motorcycles WHERE id = $1 AND user_id = $2 AND deleted_at IS NULL`,
        [id, userId],
      );
      if (!current.rows[0]) throw notFound();
      throw new ConflictException({
        code: 'version_conflict',
        message: 'La motocicleta cambió desde que la abriste. Revisa los datos actuales.',
        current: current.rows[0],
      });
    });
  }

  /** Borrado lógico: la fila queda marcada para que la sincronización pueda avisar a los demás dispositivos. */
  async remove(userId: string, id: string): Promise<void> {
    await this.write(async (db) => {
      const seq = await this.nextSeq(db, userId);
      const { rowCount } = await db.query(
        `UPDATE motorcycles SET deleted_at = now(), version = version + 1, server_seq = $1, updated_at = now()
         WHERE id = $2 AND user_id = $3 AND deleted_at IS NULL`,
        [seq, id, userId],
      );
      if (!rowCount) throw notFound();
      await softDeleteChildren(db, userId, 'motorcycles', id, () => this.nextSeq(db, userId));
    });
  }

  /** Siguiente número de cambio del usuario. Bloquea su fila, así que sus escrituras se ordenan sin huecos. */
  private async nextSeq(db: Queryable, userId: string): Promise<number> {
    const { rows } = await db.query<{ last_seq: number }>(
      'UPDATE users SET last_seq = last_seq + 1 WHERE id = $1 RETURNING last_seq',
      [userId],
    );
    if (!rows[0]) throw new UnauthorizedException({ code: 'unauthorized', message: 'Debes iniciar sesión.' });
    return rows[0].last_seq;
  }

  private async write<T>(work: (db: Queryable) => Promise<T>): Promise<T> {
    try {
      return await this.database.transaction(work);
    } catch (error) {
      if ((error as { code?: string; constraint?: string }).constraint === 'motorcycles_plate_key') {
        throw new ConflictException({ code: 'plate_in_use', message: 'Ya tienes otra motocicleta con esa placa.' });
      }
      throw error;
    }
  }
}
