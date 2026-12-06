import { Injectable, Logger, OnApplicationShutdown } from '@nestjs/common';
import pg from 'pg';
import { loadConfig } from './config.js';

@Injectable()
export class DatabaseService implements OnApplicationShutdown {
  private readonly logger = new Logger(DatabaseService.name);
  private readonly pool = new pg.Pool({
    connectionString: loadConfig().databaseUrl,
    connectionTimeoutMillis: 3000,
  });

  constructor() {
    // Sin este manejador, una conexión inactiva que se cae detendría el proceso.
    this.pool.on('error', (error) => this.logger.warn(`Conexión perdida: ${error.message}`));
  }

  async isReachable(): Promise<boolean> {
    try {
      await this.pool.query('SELECT 1');
      return true;
    } catch (error) {
      this.logger.warn(`PostgreSQL no responde: ${(error as Error).message}`);
      return false;
    }
  }

  async onApplicationShutdown(): Promise<void> {
    await this.pool.end();
  }
}
