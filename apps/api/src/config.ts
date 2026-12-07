export interface AppConfig {
  databaseUrl: string;
  /** Esquema de PostgreSQL a usar. Solo lo cambian las pruebas, para no tocar tus datos. */
  databaseSchema: string | undefined;
  port: number;
  host: string;
  jwtSecret: string;
  allowRegistration: boolean;
  production: boolean;
  authAttemptsPerMinute: number;
}

export const CONFIG = Symbol('CONFIG');

function integer(name: string, raw: string | undefined, fallback: number, min: number, max: number): number {
  const value = raw === undefined || raw === '' ? fallback : Number(raw);
  if (!Number.isInteger(value) || value < min || value > max) {
    throw new Error(`${name} no es válido: ${raw}`);
  }
  return value;
}

/** Lee la configuración del entorno y falla al arrancar si falta algo obligatorio. */
export function loadConfig(env: NodeJS.ProcessEnv = process.env): AppConfig {
  const databaseUrl = env.DATABASE_URL;
  if (!databaseUrl) {
    throw new Error('Falta DATABASE_URL. Copia apps/api/.env.example como apps/api/.env');
  }
  const jwtSecret = env.JWT_SECRET;
  if (!jwtSecret || jwtSecret.length < 32) {
    throw new Error(
      'Falta JWT_SECRET (mínimo 32 caracteres) en apps/api/.env. ' +
        'Genera uno con: node -e "console.log(require(\'crypto\').randomBytes(48).toString(\'base64url\'))"',
    );
  }
  const schema = env.DATABASE_SCHEMA;
  if (schema !== undefined && !/^[a-z_][a-z0-9_]{0,62}$/.test(schema)) {
    throw new Error(`DATABASE_SCHEMA no es válido: ${schema}`);
  }
  const allow = env.ALLOW_REGISTRATION ?? 'true';
  if (allow !== 'true' && allow !== 'false') {
    throw new Error(`ALLOW_REGISTRATION debe ser true o false: ${allow}`);
  }
  return {
    databaseUrl,
    databaseSchema: schema,
    port: integer('PORT', env.PORT, 3000, 1, 65535),
    host: env.HOST ?? '127.0.0.1',
    jwtSecret,
    allowRegistration: allow === 'true',
    production: env.NODE_ENV === 'production',
    authAttemptsPerMinute: integer('AUTH_ATTEMPTS_PER_MINUTE', env.AUTH_ATTEMPTS_PER_MINUTE, 10, 1, 100000),
  };
}
