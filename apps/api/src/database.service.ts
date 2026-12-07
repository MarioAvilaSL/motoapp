import { Inject, Injectable, Logger, OnApplicationShutdown } from '@nestjs/common';
import pg from 'pg';
import { CONFIG, type AppConfig } from './config.js';

// Sin esto, pg devolvería fechas como Date (con desfase de zona horaria) y números como texto.
pg.types.setTypeParser(1082, (value) => value); // date -> 'YYYY-MM-DD'
pg.types.setTypeParser(1700, (value) => Number(value)); // numeric
pg.types.setTypeParser(20, (value) => Number(value)); // bigint (los contadores caben sobradamente)

export type Queryable = Pick<pg.PoolClient, 'query'>;

@Injectable()
export class DatabaseService implements OnApplicationShutdown {
  private readonly logger = new Logger(DatabaseService.name);
  readonly pool: pg.Pool;

  constructor(@Inject(CONFIG) config: AppConfig) {
    this.pool = new pg.Pool({
      connectionString: config.databaseUrl,
      connectionTimeoutMillis: 3000,
      // Con DATABASE_SCHEMA, cada conexión trabaja dentro de ese esquema.
      ...(config.databaseSchema ? { options: `-c search_path=${config.databaseSchema}` } : {}),
    });
    // Sin este manejador, una conexión inactiva que se cae detendría el proceso.
    this.pool.on('error', (error) => this.logger.warn(`Conexión perdida: ${error.message}`));
  }

  query<T extends pg.QueryResultRow = pg.QueryResultRow>(text: string, params?: unknown[]) {
    return this.pool.query<T>(text, params);
  }

  /** Ejecuta `work` dentro de una transacción; si lanza un error, se deshace todo. */
  async transaction<T>(work: (client: Queryable) => Promise<T>): Promise<T> {
    const client = await this.pool.connect();
    try {
      await client.query('BEGIN');
      const result = await work(client);
      await client.query('COMMIT');
      return result;
    } catch (error) {
      await client.query('ROLLBACK').catch(() => undefined);
      throw error;
    } finally {
      client.release();
    }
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
