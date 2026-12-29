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
  User,
  Users,
} from 'lucide-react';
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
    `flex items-center gap-2 rounded-xl px-3 py-1.5 text-sm font-medium transition-colors duration-200 ${
      isActive
        ? 'bg-rose-500/15 text-rose-300 ring-1 ring-inset ring-rose-500/30'
        : 'text-zinc-400 hover:bg-white/[0.05] hover:text-zinc-100'
    }`;

  const mobileLinkClass = ({ isActive }: { isActive: boolean }) =>
    `flex min-h-[48px] flex-1 flex-col items-center justify-center gap-0.5 text-[10px] font-medium transition-colors duration-150 ${
      isActive ? 'text-rose-400' : 'text-zinc-400 hover:text-zinc-200'
    }`;

  return (
    <div className="min-h-screen text-zinc-100">
      <header className="sticky top-0 z-40 border-b border-white/[0.07] bg-[#070709]/85 backdrop-blur-xl">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4">
          <div className="flex items-center gap-6">
            <Link
              to="/"
              className="group flex items-center gap-2.5 font-display text-lg font-extrabold tracking-tight text-white"
            >
              <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-gradient-to-br from-rose-500 to-rose-700 text-sm font-extrabold text-white shadow-md shadow-rose-600/25 transition-transform duration-200 group-hover:scale-105">
                A
              </span>
              <span>Amane</span>
            </Link>

            <nav className="hidden items-center gap-1 md:flex" aria-label="Navegación principal">
              <NavLink to="/" end className={navLinkClass}>
                <Compass className="h-4 w-4" />
                {t.explore}
              </NavLink>
              {isActiveUser && (
                <>
                  <NavLink to="/list" className={navLinkClass}>
                    <ListChecks className="h-4 w-4" />
                    {t.myList}
                  </NavLink>
                  <NavLink to="/inbox" className={navLinkClass}>
                    <Inbox className="h-4 w-4" />
                    {t.inbox}
                  </NavLink>
                  <NavLink to="/discovery" className={navLinkClass}>
                    <Sparkles className="h-4 w-4" />
                    {t.discovery}
                  </NavLink>
                  <NavLink to="/news" className={navLinkClass}>
                    <Newspaper className="h-4 w-4" />
                    {t.news}
                  </NavLink>
                  <NavLink to="/friends" className={navLinkClass}>
                    <Users className="h-4 w-4" />
                    {t.friends}
                  </NavLink>
                </>
              )}
            </nav>
          </div>

          <div className="flex items-center gap-2">
            {/* Phase 4 i18n (ES/EN) + Title preference (Romaji/English) toggles */}
            <div className="flex items-center gap-0.5 rounded-xl border border-white/[0.08] bg-zinc-900/80 p-0.5 text-[11px] font-medium">
              <button
                onClick={() => {
                  setLang(lang === 'es' ? 'en' : 'es');
                  void queryClient.invalidateQueries({ queryKey: ['discovery'] });
                }}
                className="rounded-lg px-2 py-1 text-zinc-300 transition-colors hover:bg-white/[0.06] hover:text-white"
                title="Cambiar idioma / Switch language (ADR-009)"
              >
                {lang.toUpperCase()}
              </button>
              <span className="text-zinc-700" aria-hidden="true">
                |
              </span>
              <button
                onClick={() => setTitlePref(titlePref === 'ROMAJI' ? 'ENGLISH' : 'ROMAJI')}
                className="rounded-lg px-2 py-1 text-rose-300 transition-colors hover:bg-white/[0.06]"
                title="Preferencia de títulos: Romaji vs English (ADR-009)"
              >
                {titlePref === 'ROMAJI' ? 'Romaji' : 'EN'}
              </button>
            </div>

            {isDemoAllowed() && mockMode && (
              <div className="relative">
                <button
                  onClick={() => setShowSimMenu((v) => !v)}
                  className="flex items-center gap-1.5 rounded-full border border-amber-500/40 bg-amber-500/10 px-3 py-1 text-xs font-medium text-amber-300 hover:bg-amber-500/20"
                >
                  <FlaskConical className="h-3.5 w-3.5" />
                  Demo
                </button>
                {showSimMenu && (
                  <div className="absolute right-0 mt-2 w-64 rounded-2xl border border-white/10 bg-zinc-900 p-2 shadow-2xl">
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

            {isActiveUser ? (
              <>
                <Link
                  to="/notifications"
                  aria-label="Notificaciones"
                  className="relative rounded-xl p-2 text-zinc-400 transition-colors hover:bg-white/[0.06] hover:text-zinc-100"
                  title="Notificaciones"
                >
                  <Bell className="h-4 w-4" />
                  {unreadCount > 0 && (
                    <span className="absolute right-1 top-1 flex h-4 min-w-4 items-center justify-center rounded-full bg-rose-600 px-1 font-mono text-[10px] font-bold text-white shadow-sm">
                      {unreadCount}
                    </span>
                  )}
                </Link>
                <Link
                  to="/profile"
                  className="flex items-center gap-1.5 rounded-xl border border-white/[0.08] bg-zinc-900/90 px-2.5 py-1.5 text-xs font-semibold text-zinc-100 transition-colors hover:border-rose-500/50 hover:text-white"
                  title={t.profile}
                >
                  <User className="h-3.5 w-3.5 text-rose-400" />
                  <span className="max-w-[110px] truncate">@{user.username}</span>
                </Link>
                <Link
                  to="/settings"
                  aria-label="Ajustes y privacidad"
                  className="rounded-xl p-2 text-zinc-400 transition-colors hover:bg-white/[0.06] hover:text-zinc-100"
                  title="Ajustes y privacidad"
                >
                  <Settings className="h-4 w-4" />
                </Link>
                <button
                  onClick={() => void logout()}
                  aria-label="Cerrar sesión"
                  className="rounded-xl p-2 text-zinc-400 transition-colors hover:bg-rose-500/15 hover:text-rose-400"
                  title="Cerrar sesión"
                >
                  <LogOut className="h-4 w-4" />
                </button>
              </>
            ) : !user ? (
              <div className="flex items-center gap-2">
                {isDemoAllowed() && (
                  <button
                    onClick={() => void enableMockDemo()}
                    className="flex items-center gap-1.5 rounded-xl border border-white/10 bg-zinc-900 px-3 py-1.5 text-xs font-medium text-zinc-200 hover:border-rose-500/50 hover:text-white"
                  >
                    <FlaskConical className="h-3.5 w-3.5 text-amber-400" />
                    Demo
                  </button>
                )}
                <button
                  onClick={() => void loginWithOidc()}
                  className="flex items-center gap-1.5 rounded-xl bg-rose-600 px-3.5 py-1.5 text-xs font-semibold text-white shadow-md shadow-rose-600/25 transition-colors duration-200 hover:bg-rose-500"
                >
                  <LogIn className="h-3.5 w-3.5" />
                  Iniciar sesión
                </button>
              </div>
            ) : null}
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-4 pb-24 pt-8 md:pb-12">{children}</main>

      {/* Mobile Bottom Navigation Bar (>= 48px touch targets, UI/UX Pro Max) */}
      {isActiveUser && (
        <nav
          aria-label="Navegación móvil"
          className="fixed inset-x-0 bottom-0 z-40 flex items-center justify-around border-t border-white/[0.08] bg-[#070709]/95 px-1 backdrop-blur-xl md:hidden"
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
