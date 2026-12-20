import { z } from 'zod';

/** Una operación local pendiente de enviar. `changes` se valida aparte, para rechazar solo esa operación. */
export const pushSchema = z.strictObject({
  ops: z
    .array(
      z.strictObject({
        entity: z.enum(['motorcycle', 'plan', 'record', 'part']),
        kind: z.enum(['upsert', 'delete']),
        id: z.uuid(),
        // Versión del servidor sobre la que el cliente hizo su cambio (0 si la creó él).
        baseVersion: z.number().int().min(0).default(0),
        changes: z.unknown().optional(),
      }),
    )
    .min(1)
    .max(100),
});

export const pullQuerySchema = z.object({
  since: z.coerce.number().int().min(0).default(0),
  limit: z.coerce.number().int().min(1).max(500).default(200),
});

export type PushOp = z.output<typeof pushSchema>['ops'][number];
