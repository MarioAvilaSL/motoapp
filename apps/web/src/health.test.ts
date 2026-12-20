import { describe, expect, it } from 'vitest';
import { fetchServerStatus } from './health';

const reply = (status: number, body: string) =>
  (async () => new Response(body, { status })) as typeof fetch;

describe('fetchServerStatus', () => {
  it('informa que todo funciona', async () => {
    expect(await fetchServerStatus(reply(200, '{"status":"ok"}'))).toBe('ok');
  });

  it('distingue la base de datos caída', async () => {
    expect(await fetchServerStatus(reply(503, '{"database":"down"}'))).toBe('database-down');
  });

  it('trata un error del proxy como API inaccesible', async () => {
    expect(await fetchServerStatus(reply(502, ''))).toBe('unreachable');
  });

  it('trata un fallo de red como API inaccesible', async () => {
    const offline = (async () => { throw new TypeError('sin red'); }) as typeof fetch;
    expect(await fetchServerStatus(offline)).toBe('unreachable');
  });
});
