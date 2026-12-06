import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import type { AddressInfo } from 'node:net';
import { createApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';

async function getHealth(databaseUrl: string) {
  const previous = process.env.DATABASE_URL;
  process.env.DATABASE_URL = databaseUrl;
  const app = await createApp({ logger: false });
  try {
    await app.listen(0, '127.0.0.1');
    const { port } = app.getHttpServer().address() as AddressInfo;
    const response = await fetch(`http://127.0.0.1:${port}/api/health`);
    return { status: response.status, body: await response.json() };
  } finally {
    await app.close();
    process.env.DATABASE_URL = previous;
  }
}

describe('configuración', () => {
  it('exige DATABASE_URL', () => {
    assert.throws(() => loadConfig({}), /DATABASE_URL/);
  });

  it('rechaza un puerto inválido', () => {
    assert.throws(() => loadConfig({ DATABASE_URL: 'postgresql://x', PORT: 'abc' }), /PORT/);
  });
});

describe('GET /api/health', () => {
  it('responde 200 cuando PostgreSQL está disponible', async () => {
    const result = await getHealth(loadConfig().databaseUrl);
    assert.equal(result.status, 200);
    assert.deepEqual(result.body, { status: 'ok', database: 'up' });
  });

  it('responde 503 cuando PostgreSQL no está disponible', async () => {
    const result = await getHealth('postgresql://nadie:nada@127.0.0.1:1/nada');
    assert.equal(result.status, 503);
    assert.equal(result.body.database, 'down');
  });
});
