import { Body, Controller, Delete, Get, HttpCode, NotFoundException, Param, Patch, Post, UseGuards } from '@nestjs/common';
import { z } from 'zod';
import { AuthGuard, CurrentUserId } from '../auth/auth.guard.js';
import { parse } from '../common/validate.js';
import { createMotorcycleSchema, updateMotorcycleSchema } from './motorcycles.schema.js';
import { MotorcyclesService } from './motorcycles.service.js';

/** Un id mal formado se trata como "no existe" en lugar de dejar que la base de datos lo rechace. */
function validId(id: string): string {
  if (!z.uuid().safeParse(id).success) {
    throw new NotFoundException({ code: 'not_found', message: 'Motocicleta no encontrada.' });
  }
  return id;
}

@Controller('motorcycles')
@UseGuards(AuthGuard)
export class MotorcyclesController {
  constructor(private readonly motorcycles: MotorcyclesService) {}

  @Get()
  async list(@CurrentUserId() userId: string) {
    return { motorcycles: await this.motorcycles.list(userId) };
  }

  @Post()
  create(@CurrentUserId() userId: string, @Body() body: unknown) {
    return this.motorcycles.create(userId, parse(createMotorcycleSchema, body));
  }

  @Get(':id')
  get(@CurrentUserId() userId: string, @Param('id') id: string) {
    return this.motorcycles.get(userId, validId(id));
  }

  @Patch(':id')
  update(@CurrentUserId() userId: string, @Param('id') id: string, @Body() body: unknown) {
    return this.motorcycles.update(userId, validId(id), parse(updateMotorcycleSchema, body));
  }

  @Delete(':id')
  @HttpCode(204)
  async remove(@CurrentUserId() userId: string, @Param('id') id: string) {
    await this.motorcycles.remove(userId, validId(id));
  }
}
