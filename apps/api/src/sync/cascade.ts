import type { Queryable } from '../database.service.js';

/** Qué cuelga de cada tabla: [tabla hija, columna que apunta al padre]. */
const CHILDREN: Record<string, [string, string][]> = {
  motorcycles: [
    ['maintenance_plans', 'motorcycle_id'],
    ['maintenance_records', 'motorcycle_id'],
  ],
  maintenance_records: [['record_parts', 'record_id']],
};

/**
 * Borrado lógico de todo lo que cuelga de `id` (no del propio `id`). Cada hijo recibe su número de cambio,
 * así los demás dispositivos se enteran por la sincronización.
 */
export async function softDeleteChildren(
  db: Queryable,
  userId: string,
  table: string,
  id: string,
  nextSeq: () => Promise<number>,
): Promise<void> {
  for (const [childTable, fk] of CHILDREN[table] ?? []) {
    const { rows } = await db.query<{ id: string }>(
      `SELECT id FROM ${childTable} WHERE ${fk} = $1 AND user_id = $2 AND deleted_at IS NULL`,
      [id, userId],
    );
    for (const child of rows) {
      await softDeleteChildren(db, userId, childTable, child.id, nextSeq);
      const seq = await nextSeq();
      await db.query(
        `UPDATE ${childTable} SET deleted_at = now(), version = version + 1, server_seq = $1, updated_at = now() WHERE id = $2`,
        [seq, child.id],
      );
    }
  }
}
