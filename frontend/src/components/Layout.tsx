import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, Compass, Inbox, ListChecks, LogOut, Newspaper, Settings, Sparkles, Users } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { api, isDemoAllowed } from '../api/client';
import { mockStateControls } from '../api/mockApi';
import { useAuth } from '../auth/AuthContext';
import { useI18n } from '../i18n/I18nContext';

export function Layout({ children }: { children: ReactNode }) {
  const { user, mockMode, loginWithOidc, enableMockDemo, logout, refreshUser } = useAuth();
  const { lang, setLang, titlePref, setTitlePref, t } = useI18n();
  const queryClient = useQueryClient();
  const [showSimMenu, setShowSimMenu] = useState(false);

  const isActiveUser = user?.accountStatus === 'ACTIVE';

  const { data: notifPage } = useQuery({
    queryKey: ['notifications-badge'],
    queryFn: () => api.getNotifications(true),
    enabled: isActiveUser,
    refetchInterval: 30_000,
  });

  const unreadCount = notifPage?.unreadCount ?? 0;

  const navLinkClass = ({ isActive }: { isActive: boolean }) =>
    `flex h-14 items-center border-b-2 px-1 text-[13px] font-medium transition-colors duration-150 ${
      isActive
        ? 'border-[#E11D48] text-white'
        : 'border-transparent text-zinc-400 hover:text-zinc-100'
    }`;

  const mobileLinkClass = ({ isActive }: { isActive: boolean }) =>
    `flex min-h-[52px] flex-1 flex-col items-center justify-center gap-1 border-t-2 text-[10px] font-medium transition-colors ${
      isActive ? 'border-[#E11D48] text-white' : 'border-transparent text-zinc-500 hover:text-zinc-200'
    }`;

  return (
    <div className="min-h-screen bg-[#09090B] text-[#FAFAFA]">
      <header className="sticky top-0 z-40 border-b border-zinc-800/90 bg-[#09090B]/95 backdrop-blur-md">
        <div className="mx-auto flex h-14 max-w-6xl items-center justify-between px-4 sm:px-6">
          <div className="flex items-center gap-8">
            <Link
              to="/"
              className="flex items-center gap-2 font-display text-sm font-bold uppercase tracking-[0.18em] text-white"
            >
              <span className="inline-block h-2 w-2 bg-[#E11D48]" aria-hidden="true" />
              <span>Amane</span>
            </Link>

            <nav className="hidden items-center gap-6 md:flex" aria-label="Navegación principal">
              <NavLink to="/" end className={navLinkClass}>
                {t.explore}
              </NavLink>
              {isActiveUser && (
                <>
                  <NavLink to="/list" className={navLinkClass}>
                    {t.myList}
                  </NavLink>
                  <NavLink to="/inbox" className={navLinkClass}>
                    {t.inbox}
                  </NavLink>
                  <NavLink to="/discovery" className={navLinkClass}>
                    {t.discovery}
                  </NavLink>
                  <NavLink to="/news" className={navLinkClass}>
                    {t.news}
                  </NavLink>
                  <NavLink to="/friends" className={navLinkClass}>
                    {t.friends}
                  </NavLink>
                </>
              )}
            </nav>
          </div>

          <div className="flex items-center gap-3">
            <div className="flex items-center divide-x divide-zinc-800 rounded border border-zinc-800 bg-[#111114] font-mono text-[10px] uppercase tracking-wider">
              <button
                onClick={() => {
                  setLang(lang === 'es' ? 'en' : 'es');
                  void queryClient.invalidateQueries({ queryKey: ['discovery'] });
                }}
                className="px-2 py-1 text-zinc-400 transition-colors hover:text-white"
                title="Idioma / Language (ADR-009)"
              >
                {lang}
              </button>
              <button
                onClick={() => setTitlePref(titlePref === 'ROMAJI' ? 'ENGLISH' : 'ROMAJI')}
                className="px-2 py-1 text-zinc-300 transition-colors hover:text-white"
                title="Títulos Romaji / English (ADR-009)"
              >
                {titlePref === 'ROMAJI' ? 'ROM' : 'ENG'}
              </button>
            </div>

            {isDemoAllowed() && mockMode && (
              <div className="relative">
                <button
                  onClick={() => setShowSimMenu((v) => !v)}
                  className="rounded border border-zinc-700 bg-zinc-900 px-2 py-1 font-mono text-[10px] uppercase text-zinc-300"
                >
                  DEMO
                </button>
                {showSimMenu && (
                  <div className="absolute right-0 mt-2 w-60 rounded border border-zinc-800 bg-[#111114] p-1.5 shadow-2xl">
                    <button
                      onClick={async () => {
                        mockStateControls.setAccountStatus('PENDING_ONBOARDING');
                        await refreshUser();
                        setShowSimMenu(false);
                      }}
                      className="w-full rounded-sm px-2.5 py-1.5 text-left text-xs text-zinc-300 hover:bg-zinc-800"
                    >
                      Simular Onboarding
                    </button>
                    <button
                      onClick={async () => {
                        mockStateControls.setAccountStatus('PENDING_DELETION');
                        await refreshUser();
                        setShowSimMenu(false);
                      }}
                      className="w-full rounded-sm px-2.5 py-1.5 text-left text-xs text-zinc-300 hover:bg-zinc-800"
                    >
                      Simular Baja 30d
                    </button>
                    <button
                      onClick={async () => {
                        mockStateControls.setCatalogDegraded(!mockStateControls.getCatalogDegraded());
                        await queryClient.invalidateQueries();
                        setShowSimMenu(false);
                      }}
                      className="w-full rounded-sm px-2.5 py-1.5 text-left text-xs text-zinc-300 hover:bg-zinc-800"
                    >
                      AniList degradado ({mockStateControls.getCatalogDegraded() ? 'ON' : 'OFF'})
                    </button>
                  </div>
                )}
              </div>
            )}

            {isActiveUser ? (
              <div className="flex items-center gap-1.5 border-l border-zinc-800 pl-3">
                <Link
                  to="/notifications"
                  aria-label="Notificaciones"
                  className="relative rounded p-1.5 text-zinc-400 transition-colors hover:text-white"
                  title="Notificaciones"
                >
                  <Bell className="h-4 w-4" />
                  {unreadCount > 0 && (
                    <span className="absolute right-0.5 top-0.5 flex h-3.5 min-w-3.5 items-center justify-center rounded-sm bg-[#E11D48] px-0.5 font-mono text-[9px] font-bold text-white">
                      {unreadCount}
                    </span>
                  )}
                </Link>
                <Link
                  to="/profile"
                  className="px-2 py-1 font-mono text-xs text-zinc-200 transition-colors hover:text-[#E11D48]"
                  title={t.profile}
                >
                  @{user.username}
                </Link>
                <Link
                  to="/settings"
                  aria-label="Ajustes"
                  className="rounded p-1.5 text-zinc-400 transition-colors hover:text-white"
                  title="Ajustes y privacidad"
                >
                  <Settings className="h-4 w-4" />
                </Link>
                <button
                  onClick={() => void logout()}
                  aria-label="Cerrar sesión"
                  className="rounded p-1.5 text-zinc-500 transition-colors hover:text-[#E11D48]"
                  title="Cerrar sesión"
                >
                  <LogOut className="h-4 w-4" />
                </button>
              </div>
            ) : !user ? (
              <div className="flex items-center gap-2 border-l border-zinc-800 pl-3">
                {isDemoAllowed() && (
                  <button
                    onClick={() => void enableMockDemo()}
                    className="px-2.5 py-1.5 text-xs text-zinc-400 hover:text-white"
                  >
                    Demo
                  </button>
                )}
                <button
                  onClick={() => void loginWithOidc()}
                  className="rounded bg-[#E11D48] px-3.5 py-1.5 text-xs font-semibold text-white transition-colors hover:bg-rose-500"
                >
                  Iniciar sesión
                </button>
              </div>
            ) : null}
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-4 pb-24 pt-8 sm:px-6 md:pb-14">{children}</main>

      {isActiveUser && (
        <nav
          aria-label="Navegación móvil"
          className="fixed inset-x-0 bottom-0 z-40 flex items-center justify-around border-t border-zinc-800 bg-[#09090B]/95 backdrop-blur-md md:hidden"
        >
          <NavLink to="/" end className={mobileLinkClass}>
            <Compass className="h-4 w-4" />
            <span>{t.explore}</span>
          </NavLink>
          <NavLink to="/list" className={mobileLinkClass}>
            <ListChecks className="h-4 w-4" />
            <span>{t.myList}</span>
          </NavLink>
          <NavLink to="/inbox" className={mobileLinkClass}>
            <Inbox className="h-4 w-4" />
            <span>{t.inbox}</span>
          </NavLink>
          <NavLink to="/discovery" className={mobileLinkClass}>
            <Sparkles className="h-4 w-4" />
            <span>{t.discovery}</span>
          </NavLink>
          <NavLink to="/news" className={mobileLinkClass}>
            <Newspaper className="h-4 w-4" />
            <span>{t.news}</span>
          </NavLink>
          <NavLink to="/friends" className={mobileLinkClass}>
            <Users className="h-4 w-4" />
            <span>{t.friends}</span>
          </NavLink>
        </nav>
      )}
    </div>
  );
}
