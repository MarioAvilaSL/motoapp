import { useQueryClient } from '@tanstack/react-query';
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { api, type SessionData, type SessionUser } from '../api/client';

type AuthState =
  | { status: 'loading' }
  | { status: 'anonymous' }
  | { status: 'unreachable' }
  | { status: 'authenticated'; user: SessionUser };

interface AuthValue {
  state: AuthState;
  login(email: string, password: string): Promise<void>;
  register(email: string, password: string): Promise<void>;
  logout(): Promise<void>;
  retry(): void;
}

const AuthContext = createContext<AuthValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<AuthState>({ status: 'loading' });
  const queryClient = useQueryClient();

  const restore = useCallback(() => {
    setState({ status: 'loading' });
    api.refreshSession().then(
      (session) => setState(session ? { status: 'authenticated', user: session.user } : { status: 'anonymous' }),
      () => setState({ status: 'unreachable' }),
    );
  }, []);

  useEffect(() => {
    restore();
    return api.onSessionLost(() => {
      queryClient.clear();
      setState({ status: 'anonymous' });
    });
  }, [restore, queryClient]);

  const value = useMemo<AuthValue>(() => {
    const enter = async (path: '/auth/login' | '/auth/register', email: string, password: string) => {
      const session = await api.request<SessionData>(path, { method: 'POST', body: { email, password, client: 'web' } });
      api.setAccessToken(session.accessToken);
      queryClient.clear();
      setState({ status: 'authenticated', user: session.user });
    };
    return {
      state,
      login: (email, password) => enter('/auth/login', email, password),
      register: (email, password) => enter('/auth/register', email, password),
      async logout() {
        try {
          await api.request<void>('/auth/logout', { method: 'POST' });
        } finally {
          api.setAccessToken(null);
          queryClient.clear();
          setState({ status: 'anonymous' });
        }
      },
      retry: restore,
    };
  }, [state, queryClient, restore]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthValue {
  const value = useContext(AuthContext);
  if (!value) throw new Error('useAuth debe usarse dentro de AuthProvider');
  return value;
}
