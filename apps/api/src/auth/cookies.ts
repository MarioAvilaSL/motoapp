import { REFRESH_TOKEN_DAYS } from './token.service.js';

export const REFRESH_COOKIE = 'motoapp_rt';
const PATH = '/api/auth';

export function readCookie(header: string | undefined, name: string): string | undefined {
  if (!header) return undefined;
  for (const part of header.split(';')) {
    const index = part.indexOf('=');
    if (index > 0 && part.slice(0, index).trim() === name) return part.slice(index + 1).trim();
  }
  return undefined;
}

// HttpOnly: el JavaScript de la página no puede leerla. SameSite=Strict + Path acotado: solo viaja a /api/auth desde este sitio.
function build(value: string, maxAge: number, production: boolean): string {
  return `${REFRESH_COOKIE}=${value}; HttpOnly; SameSite=Strict; Path=${PATH}; Max-Age=${maxAge}${production ? '; Secure' : ''}`;
}

export const refreshCookie = (token: string, production: boolean) =>
  build(token, REFRESH_TOKEN_DAYS * 24 * 60 * 60, production);

export const clearRefreshCookie = (production: boolean) => build('', 0, production);
