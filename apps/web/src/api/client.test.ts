import { describe, expect, it, vi } from 'vitest';
import { ApiClient, ApiError } from './client';

const json = (status: number, body?: unknown) =>
  new Response(body === undefined ? null : JSON.stringify(body), { status });

/** Fetch falso: responde según una lista, en orden, y recuerda las llamadas. */
function fakeFetch(...replies: Array<Response | Error>) {
  const queue = [...replies];
  const calls: Array<{ url: string; auth: string | null }> = [];
  const fetcher = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
    calls.push({ url: String(url), auth: new Headers(init?.headers).get('authorization') });
    const next = queue.shift();
    if (!next) throw new Error(`Llamada inesperada a ${String(url)}`);
    if (next instanceof Error) throw next;
    return next;
  }) as unknown as typeof fetch;
  return { fetcher, calls };
}

const session = (token: string) => json(200, { user: { id: '1', email: 'a@b.com' }, accessToken: token });

describe('ApiClient', () => {
  it('envía el token de acceso y devuelve el JSON', async () => {
    const { fetcher, calls } = fakeFetch(session('t1'), json(200, { ok: true }));
    const client = new ApiClient(fetcher);
    await client.refreshSession();
    expect(await client.request('/motorcycles')).toEqual({ ok: true });
    expect(calls[1]).toEqual({ url: '/api/motorcycles', auth: 'Bearer t1' });
  });

  it('ante un 401 renueva la sesión una vez y repite la petición con el token nuevo', async () => {
    const { fetcher, calls } = fakeFetch(session('viejo'), json(401, { code: 'unauthorized' }), session('nuevo'), json(200, { ok: 1 }));
    const client = new ApiClient(fetcher);
    await client.refreshSession();
    expect(await client.request('/motorcycles')).toEqual({ ok: 1 });
    expect(calls.map((c) => [c.url, c.auth])).toEqual([
      ['/api/auth/refresh', null],
      ['/api/motorcycles', 'Bearer viejo'],
      ['/api/auth/refresh', null],
      ['/api/motorcycles', 'Bearer nuevo'],
    ]);
  });

  it('varias peticiones que caducan a la vez comparten una sola renovación', async () => {
    const { fetcher, calls } = fakeFetch(
      json(401, {}), json(401, {}), session('nuevo'), json(200, { n: 1 }), json(200, { n: 2 }),
    );
    const client = new ApiClient(fetcher);
    const [a, b] = await Promise.all([client.request('/a'), client.request('/b')]);
    expect([a, b]).toEqual([{ n: 1 }, { n: 2 }]);
    expect(calls.filter((c) => c.url === '/api/auth/refresh')).toHaveLength(1);
  });

  it('si la renovación falla, avisa de que la sesión se perdió y lanza el 401', async () => {
    const { fetcher } = fakeFetch(json(401, { code: 'unauthorized', message: 'Debes iniciar sesión.' }), json(401, { code: 'invalid_session' }));
    const client = new ApiClient(fetcher);
    const lost = vi.fn();
    client.onSessionLost(lost);
    await expect(client.request('/motorcycles')).rejects.toMatchObject({ status: 401 });
    expect(lost).toHaveBeenCalledOnce();
  });

  it('no intenta renovar la sesión cuando falla el propio login', async () => {
    const { fetcher, calls } = fakeFetch(json(401, { code: 'invalid_credentials', message: 'Correo o contraseña incorrectos.' }));
    const client = new ApiClient(fetcher);
    await expect(client.request('/auth/login', { method: 'POST', body: {} })).rejects.toMatchObject({ code: 'invalid_credentials' });
    expect(calls).toHaveLength(1);
  });

  it('refreshSession devuelve null si no hay sesión y lanza si el servidor no responde', async () => {
    const none = new ApiClient(fakeFetch(json(401, {})).fetcher);
    expect(await none.refreshSession()).toBeNull();
    const offline = new ApiClient(fakeFetch(new TypeError('sin red')).fetcher);
    await expect(offline.refreshSession()).rejects.toThrow('sin red');
    const broken = new ApiClient(fakeFetch(json(500, { message: 'x' })).fetcher);
    await expect(broken.refreshSession()).rejects.toBeInstanceOf(ApiError);
  });

  it('conserva el detalle de los errores de validación y del conflicto de versión', async () => {
    const validation = new ApiClient(fakeFetch(json(400, { code: 'validation_error', message: 'Datos inválidos', errors: [{ field: 'name', message: 'Obligatorio' }] })).fetcher);
    await expect(validation.request('/x')).rejects.toMatchObject({ errors: [{ field: 'name', message: 'Obligatorio' }] });
    const conflict = new ApiClient(fakeFetch(json(409, { code: 'version_conflict', message: 'm', current: { version: 3 } })).fetcher);
    await expect(conflict.request('/x')).rejects.toMatchObject({ status: 409, current: { version: 3 } });
  });

  it('trata un 204 como respuesta vacía', async () => {
    const client = new ApiClient(fakeFetch(json(204)).fetcher);
    expect(await client.request('/motorcycles/1', { method: 'DELETE' })).toBeUndefined();
  });
});
