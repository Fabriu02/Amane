import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Bell,
  BookOpen,
  Compass,
  Languages,
  ListChecks,
  LogIn,
  LogOut,
  Settings,
  Sparkles,
  User,
  Users,
} from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Link, NavLink, useLocation } from 'react-router-dom';
import { api, isDemoAllowed } from '../api/client';
import { mockStateControls } from '../api/mockApi';
import { useAuth } from '../auth/AuthContext';
import { formatMessage, useI18n } from '../i18n/I18nContext';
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
    `flex h-[72px] items-center gap-2 border-b-2 px-2 text-sm font-medium transition-colors duration-150 ${
      active ? 'border-[#E11D48] font-semibold text-white' : 'border-transparent text-zinc-400 hover:text-zinc-100'
    }`;

  const mobileItemClass = (active: boolean) =>
    `flex min-h-16 flex-1 flex-col items-center justify-center gap-1 border-t-2 px-1 text-xs font-medium transition-colors ${
      active ? 'border-[#E11D48] text-white' : 'border-transparent text-zinc-400 hover:text-zinc-100'
    }`;

  const titleSwitchTooltip =
    titlePref === 'ROMAJI' ? t.switchTitleToEnglishTitle : t.switchTitleToRomajiTitle;

  return (
    <div className="min-h-screen bg-[#09090B] text-[#FAFAFA]">
      <header className="sticky top-0 z-40 border-b border-zinc-800/90 bg-[#09090B]/95 backdrop-blur-md">
        <div className="mx-auto flex h-[72px] max-w-7xl items-center justify-between px-4 sm:px-8">
          <div className="flex items-center gap-8">
            <Link
              to="/"
              className="flex min-h-10 items-center gap-2.5 font-display text-base font-bold uppercase tracking-[0.18em] text-white"
            >
              <span className="inline-block h-2.5 w-2.5 bg-[#E11D48]" aria-hidden="true" />
              <span>Amane</span>
            </Link>

            {/* Regla DdS Componentes de Navegación (pág. 12) + Ley de Hick: 4 destinos globales claros */}
            <nav className="hidden items-center gap-6 md:flex" aria-label={t.mainNavAriaLabel}>
              <NavLink to="/" end className={({ isActive }) => desktopItemClass(isActive)}>
                <Compass className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{t.explore}</span>
              </NavLink>
              {isActiveUser && (
                <>
                  <NavLink to="/list" className={({ isActive }) => desktopItemClass(isActive)}>
                    <ListChecks className="h-4 w-4 shrink-0" aria-hidden="true" />
                    <span>{t.myList}</span>
                  </NavLink>
                  <Link
                    to="/discovery"
                    aria-current={isDiscoverActive ? 'page' : undefined}
                    className={desktopItemClass(isDiscoverActive)}
                  >
                    <Sparkles className="h-4 w-4 shrink-0" aria-hidden="true" />
                    <span>{t.discoverNav}</span>
                  </Link>
                  <Link
                    to="/inbox"
                    aria-current={isCommunityActive ? 'page' : undefined}
                    className={desktopItemClass(isCommunityActive)}
                  >
                    <Users className="h-4 w-4 shrink-0" aria-hidden="true" />
                    <span>{t.communityNav}</span>
                  </Link>
                </>
              )}
            </nav>
          </div>

          <div className="flex items-center gap-2 sm:gap-3">
            <div
              role="group"
              aria-label={t.languagePrefsAriaLabel}
              className="flex items-center divide-x divide-zinc-800 rounded-[5px] border border-zinc-800 bg-[#111114]"
            >
              <button
                type="button"
                onClick={() => {
                  setLang(lang === 'es' ? 'en' : 'es');
                  void queryClient.invalidateQueries({ queryKey: ['discovery'] });
                }}
                className="inline-flex min-h-9 items-center gap-1.5 px-3 text-xs transition-colors hover:bg-zinc-900 active:scale-95"
                title={t.switchUiLangTitle}
                aria-label={t.switchUiLangTitle}
              >
                <Languages className="h-4 w-4 shrink-0 text-zinc-400" aria-hidden="true" />
                <span className="hidden text-zinc-400 sm:inline">{t.uiLanguageSwitchLabel}:</span>
                <span className="font-mono font-semibold uppercase text-white">{lang}</span>
              </button>
              <button
                type="button"
                onClick={() => setTitlePref(titlePref === 'ROMAJI' ? 'ENGLISH' : 'ROMAJI')}
                className="inline-flex min-h-9 items-center gap-1.5 px-3 text-xs transition-colors hover:bg-zinc-900 active:scale-95"
                title={titleSwitchTooltip}
                aria-label={titleSwitchTooltip}
              >
                <BookOpen className="h-4 w-4 shrink-0 text-zinc-400" aria-hidden="true" />
                <span className="hidden text-zinc-400 sm:inline">{t.titleLanguageSwitchLabel}:</span>
                <span className="font-semibold text-white">
                  {titlePref === 'ROMAJI' ? t.titlePrefRomaji : t.titlePrefEnglish}
                </span>
              </button>
            </div>

            {isDemoAllowed() && mockMode && (
              <div className="relative">
                <Button variant="secondary" size="sm" onClick={() => setShowSimMenu((v) => !v)}>
                  {t.demoLabel}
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
                      {t.demoSimulateOnboarding}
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
                      {t.demoSimulateDeletion}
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
                      {t.demoCatalogOffline} ({mockStateControls.getCatalogDegraded() ? 'ON' : 'OFF'})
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
                    unreadCount > 0
                      ? formatMessage(t.notificationsUnreadAria, { count: unreadCount })
                      : t.notificationsTitle
                  }
                  className="relative inline-flex min-h-10 min-w-10 items-center justify-center rounded-[4px] text-zinc-300 transition-colors hover:bg-zinc-900 hover:text-white"
                  title={t.notificationsTitle}
                >
                  <Bell className="h-[18px] w-[18px]" aria-hidden="true" />
                  {unreadCount > 0 && (
                    <span className="absolute right-1 top-1 flex h-4 min-w-4 items-center justify-center rounded-[3px] bg-[#E11D48] px-1 font-mono text-[10px] font-bold text-white">
                      {unreadCount}
                    </span>
                  )}
                </Link>
                <Link
                  to="/profile"
                  className="hidden min-h-10 items-center gap-1.5 rounded-[4px] px-2.5 font-mono text-sm text-zinc-200 transition-colors hover:bg-zinc-900 hover:text-white sm:inline-flex"
                  title={t.profile}
                >
                  <User className="h-4 w-4 text-zinc-400" aria-hidden="true" />
                  <span>@{user.username}</span>
                </Link>
                <Link
                  to="/settings"
                  aria-label={t.settingsAndPrivacy}
                  className="inline-flex min-h-10 min-w-10 items-center justify-center rounded-[4px] text-zinc-300 transition-colors hover:bg-zinc-900 hover:text-white"
                  title={t.settingsAndPrivacy}
                >
                  <Settings className="h-[18px] w-[18px]" aria-hidden="true" />
                </Link>
                <button
                  type="button"
                  onClick={() => void logout()}
                  aria-label={t.signOut}
                  className="inline-flex min-h-10 min-w-10 items-center justify-center rounded-[4px] text-zinc-400 transition-colors hover:bg-zinc-900 hover:text-rose-400 active:scale-95"
                  title={t.signOut}
                >
                  <LogOut className="h-[18px] w-[18px]" aria-hidden="true" />
                </button>
              </div>
            ) : !user ? (
              <div className="flex items-center gap-2 border-l border-zinc-800 pl-3">
                {isDemoAllowed() && (
                  <Button variant="tertiary" size="md" onClick={() => void enableMockDemo()}>
                    {t.demoLabel}
                  </Button>
                )}
                <Button
                  variant="primary"
                  size="md"
                  leftIcon={<LogIn className="h-4 w-4" aria-hidden="true" />}
                  onClick={() => void loginWithOidc()}
                >
                  {t.signIn}
                </Button>
              </div>
            ) : null}
          </div>
        </div>
      </header>

      {/* Escala 8pt: 32px/48px padding vertical, 16px/32px horizontal, grid 12 columnas */}
      <main className="mx-auto max-w-7xl px-4 pb-24 pt-8 sm:px-8 md:pb-16 md:pt-10">{children}</main>

      {/* Mobile First + Ley de Fitts: 5 objetivos táctiles >= 64px de alto */}
      {isActiveUser && (
        <nav
          aria-label={t.mobileNavAriaLabel}
          className="fixed inset-x-0 bottom-0 z-40 flex items-center justify-around border-t border-zinc-800 bg-[#09090B]/95 backdrop-blur-md md:hidden"
        >
          <NavLink to="/" end className={({ isActive }) => mobileItemClass(isActive)}>
            <Compass className="h-5 w-5" aria-hidden="true" />
            <span>{t.explore}</span>
          </NavLink>
          <NavLink to="/list" className={({ isActive }) => mobileItemClass(isActive)}>
            <ListChecks className="h-5 w-5" aria-hidden="true" />
            <span>{t.myList}</span>
          </NavLink>
          <Link to="/discovery" className={mobileItemClass(isDiscoverActive)}>
            <Sparkles className="h-5 w-5" aria-hidden="true" />
            <span>{t.discoverNav}</span>
          </Link>
          <Link to="/inbox" className={mobileItemClass(isCommunityActive)}>
            <Users className="h-5 w-5" aria-hidden="true" />
            <span>{t.communityNav}</span>
          </Link>
          <Link to="/profile" className={mobileItemClass(isProfileActive)}>
            <User className="h-5 w-5" aria-hidden="true" />
            <span>{t.profile}</span>
          </Link>
        </nav>
      )}
    </div>
  );
}
