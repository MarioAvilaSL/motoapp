export type ServerStatus = 'checking' | 'ok' | 'database-down' | 'unreachable';

export async function fetchServerStatus(fetcher: typeof fetch = fetch): Promise<ServerStatus> {
  try {
    const response = await fetcher('/api/health', { signal: AbortSignal.timeout(5000) });
    if (response.ok) return 'ok';
    // 503 con cuerpo propio = la API vive pero PostgreSQL no. Otro error = API inaccesible.
    const body = (await response.json()) as { database?: string };
    return body.database === 'down' ? 'database-down' : 'unreachable';
  } catch {
    return 'unreachable';
  }
}
