import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation } from 'react-router-dom';
import { ApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { TextField } from '../components/Fields';
import { Shell } from '../components/Layout';

export function AuthPage({ mode }: { mode: 'login' | 'register' }) {
  const { state, login, register } = useAuth();
  const location = useLocation();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [repeat, setRepeat] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const isRegister = mode === 'register';

  if (state.status === 'authenticated') {
    return <Navigate to={(location.state as { from?: string } | null)?.from ?? '/'} replace />;
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError(undefined);
    const errors: Record<string, string> = {};
    if (isRegister && password !== repeat) errors.repeat = 'Las contraseñas no coinciden';
    if (isRegister && password.length < 10) errors.password = 'Usa al menos 10 caracteres';
    setFieldErrors(errors);
    if (Object.keys(errors).length > 0) return;

    setBusy(true);
    try {
      await (isRegister ? register(email, password) : login(email, password));
    } catch (e) {
      if (e instanceof ApiError) {
        setFieldErrors(Object.fromEntries(e.errors.map((x) => [x.field, x.message])));
        setError(e.errors.length > 0 ? undefined : e.message);
      } else {
        setError('No se pudo conectar con el servidor. Inténtalo de nuevo.');
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <Shell>
      <form className="tarjeta formulario-auth" onSubmit={(e) => void submit(e)} noValidate>
        <h1>{isRegister ? 'Crear cuenta' : 'Iniciar sesión'}</h1>
        <TextField label="Correo electrónico" type="email" autoComplete="email" required value={email}
          onChange={(e) => setEmail(e.target.value)} error={fieldErrors.email} />
        <TextField label="Contraseña" type="password" required value={password}
          autoComplete={isRegister ? 'new-password' : 'current-password'}
          onChange={(e) => setPassword(e.target.value)} error={fieldErrors.password}
          hint={isRegister ? 'Mínimo 10 caracteres' : undefined} />
        {isRegister && (
          <TextField label="Repite la contraseña" type="password" autoComplete="new-password" required
            value={repeat} onChange={(e) => setRepeat(e.target.value)} error={fieldErrors.repeat} />
        )}
        {error && <p className="campo-error" role="alert">{error}</p>}
        <button type="submit" className="btn" disabled={busy}>
          {busy ? 'Un momento…' : isRegister ? 'Crear cuenta' : 'Entrar'}
        </button>
        <p className="suave">
          {isRegister ? '¿Ya tienes cuenta? ' : '¿Aún no tienes cuenta? '}
          <Link to={isRegister ? '/login' : '/registro'} state={location.state}>
            {isRegister ? 'Inicia sesión' : 'Regístrate'}
          </Link>
        </p>
      </form>
    </Shell>
  );
}
