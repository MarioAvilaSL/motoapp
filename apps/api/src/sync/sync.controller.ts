import { Body, Controller, Get, Post, Query, UseGuards } from '@nestjs/common';
import { AuthGuard, CurrentUserId } from '../auth/auth.guard.js';
import { parse } from '../common/validate.js';
import { pullQuerySchema, pushSchema } from './sync.schema.js';
import { SyncService } from './sync.service.js';

@Controller('sync')
@UseGuards(AuthGuard)
export class SyncController {
  constructor(private readonly sync: SyncService) {}

  @Get('pull')
  pull(@CurrentUserId() userId: string, @Query() query: unknown) {
    const { since, limit } = parse(pullQuerySchema, query);
    return this.sync.pull(userId, since, limit);
  }

  @Post('push')
  push(@CurrentUserId() userId: string, @Body() body: unknown) {
    return this.sync.push(userId, parse(pushSchema, body).ops);
  }
}
