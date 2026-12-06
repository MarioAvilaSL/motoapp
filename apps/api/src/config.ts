export interface AppConfig {
  databaseUrl: string;
  port: number;
  host: string;
}

/** Lee la configuración del entorno y falla al arrancar si falta algo obligatorio. */
export function loadConfig(env: NodeJS.ProcessEnv = process.env): AppConfig {
  const databaseUrl = env.DATABASE_URL;
  if (!databaseUrl) {
    throw new Error('Falta DATABASE_URL. Copia apps/api/.env.example como apps/api/.env');
  }
  const port = Number(env.PORT ?? 3000);
  if (!Number.isInteger(port) || port < 1 || port > 65535) {
    throw new Error(`PORT no es válido: ${env.PORT}`);
  }
  return { databaseUrl, port, host: env.HOST ?? '127.0.0.1' };
}
