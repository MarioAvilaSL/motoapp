import { randomBytes } from 'node:crypto';
import type { AddressInfo } from 'node:net';
import type { INestApplication } from '@nestjs/common';
import pg from 'pg';
import { createApp } from '../src/app.js';

export interface Reply {
  status: number;
  body: any;
  cookies: string[];
}

export interface TestApp {
  app: INestApplication;
  schema: string;
  request(path: string, options?: { method?: string; body?: unknown; token?: string; cookie?: string }): Promise<Reply>;
  /** Consulta directa a la base de pruebas, para comprobar o preparar datos. */
  sql(text: string, params?: unknown[]): Promise<pg.QueryResult>;
  close(): Promise<void>;
}

/**
 * Arranca la API contra un esquema nuevo y aleatorio de tu base de datos, y lo borra al terminar.
 * Así las pruebas nunca tocan los datos reales del esquema `public`.
 */
export async function startTestApp(env: Record<string, string> = {}): Promise<TestApp> {
  const databaseUrl = process.env.DATABASE_URL;
  if (!databaseUrl) throw new Error('Las pruebas necesitan DATABASE_URL (apps/api/.env)');
  const schema = `test_${randomBytes(6).toString('hex')}`;

  const admin = new pg.Client({ connectionString: databaseUrl });
  await admin.connect();
  await admin.query(`CREATE SCHEMA ${schema}`);
  await admin.query(`SET search_path TO ${schema}`);

  Object.assign(process.env, {
    DATABASE_SCHEMA: schema,
    JWT_SECRET: 'clave-de-pruebas-'.padEnd(48, 'x'),
    ALLOW_REGISTRATION: 'true',
    AUTH_ATTEMPTS_PER_MINUTE: '1000',
    ...env,
  });
  const app = await createApp({ logger: false });
  await app.listen(0, '127.0.0.1');
  const { port } = app.getHttpServer().address() as AddressInfo;

  return {
    app,
    schema,
    async request(path, { method = 'GET', body, token, cookie } = {}) {
      const response = await fetch(`http://127.0.0.1:${port}/api${path}`, {
        method,
        headers: {
          ...(body !== undefined ? { 'content-type': 'application/json' } : {}),
          ...(token ? { authorization: `Bearer ${token}` } : {}),
          ...(cookie ? { cookie } : {}),
        },
        body: body !== undefined ? JSON.stringify(body) : undefined,
      });
      const text = await response.text();
      return {
        status: response.status,
        body: text ? JSON.parse(text) : undefined,
        cookies: response.headers.getSetCookie(),
      };
    },
    sql: (text, params) => admin.query(text, params),
    async close() {
      await app.close();
      await admin.query(`DROP SCHEMA ${schema} CASCADE`);
      await admin.end();
    },
  };
}

let counter = 0;
/** Crea una cuenta nueva y devuelve su token de acceso. */
export async function registerUser(api: TestApp): Promise<{ email: string; token: string; id: string }> {
  const email = `usuario${++counter}-${randomBytes(3).toString('hex')}@example.com`;
  const reply = await api.request('/auth/register', { method: 'POST', body: { email, password: 'una-clave-larga-1' } });
  if (reply.status !== 201) throw new Error(`No se pudo registrar: ${JSON.stringify(reply.body)}`);
  return { email, token: reply.body.accessToken, id: reply.body.user.id };
}

/** Valor "nombre=valor" de una cabecera Set-Cookie, listo para reenviar como Cookie. */
export const cookiePair = (setCookie: string) => setCookie.split(';')[0];
