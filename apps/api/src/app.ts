import 'reflect-metadata';
import { INestApplication } from '@nestjs/common';
import { NestFactory } from '@nestjs/core';
import helmet from 'helmet';
import { AppModule } from './app.module.js';
import { DatabaseService } from './database.service.js';
import { runMigrations } from './db/migrate.js';

export interface CreateAppOptions {
  logger?: false;
  /** Aplica las migraciones pendientes al crear la app (por defecto, sí). */
  migrate?: boolean;
}

/** Crea la aplicación ya configurada; la usan el arranque y las pruebas. */
export async function createApp(options: CreateAppOptions = {}): Promise<INestApplication> {
  const app = await NestFactory.create(AppModule, options.logger === false ? { logger: false } : {});
  app.use(helmet());
  app.setGlobalPrefix('api');
  app.enableShutdownHooks();
  if (options.migrate !== false) {
    try {
      await runMigrations(app.get(DatabaseService));
    } catch (error) {
      await app.close();
      throw error;
    }
  }
  return app;
}
