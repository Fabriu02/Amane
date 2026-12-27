import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Bell,
  Compass,
  FlaskConical,
  Inbox,
  ListChecks,
  LogIn,
  LogOut,
  Newspaper,
  Settings,
  Sparkles,
  Users,
} from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { api } from '../api/client';
import { mockStateControls } from '../api/mockApi';
import { useAuth } from '../auth/AuthContext';

export function Layout({ children }: { children: ReactNode }) {
  const { user, mockMode, loginWithOidc, enableMockDemo, logout, refreshUser } = useAuth();
  const queryClient = useQueryClient();
  const [showSimMenu, setShowSimMenu] = useState(false);

  const { data: notifPage } = useQuery({
    queryKey: ['notifications-badge'],
    queryFn: () => api.getNotifications(true),
    enabled: user?.accountStatus === 'ACTIVE',
    refetchInterval: 30_000,
  });

  const unreadCount = notifPage?.unreadCount ?? 0;

  const navLinkClass = ({ isActive }: { isActive: boolean }) =>
    `flex items-center gap-2 rounded-lg px-3 py-1.5 text-sm font-medium transition-colors ${
      isActive
        ? 'bg-indigo-500/15 text-indigo-300'
        : 'text-zinc-400 hover:bg-zinc-800/70 hover:text-zinc-100'
    }`;

  return (
    <div className="min-h-screen bg-zinc-950 text-zinc-100">
      <header className="sticky top-0 z-40 border-b border-zinc-800/80 bg-zinc-950/85 backdrop-blur-md">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4">
          <div className="flex items-center gap-6">
            <Link to="/" className="flex items-center gap-2 font-display text-lg font-bold tracking-tight text-white">
              <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-gradient-to-br from-indigo-500 to-violet-600 text-sm font-bold text-white shadow-sm">
                A
              </span>
              Amane
            </Link>

            <nav className="hidden items-center gap-1 md:flex">
              <NavLink to="/" end className={navLinkClass}>
                <Compass className="h-4 w-4" />
                Explorar
              </NavLink>
              {user?.accountStatus === 'ACTIVE' && (
                <>
                  <NavLink to="/list" className={navLinkClass}>
                    <ListChecks className="h-4 w-4" />
                    Mi Lista
                  </NavLink>
                  <NavLink to="/inbox" className={navLinkClass}>
                    <Inbox className="h-4 w-4" />
                    Buzón
                  </NavLink>
                  <NavLink to="/discovery" className={navLinkClass}>
                    <Sparkles className="h-4 w-4" />
                    Afinidad
                  </NavLink>
                  <NavLink to="/news" className={navLinkClass}>
                    <Newspaper className="h-4 w-4" />
                    Novedades
                  </NavLink>
                  <NavLink to="/friends" className={navLinkClass}>
                    <Users className="h-4 w-4" />
                    Amigos
                  </NavLink>
                </>
              )}
            </nav>
          </div>

          <div className="flex items-center gap-2">
            {mockMode && (
              <div className="relative">
                <button
                  onClick={() => setShowSimMenu((v) => !v)}
                  className="flex items-center gap-1.5 rounded-full border border-amber-500/40 bg-amber-500/10 px-3 py-1 text-xs font-medium text-amber-300 hover:bg-amber-500/20"
                >
                  <FlaskConical className="h-3.5 w-3.5" />
                  Modo Demo
                </button>
                {showSimMenu && (
                  <div className="absolute right-0 mt-2 w-64 rounded-xl border border-zinc-800 bg-zinc-900 p-2 shadow-xl">
                    <p className="px-2 py-1 text-xs font-semibold uppercase tracking-wider text-zinc-500">
                      Simular estados (Mockup)
                    </p>
                    <button
                      onClick={async () => {
                        mockStateControls.setAccountStatus('PENDING_ONBOARDING');
                        await refreshUser();
                        setShowSimMenu(false);
                      }}
                      className="w-full rounded-lg px-2.5 py-1.5 text-left text-xs text-zinc-300 hover:bg-zinc-800"
                    >
                      Probar Onboarding (RN-016 / RN-018)
                    </button>
                    <button
                      onClick={async () => {
                        mockStateControls.setAccountStatus('PENDING_DELETION');
                        await refreshUser();
                        setShowSimMenu(false);
                      }}
                      className="w-full rounded-lg px-2.5 py-1.5 text-left text-xs text-zinc-300 hover:bg-zinc-800"
                    >
                      Probar Reactivación 30d (RN-021)
                    </button>
                    <button
                      onClick={async () => {
                        mockStateControls.setCatalogDegraded(!mockStateControls.getCatalogDegraded());
                        await queryClient.invalidateQueries();
                        setShowSimMenu(false);
                      }}
                      className="w-full rounded-lg px-2.5 py-1.5 text-left text-xs text-zinc-300 hover:bg-zinc-800"
                    >
                      Alternar AniList degradado ({mockStateControls.getCatalogDegraded() ? 'ON' : 'OFF'})
                    </button>
                  </div>
                )}
              </div>
            )}

            {user?.accountStatus === 'ACTIVE' ? (
              <>
                <Link
                  to="/notifications"
                  className="relative rounded-lg p-2 text-zinc-400 hover:bg-zinc-800 hover:text-zinc-100"
                  title="Notificaciones"
                >
                  <Bell className="h-4 w-4" />
                  {unreadCount > 0 && (
                    <span className="absolute right-1 top-1 flex h-4 min-w-4 items-center justify-center rounded-full bg-indigo-500 px-1 text-[10px] font-bold text-white">
                      {unreadCount}
                    </span>
                  )}
                </Link>
                <Link
                  to="/settings"
                  className="flex items-center gap-2 rounded-lg border border-zinc-800 bg-zinc-900 px-2.5 py-1.5 text-xs font-medium text-zinc-200 hover:border-zinc-700"
                >
                  <Settings className="h-3.5 w-3.5 text-zinc-400" />
                  <span>@{user.username}</span>
                </Link>
                <button
                  onClick={() => void logout()}
                  className="rounded-lg p-2 text-zinc-400 hover:bg-zinc-800 hover:text-rose-400"
                  title="Cerrar sesión"
                >
                  <LogOut className="h-4 w-4" />
                </button>
              </>
            ) : !user ? (
              <div className="flex items-center gap-2">
                <button
                  onClick={() => void enableMockDemo()}
                  className="flex items-center gap-1.5 rounded-lg border border-zinc-700 bg-zinc-900 px-3 py-1.5 text-xs font-medium text-zinc-200 hover:border-indigo-500/60 hover:text-white"
                >
                  <FlaskConical className="h-3.5 w-3.5 text-amber-400" />
                  Probar Mockup
                </button>
                <button
                  onClick={() => void loginWithOidc()}
                  className="flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-indigo-500"
                >
                  <LogIn className="h-3.5 w-3.5" />
                  Iniciar sesión (OIDC)
                </button>
              </div>
            ) : null}
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-4 py-8">{children}</main>
    </div>
  );
}
