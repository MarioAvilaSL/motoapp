import assert from 'node:assert/strict';
import { after, before, describe, it } from 'node:test';
import { cookiePair, startTestApp, type TestApp } from './helpers.js';

const PASSWORD = 'una-clave-larga-1';
const credentials = (email: string, extra: object = {}) => ({ email, password: PASSWORD, ...extra });

describe('cuentas y sesiones', () => {
  let api: TestApp;
  before(async () => { api = await startTestApp(); });
  after(async () => { await api.close(); });

  describe('registro', () => {
    it('crea la cuenta, devuelve token de acceso y pone el refresh en una cookie HttpOnly (web)', async () => {
      const reply = await api.request('/auth/register', { method: 'POST', body: credentials('Web@Example.com') });
      assert.equal(reply.status, 201);
      assert.equal(reply.body.user.email, 'web@example.com');
      assert.ok(reply.body.accessToken);
      assert.equal(reply.body.refreshToken, undefined, 'el refresh token de la web no va en el cuerpo');
      const cookie = reply.cookies[0];
      assert.match(cookie, /^motoapp_rt=.+; HttpOnly; SameSite=Strict; Path=\/api\/auth; Max-Age=2592000$/);
    });

    it('no guarda la contraseña en claro: usa Argon2id', async () => {
      const { rows } = await api.sql(`SELECT password_hash FROM users WHERE email = 'web@example.com'`);
      assert.match(rows[0].password_hash, /^\$argon2id\$/);
      assert.ok(!rows[0].password_hash.includes(PASSWORD));
    });

    it('rechaza un correo repetido aunque cambien las mayúsculas', async () => {
      const reply = await api.request('/auth/register', { method: 'POST', body: credentials('WEB@example.com') });
      assert.equal(reply.status, 409);
      assert.equal(reply.body.code, 'email_in_use');
    });

    it('valida correo y contraseña, indicando el campo', async () => {
      const short = await api.request('/auth/register', { method: 'POST', body: { email: 'a@b.com', password: 'corta' } });
      assert.equal(short.status, 400);
      assert.equal(short.body.errors[0].field, 'password');
      const bad = await api.request('/auth/register', { method: 'POST', body: credentials('no-es-correo') });
      assert.equal(bad.status, 400);
      assert.equal(bad.body.errors[0].field, 'email');
    });
  });

  describe('inicio de sesión', () => {
    before(async () => {
      await api.request('/auth/register', { method: 'POST', body: credentials('login@example.com') });
    });

    it('entra con las credenciales correctas', async () => {
      const reply = await api.request('/auth/login', { method: 'POST', body: credentials('LOGIN@example.com') });
      assert.equal(reply.status, 200);
      assert.ok(reply.body.accessToken);
    });

    it('da el mismo error con clave incorrecta que con correo inexistente', async () => {
      const wrongPassword = await api.request('/auth/login', {
        method: 'POST',
        body: { email: 'login@example.com', password: 'otra-clave-larga' },
      });
      const unknownEmail = await api.request('/auth/login', { method: 'POST', body: credentials('nadie@example.com') });
      assert.equal(wrongPassword.status, 401);
      assert.equal(unknownEmail.status, 401);
      assert.deepEqual(wrongPassword.body, unknownEmail.body);
    });
  });

  describe('GET /auth/me', () => {
    it('devuelve al usuario con un token válido', async () => {
      const { body } = await api.request('/auth/register', { method: 'POST', body: credentials('me@example.com') });
      const reply = await api.request('/auth/me', { token: body.accessToken });
      assert.equal(reply.status, 200);
      assert.equal(reply.body.user.email, 'me@example.com');
    });

    it('rechaza peticiones sin token o con un token falso', async () => {
      assert.equal((await api.request('/auth/me')).status, 401);
      assert.equal((await api.request('/auth/me', { token: 'esto.no.es.un.jwt' })).status, 401);
    });
  });

  describe('refresh token', () => {
    it('web: rota la cookie y la anterior deja de servir', async () => {
      const first = await api.request('/auth/register', { method: 'POST', body: credentials('rota@example.com') });
      const cookie1 = cookiePair(first.cookies[0]);

      const second = await api.request('/auth/refresh', { method: 'POST', cookie: cookie1 });
      assert.equal(second.status, 200);
      assert.equal(second.body.user.email, 'rota@example.com');
      const cookie2 = cookiePair(second.cookies[0]);
      assert.notEqual(cookie1, cookie2);

      const replay = await api.request('/auth/refresh', { method: 'POST', cookie: cookie1 });
      assert.equal(replay.status, 401);
      const ok = await api.request('/auth/refresh', { method: 'POST', cookie: cookie2 });
      assert.equal(ok.status, 200);
    });

    it('móvil: el refresh token viaja en el cuerpo y no se usa cookie', async () => {
      const first = await api.request('/auth/register', {
        method: 'POST',
        body: credentials('movil@example.com', { client: 'mobile' }),
      });
      assert.ok(first.body.refreshToken);
      assert.equal(first.cookies.length, 0);
      const second = await api.request('/auth/refresh', { method: 'POST', body: { refreshToken: first.body.refreshToken } });
      assert.equal(second.status, 200);
      assert.ok(second.body.refreshToken);
      assert.notEqual(second.body.refreshToken, first.body.refreshToken);
    });

    it('reutilizar un token ya rotado (pasado el margen) cierra toda la sesión', async () => {
      const first = await api.request('/auth/register', {
        method: 'POST',
        body: credentials('robo@example.com', { client: 'mobile' }),
      });
      const stolen = first.body.refreshToken;
      const second = await api.request('/auth/refresh', { method: 'POST', body: { refreshToken: stolen } });
      // Simula que pasó más tiempo que el margen de tolerancia.
      await api.sql(`UPDATE refresh_tokens SET used_at = now() - interval '1 minute' WHERE used_at IS NOT NULL`);

      const attack = await api.request('/auth/refresh', { method: 'POST', body: { refreshToken: stolen } });
      assert.equal(attack.status, 401);
      const legit = await api.request('/auth/refresh', { method: 'POST', body: { refreshToken: second.body.refreshToken } });
      assert.equal(legit.status, 401, 'el token legítimo también queda revocado');
    });

    it('reutilizar un token recién rotado solo se rechaza, sin cerrar la sesión (carrera entre pestañas)', async () => {
      const first = await api.request('/auth/register', {
        method: 'POST',
        body: credentials('carrera@example.com', { client: 'mobile' }),
      });
      const second = await api.request('/auth/refresh', { method: 'POST', body: { refreshToken: first.body.refreshToken } });
      const late = await api.request('/auth/refresh', { method: 'POST', body: { refreshToken: first.body.refreshToken } });
      assert.equal(late.status, 401);
      const still = await api.request('/auth/refresh', { method: 'POST', body: { refreshToken: second.body.refreshToken } });
      assert.equal(still.status, 200);
    });

    it('rechaza un token vencido, uno inventado y la falta de token', async () => {
      const first = await api.request('/auth/register', {
        method: 'POST',
        body: credentials('vence@example.com', { client: 'mobile' }),
      });
      await api.sql(`UPDATE refresh_tokens SET expires_at = now() - interval '1 second'`);
      assert.equal((await api.request('/auth/refresh', { method: 'POST', body: { refreshToken: first.body.refreshToken } })).status, 401);
      assert.equal((await api.request('/auth/refresh', { method: 'POST', body: { refreshToken: 'inventado' } })).status, 401);
      assert.equal((await api.request('/auth/refresh', { method: 'POST' })).status, 401);
    });

    it('en la base solo se guarda el hash del token', async () => {
      const first = await api.request('/auth/register', {
        method: 'POST',
        body: credentials('hash@example.com', { client: 'mobile' }),
      });
      const { rows } = await api.sql('SELECT token_hash FROM refresh_tokens WHERE token_hash = $1', [first.body.refreshToken]);
      assert.equal(rows.length, 0);
    });
  });

  describe('cierre de sesión', () => {
    it('revoca la sesión y borra la cookie', async () => {
      const first = await api.request('/auth/register', { method: 'POST', body: credentials('salir@example.com') });
      const cookie = cookiePair(first.cookies[0]);
      const out = await api.request('/auth/logout', { method: 'POST', cookie });
      assert.equal(out.status, 204);
      assert.match(out.cookies[0], /Max-Age=0/);
      assert.equal((await api.request('/auth/refresh', { method: 'POST', cookie })).status, 401);
    });

    it('no falla si no había sesión', async () => {
      assert.equal((await api.request('/auth/logout', { method: 'POST' })).status, 204);
    });
  });
});

describe('registro desactivado', () => {
  let api: TestApp;
  before(async () => { api = await startTestApp({ ALLOW_REGISTRATION: 'false' }); });
  after(async () => { await api.close(); });

  it('responde 403', async () => {
    const reply = await api.request('/auth/register', { method: 'POST', body: credentials('nuevo@example.com') });
    assert.equal(reply.status, 403);
    assert.equal(reply.body.code, 'registration_disabled');
  });
});

describe('límite de intentos', () => {
  let api: TestApp;
  before(async () => { api = await startTestApp({ AUTH_ATTEMPTS_PER_MINUTE: '3' }); });
  after(async () => { await api.close(); });

  it('bloquea el inicio de sesión tras 3 intentos por minuto', async () => {
    const attempt = () => api.request('/auth/login', { method: 'POST', body: credentials('x@example.com') });
    assert.equal((await attempt()).status, 401);
    assert.equal((await attempt()).status, 401);
    assert.equal((await attempt()).status, 401);
    const blocked = await attempt();
    assert.equal(blocked.status, 429);
    assert.equal(blocked.body.code, 'rate_limited');
  });
});
