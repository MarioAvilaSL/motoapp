import { BadRequestException } from '@nestjs/common';
import { z } from 'zod';

// Mensajes de validación en español.
z.config(z.locales.es());

/** Valida `data` con el esquema; si falla, responde 400 con el detalle por campo. */
export function parse<S extends z.ZodType>(schema: S, data: unknown): z.output<S> {
  const result = schema.safeParse(data ?? {});
  if (!result.success) {
    throw new BadRequestException({
      code: 'validation_error',
      message: 'Datos inválidos',
      errors: result.error.issues.map((issue) => ({
        field: issue.path.join('.'),
        message: issue.message,
      })),
    });
  }
  return result.data;
}
