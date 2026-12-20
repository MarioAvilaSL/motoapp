import { Body, Controller, Delete, Get, HttpCode, NotFoundException, Param, Patch, Post, Query, UseGuards } from '@nestjs/common';
import { z } from 'zod';
import { AuthGuard, CurrentUserId } from '../auth/auth.guard.js';
import { parse } from '../common/validate.js';
import {
  planBodySchema, planPatchBodySchema, recordBodySchema, recordPatchBodySchema, statusQuerySchema,
} from './maintenance.schema.js';
import { MaintenanceService } from './maintenance.service.js';

/** Un id mal formado se trata como "no existe". */
function validId(id: string): string {
  if (!z.uuid().safeParse(id).success) {
    throw new NotFoundException({ code: 'not_found', message: 'Elemento no encontrado.' });
  }
  return id;
}

const todayUtc = () => new Date().toISOString().slice(0, 10);

@Controller()
@UseGuards(AuthGuard)
export class MaintenanceController {
  constructor(private readonly maintenance: MaintenanceService) {}

  @Get('motorcycles/:id/maintenance')
  overview(@CurrentUserId() userId: string, @Param('id') id: string, @Query() query: unknown) {
    const { today } = parse(statusQuerySchema, query);
    return this.maintenance.overview(userId, validId(id), today ?? todayUtc());
  }

  @Post('motorcycles/:id/maintenance-plans')
  createPlan(@CurrentUserId() userId: string, @Param('id') id: string, @Body() body: unknown) {
    return this.maintenance.createPlan(userId, validId(id), parse(planBodySchema, body));
  }

  @Patch('maintenance-plans/:id')
  updatePlan(@CurrentUserId() userId: string, @Param('id') id: string, @Body() body: unknown) {
    return this.maintenance.updatePlan(userId, validId(id), parse(planPatchBodySchema, body));
  }

  @Delete('maintenance-plans/:id')
  @HttpCode(204)
  async deletePlan(@CurrentUserId() userId: string, @Param('id') id: string) {
    await this.maintenance.deletePlan(userId, validId(id));
  }

  @Post('motorcycles/:id/maintenance-records')
  createRecord(@CurrentUserId() userId: string, @Param('id') id: string, @Body() body: unknown) {
    return this.maintenance.createRecord(userId, validId(id), parse(recordBodySchema, body));
  }

  @Patch('maintenance-records/:id')
  updateRecord(@CurrentUserId() userId: string, @Param('id') id: string, @Body() body: unknown) {
    return this.maintenance.updateRecord(userId, validId(id), parse(recordPatchBodySchema, body));
  }

  @Delete('maintenance-records/:id')
  @HttpCode(204)
  async deleteRecord(@CurrentUserId() userId: string, @Param('id') id: string) {
    await this.maintenance.deleteRecord(userId, validId(id));
  }
}
