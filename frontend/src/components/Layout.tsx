import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, Compass, ListChecks, LogOut, Settings, Sparkles, User, Users } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Link, NavLink, useLocation } from 'react-router-dom';
import { api, isDemoAllowed } from '../api/client';
import { mockStateControls } from '../api/mockApi';
import { useAuth } from '../auth/AuthContext';
import { useI18n } from '../i18n/I18nContext';
import { Button } from './ui';

export function Layout({ children }: { children: ReactNode }) {
  const { user, mockMode, loginWithOidc, enableMockDemo, logout, refreshUser } = useAuth();
  const { lang, setLang, titlePref, setTitlePref, t } = useI18n();
  const queryClient = useQueryClient();
  const location = useLocation();
  const [showSimMenu, setShowSimMenu] = useState(false);

  const isActiveUser = user?.accountStatus === 'ACTIVE';

  const { data: notifPage } = useQuery({
    queryKey: ['notifications-badge'],
    queryFn: () => api.getNotifications(true),
    enabled: isActiveUser,
    refetchInterval: 30_000,
  });

  const unreadCount = notifPage?.unreadCount ?? 0;
  const isDiscoverActive = location.pathname.startsWith('/discovery') || location.pathname.startsWith('/news');
  const isCommunityActive = location.pathname.startsWith('/inbox') || location.pathname.startsWith('/friends');
  const isProfileActive = location.pathname.startsWith('/profile') || location.pathname.startsWith('/settings');

  const desktopItemClass = (active: boolean) =>
    `flex h-16 items-center border-b-2 px-2 text-xs font-medium transition-colors duration-150 ${
      active ? 'border-[#E11D48] font-semibold text-white' : 'border-transparent text-zinc-400 hover:text-zinc-100'
    }`;

  const mobileItemClass = (active: boolean) =>
    `flex min-h-14 flex-1 flex-col items-center justify-center gap-1 border-t-2 px-1 text-[11px] font-medium transition-colors ${
      active ? 'border-[#E11D48] text-white' : 'border-transparent text-zinc-400 hover:text-zinc-100'
    }`;

  return (
    <div className="min-h-screen bg-[#09090B] text-[#FAFAFA]">
      <header className="sticky top-0 z-40 border-b border-zinc-800/90 bg-[#09090B]/95 backdrop-blur-md">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4 sm:px-8">
          <div className="flex items-center gap-8">
            <Link
              to="/"
              className="flex min-h-10 items-center gap-2 font-display text-sm font-bold uppercase tracking-[0.18em] text-white"
            >
              <span className="inline-block h-2 w-2 bg-[#E11D48]" aria-hidden="true" />
              <span>Amane</span>
            </Link>

            {/* Regla DdS Componentes de Navegación (pág. 12) + Ley de Hick: 4 destinos globales claros */}
            <nav className="hidden items-center gap-6 md:flex" aria-label="Navegación principal">
              <NavLink to="/" end className={({ isActive }) => desktopItemClass(isActive)}>
                {t.explore}
              </NavLink>
              {isActiveUser && (
                <>
                  <NavLink to="/list" className={({ isActive }) => desktopItemClass(isActive)}>
                    {t.myList}
                  </NavLink>
                  <Link
                    to="/discovery"
                    aria-current={isDiscoverActive ? 'page' : undefined}
                    className={desktopItemClass(isDiscoverActive)}
                  >
                    {t.discoverNav}
                  </Link>
                  <Link
                    to="/inbox"
                    aria-current={isCommunityActive ? 'page' : undefined}
                    className={desktopItemClass(isCommunityActive)}
                  >
                    {t.communityNav}
                  </Link>
                </>
              )}
            </nav>
          </div>

          <div className="flex items-center gap-2 sm:gap-3">
            <div
              role="group"
              aria-label="Preferencias de idioma y títulos"
              className="flex items-center divide-x divide-zinc-800 rounded-[4px] border border-zinc-800 bg-[#111114] font-mono text-[11px] uppercase tracking-wider"
            >
              <button
                type="button"
                onClick={() => {
                  setLang(lang === 'es' ? 'en' : 'es');
                  void queryClient.invalidateQueries({ queryKey: ['discovery'] });
                }}
                className="min-h-8 px-2.5 text-zinc-300 transition-colors hover:bg-zinc-900 hover:text-white active:scale-95"
                title={lang === 'es' ? 'Cambiar interfaz a inglés' : 'Switch interface to Spanish'}
              >
                {lang}
              </button>
              <button
                type="button"
                onClick={() => setTitlePref(titlePref === 'ROMAJI' ? 'ENGLISH' : 'ROMAJI')}
                className="min-h-8 px-2.5 text-zinc-300 transition-colors hover:bg-zinc-900 hover:text-white active:scale-95"
                title={
                  titlePref === 'ROMAJI'
                    ? 'Mostrando títulos originales (Romaji). Clic para inglés'
                    : 'Mostrando títulos en inglés. Clic para original (Romaji)'
                }
              >
                {titlePref === 'ROMAJI' ? 'ROM' : 'ENG'}
              </button>
            </div>

            {isDemoAllowed() && mockMode && (
              <div className="relative">
                <Button variant="secondary" size="sm" onClick={() => setShowSimMenu((v) => !v)}>
                  DEMO
                </Button>
                {showSimMenu && (
                  <div className="absolute right-0 mt-2 w-60 rounded-[4px] border border-zinc-800 bg-[#111114] p-2 shadow-2xl">
                    <button
                      type="button"
                      onClick={async () => {
                        mockStateControls.setAccountStatus('PENDING_ONBOARDING');
                        await refreshUser();
                        setShowSimMenu(false);
                      }}
                      className="min-h-9 w-full rounded-[3px] px-3 py-1.5 text-left text-xs text-zinc-300 hover:bg-zinc-800"
                    >
                      Simular alta inicial
                    </button>
                    <button
                      type="button"
                      onClick={async () => {
                        mockStateControls.setAccountStatus('PENDING_DELETION');
                        await refreshUser();
                        setShowSimMenu(false);
                      }}
                      className="min-h-9 w-full rounded-[3px] px-3 py-1.5 text-left text-xs text-zinc-300 hover:bg-zinc-800"
                    >
                      Simular baja programada
                    </button>
                    <button
                      type="button"
                      onClick={async () => {
                        mockStateControls.setCatalogDegraded(!mockStateControls.getCatalogDegraded());
                        await queryClient.invalidateQueries();
                        setShowSimMenu(false);
                      }}
                      className="min-h-9 w-full rounded-[3px] px-3 py-1.5 text-left text-xs text-zinc-300 hover:bg-zinc-800"
                    >
                      Catálogo sin conexión ({mockStateControls.getCatalogDegraded() ? 'ON' : 'OFF'})
                    </button>
                  </div>
                )}
              </div>
            )}

            {isActiveUser ? (
              <div className="flex items-center gap-1 border-l border-zinc-800 pl-2 sm:pl-3">
                <Link
                  to="/notifications"
                  aria-label={
                    unreadCount > 0 ? `Notificaciones (${unreadCount} sin leer)` : 'Notificaciones'
                  }
                  className="relative inline-flex min-h-10 min-w-10 items-center justify-center rounded-[4px] text-zinc-300 transition-colors hover:bg-zinc-900 hover:text-white"
                  title="Notificaciones"
                >
                  <Bell className="h-4 w-4" />
                  {unreadCount > 0 && (
                    <span className="absolute right-1 top-1 flex h-4 min-w-4 items-center justify-center rounded-[3px] bg-[#E11D48] px-1 font-mono text-[10px] font-bold text-white">
                      {unreadCount}
                    </span>
                  )}
                </Link>
                <Link
                  to="/profile"
                  className="hidden min-h-10 items-center rounded-[4px] px-2.5 font-mono text-xs text-zinc-200 transition-colors hover:bg-zinc-900 hover:text-white sm:inline-flex"
                  title={t.profile}
                >
                  @{user.username}
                </Link>
                <Link
                  to="/settings"
                  aria-label="Ajustes y privacidad"
                  className="inline-flex min-h-10 min-w-10 items-center justify-center rounded-[4px] text-zinc-300 transition-colors hover:bg-zinc-900 hover:text-white"
                  title="Ajustes y privacidad"
                >
                  <Settings className="h-4 w-4" />
                </Link>
                <button
                  type="button"
                  onClick={() => void logout()}
                  aria-label="Cerrar sesión"
                  className="inline-flex min-h-10 min-w-10 items-center justify-center rounded-[4px] text-zinc-400 transition-colors hover:bg-zinc-900 hover:text-rose-400 active:scale-95"
                  title="Cerrar sesión"
                >
                  <LogOut className="h-4 w-4" />
                </button>
              </div>
            ) : !user ? (
              <div className="flex items-center gap-2 border-l border-zinc-800 pl-3">
                {isDemoAllowed() && (
                  <Button variant="tertiary" size="sm" onClick={() => void enableMockDemo()}>
                    Demo
                  </Button>
                )}
                <Button variant="primary" size="sm" onClick={() => void loginWithOidc()}>
                  Iniciar sesión
                </Button>
              </div>
            ) : null}
          </div>
        </div>
      </header>

      {/* Escala 8pt: 32px/48px padding vertical, 16px/32px horizontal, grid 12 columnas */}
      <main className="mx-auto max-w-6xl px-4 pb-24 pt-8 sm:px-8 md:pb-16 md:pt-10">{children}</main>

      {/* Mobile First + Ley de Fitts: 5 objetivos táctiles >= 56px de alto */}
      {isActiveUser && (
        <nav
          aria-label="Navegación móvil"
          className="fixed inset-x-0 bottom-0 z-40 flex items-center justify-around border-t border-zinc-800 bg-[#09090B]/95 backdrop-blur-md md:hidden"
        >
          <NavLink to="/" end className={({ isActive }) => mobileItemClass(isActive)}>
            <Compass className="h-4 w-4" />
            <span>{t.explore}</span>
          </NavLink>
          <NavLink to="/list" className={({ isActive }) => mobileItemClass(isActive)}>
            <ListChecks className="h-4 w-4" />
            <span>{t.myList}</span>
          </NavLink>
          <Link to="/discovery" className={mobileItemClass(isDiscoverActive)}>
            <Sparkles className="h-4 w-4" />
            <span>{t.discoverNav}</span>
          </Link>
          <Link to="/inbox" className={mobileItemClass(isCommunityActive)}>
            <Users className="h-4 w-4" />
            <span>{t.communityNav}</span>
          </Link>
          <Link to="/profile" className={mobileItemClass(isProfileActive)}>
            <User className="h-4 w-4" />
            <span>{t.profile}</span>
          </Link>
        </nav>
      )}
    </div>
  );
}
