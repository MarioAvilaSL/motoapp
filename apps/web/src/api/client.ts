export interface FieldError {
  field: string;
  message: string;
}

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly errors: FieldError[] = [],
    /** En un conflicto de versión, el estado actual guardado en el servidor. */
    readonly current?: unknown,
  ) {
    super(message);
  }
}

export interface SessionUser {
  id: string;
  email: string;
}

export interface SessionData {
  user: SessionUser;
  accessToken: string;
}

type Fetcher = typeof fetch;

async function toApiError(response: Response): Promise<ApiError> {
  try {
    const body = (await response.json()) as {
      code?: string;
      message?: string;
      errors?: FieldError[];
      current?: unknown;
    };
    return new ApiError(
      response.status,
      body.code ?? 'error',
      body.message ?? 'Algo salió mal.',
      body.errors ?? [],
      body.current,
    );
  } catch {
    return new ApiError(response.status, 'error', `El servidor respondió con un error (${response.status}).`);
  }
}

/** Ejecuta `work` de a una pestaña por vez, para que dos pestañas no roten el refresh token a la vez. */
function withTabLock<T>(work: () => Promise<T>): Promise<T> {
  const locks = typeof navigator !== 'undefined' ? navigator.locks : undefined;
  return locks ? locks.request('motoapp-refresh', work) : work();
}

/**
 * Cliente de la API. El token de acceso vive solo en memoria; la sesión se recupera con la
 * cookie HttpOnly del refresh token, que el JavaScript de la página no puede leer.
 */
export class ApiClient {
  private accessToken: string | null = null;
  private refreshing: Promise<SessionData | null> | null = null;
  private readonly lostListeners = new Set<() => void>();

  constructor(private readonly fetcher: Fetcher = (...args) => fetch(...args)) {}

  setAccessToken(token: string | null): void {
    this.accessToken = token;
  }

  /** Avisa cuando la sesión caducó y no se pudo renovar. Devuelve la función para dejar de escuchar. */
  onSessionLost(listener: () => void): () => void {
    this.lostListeners.add(listener);
    return () => this.lostListeners.delete(listener);
  }

  /**
   * Intenta recuperar la sesión con la cookie. Devuelve null si no hay sesión válida.
   * Lanza si no hay conexión con el servidor (para no confundirlo con "sesión cerrada").
   * Varias llamadas simultáneas comparten una sola petición.
   */
  refreshSession(): Promise<SessionData | null> {
    this.refreshing ??= withTabLock(async () => {
      const response = await this.fetcher('/api/auth/refresh', { method: 'POST' });
      if (!response.ok) {
        if (response.status >= 500 || response.status === 429) throw await toApiError(response);
        this.accessToken = null;
        return null;
      }
      const data = (await response.json()) as SessionData;
      this.accessToken = data.accessToken;
      return data;
    }).finally(() => {
      this.refreshing = null;
    });
    return this.refreshing;
  }

  async request<T>(path: string, init: { method?: string; body?: unknown } = {}): Promise<T> {
    const send = () =>
      this.fetcher(`/api${path}`, {
        method: init.method ?? 'GET',
        headers: {
          ...(init.body !== undefined ? { 'content-type': 'application/json' } : {}),
          ...(this.accessToken ? { authorization: `Bearer ${this.accessToken}` } : {}),
        },
        body: init.body !== undefined ? JSON.stringify(init.body) : undefined,
      });

    let response = await send();
    // El token de acceso dura 15 minutos: si venció, se renueva una vez y se repite la petición.
    if (response.status === 401 && !path.startsWith('/auth/')) {
      if (await this.refreshSession()) response = await send();
      else this.lostListeners.forEach((listener) => listener());
    }
    if (!response.ok) throw await toApiError(response);
    return response.status === 204 ? (undefined as T) : ((await response.json()) as T);
  }
}

export const api = new ApiClient();
