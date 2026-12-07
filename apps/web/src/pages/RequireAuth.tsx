import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { Shell } from '../components/Layout';

export function RequireAuth() {
  const { state, retry } = useAuth();
  const location = useLocation();

  if (state.status === 'loading') return <Shell><p className="suave" role="status">Cargando…</p></Shell>;
  if (state.status === 'unreachable') {
    return (
      <Shell>
        <section className="tarjeta">
          <h1>No hay conexión con el servidor</h1>
          <p className="suave">No se pudo comprobar tu sesión. Revisa que la API esté encendida.</p>
          <button type="button" className="btn" onClick={retry}>Reintentar</button>
        </section>
      </Shell>
    );
  }
  if (state.status === 'anonymous') return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  return <Outlet />;
}
