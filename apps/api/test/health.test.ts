import assert from 'node:assert/strict';
import { after, before, describe, it } from 'node:test';
import type { AddressInfo } from 'node:net';
import { createApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { startTestApp, type TestApp } from './helpers.js';

describe('configuración', () => {
  const valid = { DATABASE_URL: 'postgresql://x', JWT_SECRET: 'x'.repeat(32) };

  it('exige DATABASE_URL', () => {
    assert.throws(() => loadConfig({ JWT_SECRET: valid.JWT_SECRET }), /DATABASE_URL/);
  });

  it('exige un JWT_SECRET largo', () => {
    assert.throws(() => loadConfig({ DATABASE_URL: valid.DATABASE_URL }), /JWT_SECRET/);
    assert.throws(() => loadConfig({ ...valid, JWT_SECRET: 'corto' }), /JWT_SECRET/);
  });

  it('rechaza un puerto inválido', () => {
    assert.throws(() => loadConfig({ ...valid, PORT: 'abc' }), /PORT/);
  });

  it('rechaza un esquema con caracteres peligrosos', () => {
    assert.throws(() => loadConfig({ ...valid, DATABASE_SCHEMA: 'x; DROP TABLE users' }), /DATABASE_SCHEMA/);
  });

  it('rechaza un ALLOW_REGISTRATION ambiguo', () => {
    assert.throws(() => loadConfig({ ...valid, ALLOW_REGISTRATION: 'si' }), /ALLOW_REGISTRATION/);
  });
});

describe('GET /api/health', () => {
  let api: TestApp;
  before(async () => { api = await startTestApp(); });
  after(async () => { await api.close(); });

  it('responde 200 cuando PostgreSQL está disponible', async () => {
    const reply = await api.request('/health');
    assert.equal(reply.status, 200);
    assert.deepEqual(reply.body, { status: 'ok', database: 'up' });
  });

  it('responde 503 cuando PostgreSQL no está disponible', async () => {
    const saved = { ...process.env };
    process.env.DATABASE_URL = 'postgresql://nadie:nada@127.0.0.1:1/nada';
    delete process.env.DATABASE_SCHEMA;
    const app = await createApp({ logger: false, migrate: false });
    Object.assign(process.env, saved);
    try {
      await app.listen(0, '127.0.0.1');
      const { port } = app.getHttpServer().address() as AddressInfo;
      const response = await fetch(`http://127.0.0.1:${port}/api/health`);
      assert.equal(response.status, 503);
      assert.equal(((await response.json()) as { database: string }).database, 'down');
    } finally {
      await app.close();
    }
  });
});
