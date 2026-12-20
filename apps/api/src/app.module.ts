import { Module } from '@nestjs/common';
import { AuthController } from './auth/auth.controller.js';
import { AuthGuard } from './auth/auth.guard.js';
import { AuthService } from './auth/auth.service.js';
import { PasswordService } from './auth/password.service.js';
import { RateLimiter } from './auth/rate-limiter.js';
import { TokenService } from './auth/token.service.js';
import { CONFIG, loadConfig } from './config.js';
import { DatabaseService } from './database.service.js';
import { HealthController } from './health/health.controller.js';
import { MaintenanceController } from './maintenance/maintenance.controller.js';
import { MaintenanceService } from './maintenance/maintenance.service.js';
import { MotorcyclesController } from './motorcycles/motorcycles.controller.js';
import { MotorcyclesService } from './motorcycles/motorcycles.service.js';
import { SyncController } from './sync/sync.controller.js';
import { SyncService } from './sync/sync.service.js';

@Module({
  controllers: [HealthController, AuthController, MotorcyclesController, MaintenanceController, SyncController],
  providers: [
    { provide: CONFIG, useFactory: () => loadConfig() },
    DatabaseService,
    PasswordService,
    TokenService,
    RateLimiter,
    AuthService,
    AuthGuard,
    MotorcyclesService,
    SyncService,
    MaintenanceService,
  ],
})
export class AppModule {}
