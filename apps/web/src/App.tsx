import { Link } from 'react-router-dom';
import { Route, Routes } from 'react-router-dom';
import { AppLayout } from './components/Layout';
import { AuthPage } from './pages/AuthPage';
import { MaintenancePage } from './pages/MaintenancePage';
import { MotorcycleFormPage } from './pages/MotorcycleFormPage';
import { MotorcyclesPage } from './pages/MotorcyclesPage';
import { RequireAuth } from './pages/RequireAuth';

function NotFound() {
  return (
    <section className="tarjeta">
      <h1>Página no encontrada</h1>
      <Link to="/" className="btn">Volver a mis motos</Link>
    </section>
  );
}

export function App() {
  return (
    <Routes>
      <Route path="/login" element={<AuthPage mode="login" />} />
      <Route path="/registro" element={<AuthPage mode="register" />} />
      <Route element={<RequireAuth />}>
        <Route element={<AppLayout />}>
          <Route index element={<MotorcyclesPage />} />
          <Route path="motos/nueva" element={<MotorcycleFormPage />} />
          <Route path="motos/:id" element={<MotorcycleFormPage />} />
          <Route path="motos/:id/mantenimiento" element={<MaintenancePage />} />
          <Route path="*" element={<NotFound />} />
        </Route>
      </Route>
    </Routes>
  );
}
