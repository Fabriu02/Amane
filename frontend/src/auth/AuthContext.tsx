import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';
import { api, getAccessToken, isMockMode, setAccessToken, setMockMode } from '../api/client';
import type { CurrentUserProfile } from '../api/types';
import { startOidcLogin } from './oidc';

interface AuthContextValue {
  user: CurrentUserProfile | null;
  loading: boolean;
  mockMode: boolean;
  refreshUser: () => Promise<void>;
  loginWithOidc: () => Promise<void>;
  enableMockDemo: () => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<CurrentUserProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [mockMode, setMockModeState] = useState(isMockMode());

  const refreshUser = useCallback(async () => {
    const activeMock = isMockMode();
    setMockModeState(activeMock);
    if (!activeMock && !getAccessToken()) {
      setUser(null);
      setLoading(false);
      return;
    }
    try {
      const profile = await api.getMe();
      setUser(profile);
    } catch {
      setAccessToken(null);
      setUser(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void refreshUser();
  }, [refreshUser]);

  const loginWithOidc = useCallback(async () => {
    setMockMode(false);
    setMockModeState(false);
    await startOidcLogin();
  }, []);

  const enableMockDemo = useCallback(async () => {
    setMockMode(true);
    setMockModeState(true);
    setLoading(true);
    await refreshUser();
  }, [refreshUser]);

  const logout = useCallback(async () => {
    try {
      await api.logout();
    } catch {
      // ignore stateless logout errors
    }
    setAccessToken(null);
    setMockMode(false);
    setMockModeState(false);
    setUser(null);
  }, []);

  return (
    <AuthContext.Provider value={{ user, loading, mockMode, refreshUser, loginWithOidc, enableMockDemo, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
