import { useEffect, useState } from 'react';
import { Link, Outlet } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { fetchServerStatus, type ServerStatus } from '../health';
import { applyTheme, loadTheme, type Theme } from '../theme';
import { Marca } from './Marca';

const STATUS_TEXT: Record<ServerStatus, string> = {
  checking: 'Comprobando servidor…',
  ok: 'Servidor conectado',
  'database-down': 'Servidor sin base de datos',
  unreachable: 'Sin conexión con el servidor',
};

export function ThemeSelect() {
  const [theme, setTheme] = useState<Theme>(loadTheme);
  useEffect(() => applyTheme(theme), [theme]);
  return (
    <label className="tema">
      <span className="solo-lectores">Tema</span>
      <select value={theme} onChange={(e) => setTheme(e.target.value as Theme)}>
        <option value="system">Tema del sistema</option>
        <option value="light">Claro</option>
        <option value="dark">Oscuro</option>
      </select>
    </label>
  );
}

function ServerStatusLine() {
  const [status, setStatus] = useState<ServerStatus>('checking');
  useEffect(() => { void fetchServerStatus().then(setStatus); }, []);
  return (
    <p className={`pie ${status === 'ok' ? 'estado-ok' : status === 'checking' ? 'suave' : 'estado-error'}`} aria-live="polite">
      {STATUS_TEXT[status]}
    </p>
  );
}

/** Estructura común de todas las pantallas. Con `user`, muestra el menú de la cuenta. */
export function Shell({ children }: { children: React.ReactNode }) {
  const { state, logout } = useAuth();
  return (
    <>
      <header className="barra">
        <Link to="/" className="enlace-marca" aria-label="MotoApp, inicio"><Marca /></Link>
        <div className="barra-derecha">
          <ThemeSelect />
          {state.status === 'authenticated' && (
            <>
              <span className="suave correo">{state.user.email}</span>
              <button type="button" className="btn btn-secundario" onClick={() => void logout()}>Salir</button>
            </>
          )}
        </div>
      </header>
      <main>{children}</main>
      <footer><ServerStatusLine /></footer>
    </>
  );
}

export function AppLayout() {
  return <Shell><Outlet /></Shell>;
}
