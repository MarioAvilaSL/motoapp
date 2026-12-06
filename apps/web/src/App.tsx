import { useCallback, useEffect, useState } from 'react';
import { fetchServerStatus, type ServerStatus } from './health';
import { applyTheme, loadTheme, type Theme } from './theme';

const MESSAGES: Record<ServerStatus, { text: string; className: string }> = {
  checking: { text: 'Comprobando…', className: 'suave' },
  ok: { text: 'API y base de datos funcionando', className: 'estado-ok' },
  'database-down': { text: 'La API responde, pero PostgreSQL no', className: 'estado-error' },
  unreachable: { text: 'No se puede conectar con la API', className: 'estado-error' },
};

export function App() {
  const [status, setStatus] = useState<ServerStatus>('checking');
  const [theme, setTheme] = useState<Theme>(loadTheme);

  const check = useCallback(async () => {
    setStatus('checking');
    setStatus(await fetchServerStatus());
  }, []);

  useEffect(() => { void check(); }, [check]);
  useEffect(() => applyTheme(theme), [theme]);

  return (
    <>
      <header className="barra">
        <div className="marca">Moto<span>App</span></div>
        <label>
          Tema{' '}
          <select value={theme} onChange={(e) => setTheme(e.target.value as Theme)}>
            <option value="system">Del sistema</option>
            <option value="light">Claro</option>
            <option value="dark">Oscuro</option>
          </select>
        </label>
      </header>
      <main>
        <h1>Estado del sistema</h1>
        <section className="tarjeta" aria-live="polite">
          <h2>Servidor</h2>
          <p className={MESSAGES[status].className}>{MESSAGES[status].text}</p>
          <button type="button" onClick={() => void check()} disabled={status === 'checking'}>
            Volver a comprobar
          </button>
        </section>
      </main>
    </>
  );
}
