import { useQuery } from '@tanstack/react-query';
import { Lock, Search, X } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api/client';
import { ApiError } from '../api/mockApi';
import type { Visibility, WatchStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { CoverImage } from '../components/CoverImage';
import { ListRowSkeleton } from '../components/Skeletons';
import { Breadcrumb, Button, Tabs, TextInput, WatchStatusBadge, type TabOption } from '../components/ui';
import { useI18n } from '../i18n/I18nContext';
import { formatGenreLabel, scoreFlexibleAnimeMatch } from '../utils/animeSearch';

function profileChipClass(active: boolean): string {
  return `min-h-7 rounded-[4px] px-2.5 py-1 font-mono text-[10px] uppercase tracking-wider transition-all active:scale-[0.98] ${
    active
      ? 'bg-[#E11D48] font-semibold text-white'
      : 'border border-zinc-800 bg-[#111114] text-zinc-300 hover:border-zinc-600 hover:text-white'
  }`;
}

const FILTER_TABS: Array<TabOption<'ALL' | WatchStatus>> = [
  { value: 'ALL', label: 'Todos' },
  { value: 'WATCHING', label: 'Viendo' },
  { value: 'COMPLETED', label: 'Completados' },
  { value: 'PLANNING', label: 'Planificados' },
  { value: 'ON_HOLD', label: 'En pausa' },
  { value: 'DROPPED', label: 'Abandonados' },
];

const VISIBILITY_LABEL: Record<Visibility, string> = {
  PUBLIC: 'Lista pública',
  FRIENDS_ONLY: 'Visible solo para amigos',
  PRIVATE: 'Lista privada',
};

export function ProfilePage() {
  const { username: routeUsername } = useParams<{ username?: string }>();
  const { user } = useAuth();
  const { formatTitle, lang, t } = useI18n();
  const [tab, setTab] = useState<'ALL' | WatchStatus>('ALL');
  const [profileQuery, setProfileQuery] = useState('');
  const [profileGenre, setProfileGenre] = useState('');

  const targetUsername = routeUsername ?? user?.username ?? '';

  useEffect(() => {
    setProfileQuery('');
    setProfileGenre('');
  }, [targetUsername]);
  const isOwnProfile =
    Boolean(user?.username) && targetUsername.toLowerCase() === (user?.username ?? '').toLowerCase();
  const statusFilter = tab === 'ALL' ? undefined : tab;

  const {
    data: profile,
    isLoading: loadingProfile,
    error: profileError,
  } = useQuery({
    queryKey: ['user-profile', targetUsername],
    queryFn: () => api.getUserProfile(targetUsername),
    enabled: Boolean(targetUsername),
    retry: false,
  });

  const {
    data: listData,
    isLoading: loadingList,
    error: listError,
  } = useQuery({
    queryKey: ['user-list', targetUsername, tab],
    queryFn: () => api.getUserList(targetUsername, statusFilter),
    enabled: Boolean(profile),
    retry: false,
  });

  if (loadingProfile) {
    return <ListRowSkeleton count={4} />;
  }

  if (profileError || !profile) {
    return (
      <div className="space-y-3 py-16 text-center">
        <p className="text-base font-semibold text-white">No encontramos el perfil @{targetUsername}.</p>
        <p className="text-xs text-zinc-400">Es posible que el nombre de usuario no exista o no esté disponible.</p>
        <Link to="/" className="mt-2 inline-block text-xs font-medium text-[#E11D48] hover:underline">
          Volver a Explorar
        </Link>
      </div>
    );
  }

  const isListPrivate =
    listError instanceof ApiError && (listError.status === 403 || listError.errorCode === 'LIST_PRIVATE');

  const listEntries = listData?.content ?? [];
  const listGenres = Array.from(new Set(listEntries.flatMap((entry) => entry.anime.genres ?? []))).sort((a, b) =>
    a.localeCompare(b),
  );
  const trimmedProfileQuery = profileQuery.trim();
  const visibleEntries = listEntries.filter((entry) => {
    if (
      profileGenre &&
      !(entry.anime.genres ?? []).some((genre) => genre.toLowerCase() === profileGenre.toLowerCase())
    ) {
      return false;
    }
    if (trimmedProfileQuery && scoreFlexibleAnimeMatch(entry.anime, trimmedProfileQuery, lang) <= 0) {
      return false;
    }
    return true;
  });
  const hasProfileFilters = profileGenre !== '' || trimmedProfileQuery !== '';

  function clearProfileFilters() {
    setProfileQuery('');
    setProfileGenre('');
  }

  return (
    <div className="space-y-8">
      {!isOwnProfile && (
        <Breadcrumb
          items={[
            { label: t.communityNav, to: '/inbox' },
            { label: t.friends, to: '/friends' },
            { label: `@${profile.username}` },
          ]}
        />
      )}

      <header className="space-y-6">
        <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
          <div className="space-y-2">
            <div className="flex flex-wrap items-center gap-2 font-mono text-xs text-zinc-400">
              <span className="font-semibold text-[#E11D48]">{VISIBILITY_LABEL[profile.listVisibility]}</span>
              <span>·</span>
              <span>Miembro desde {new Date(profile.createdAt).toLocaleDateString()}</span>
            </div>
            <h1 className="font-display text-3xl font-bold text-white">@{profile.username}</h1>
            {profile.bio && <p className="max-w-2xl text-sm leading-relaxed text-zinc-300">{profile.bio}</p>}
          </div>

          {isOwnProfile && (
            <div className="flex items-center gap-2">
              <Link
                to="/list"
                className="inline-flex min-h-10 items-center rounded-[4px] bg-[#E11D48] px-4 py-2 text-xs font-semibold text-white transition-colors hover:bg-rose-500"
              >
                Gestionar mi lista
              </Link>
              <Link
                to="/settings"
                className="inline-flex min-h-10 items-center rounded-[4px] border border-zinc-700 px-4 py-2 text-xs font-medium text-zinc-200 transition-colors hover:border-zinc-500 hover:bg-zinc-900"
              >
                Ajustes y privacidad
              </Link>
            </div>
          )}
        </div>

        {!isListPrivate && (
          <div className="grid grid-cols-2 gap-y-6 border-y border-zinc-800/90 py-5 sm:grid-cols-3 lg:grid-cols-6 lg:divide-x lg:divide-zinc-800/90">
            <div className="lg:pr-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-400">Obras</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">{profile.stats.totalEntries}</p>
            </div>
            <div className="lg:px-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-400">Viendo</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">{profile.stats.watchingCount}</p>
            </div>
            <div className="lg:px-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-400">Completadas</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">{profile.stats.completedCount}</p>
            </div>
            <div className="lg:px-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-400">Episodios</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">
                {profile.stats.totalEpisodesWatched.toLocaleString()}
              </p>
            </div>
            <div className="lg:px-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-400">Repeticiones</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">{profile.stats.totalRewatches}</p>
            </div>
            <div className="lg:pl-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-400">Promedio</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-[#E11D48]">
                {profile.stats.meanScore != null ? Number(profile.stats.meanScore).toFixed(2) : '—'}
              </p>
            </div>
          </div>
        )}
      </header>

      <section className="space-y-4">
        {!isListPrivate && <Tabs label="Filtrar lista del perfil" value={tab} options={FILTER_TABS} onChange={setTab} />}

        {!isListPrivate && (
          <div className="space-y-3 border-b border-zinc-800/80 pb-5">
            <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
              <div className="w-full sm:max-w-sm">
                <TextInput
                  label={t.listSearchLabel}
                  value={profileQuery}
                  onChange={(e) => setProfileQuery(e.target.value)}
                  placeholder={t.listSearchPlaceholder}
                  leftIcon={<Search className="h-4 w-4" />}
                  rightSlot={
                    profileQuery ? (
                      <button
                        type="button"
                        aria-label="Limpiar búsqueda"
                        onClick={() => setProfileQuery('')}
                        className="inline-flex h-7 w-7 items-center justify-center rounded text-zinc-400 hover:bg-zinc-800 hover:text-white"
                      >
                        <X className="h-3.5 w-3.5" />
                      </button>
                    ) : null
                  }
                />
              </div>
              {hasProfileFilters && (
                <Button variant="secondary" size="sm" onClick={clearProfileFilters}>
                  {t.clearFilters}
                </Button>
              )}
            </div>

            {listGenres.length > 0 && (
              <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label={t.genreLabel}>
                <button
                  type="button"
                  aria-pressed={profileGenre === ''}
                  onClick={() => setProfileGenre('')}
                  className={profileChipClass(profileGenre === '')}
                >
                  {t.allGenresLabel}
                </button>
                {listGenres.map((genre) => {
                  const active = profileGenre.toLowerCase() === genre.toLowerCase();
                  return (
                    <button
                      key={genre}
                      type="button"
                      aria-pressed={active}
                      onClick={() => setProfileGenre(genre)}
                      className={profileChipClass(active)}
                    >
                      {formatGenreLabel(genre, lang)}
                    </button>
                  );
                })}
              </div>
            )}
          </div>
        )}

        {isListPrivate ? (
          <div className="flex items-center gap-3 rounded-[4px] border border-zinc-800 bg-[#111114] px-4 py-6 text-zinc-300">
            <Lock className="h-4 w-4 shrink-0 text-zinc-400" aria-hidden="true" />
            <p className="text-xs">
              @{profile.username} configuró su lista como <strong>{VISIBILITY_LABEL[profile.listVisibility].toLowerCase()}</strong>.
            </p>
          </div>
        ) : loadingList ? (
          <ListRowSkeleton count={3} />
        ) : visibleEntries.length === 0 ? (
          <div className="space-y-3 py-12 text-center">
            <p className="text-xs text-zinc-400">
              {hasProfileFilters
                ? 'No hay obras que coincidan con estos filtros.'
                : 'No hay obras registradas en esta categoría.'}
            </p>
            {hasProfileFilters && (
              <Button variant="secondary" size="sm" onClick={clearProfileFilters}>
                {t.clearFilters}
              </Button>
            )}
          </div>
        ) : (
          <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
            {visibleEntries.map((entry) => {
              const total = entry.anime.totalEpisodes;
              const shownTitle = formatTitle(entry.anime);
              return (
                <div key={entry.id} className="flex flex-wrap items-center justify-between gap-4 py-3.5">
                  <div className="flex min-w-0 items-center gap-4">
                    <Link
                      to={`/anime/${entry.anime.id}`}
                      className="h-14 w-10 shrink-0 overflow-hidden rounded-[4px] bg-[#111114] ring-1 ring-white/10"
                    >
                      <CoverImage src={entry.anime.coverImageUrl} title={shownTitle} compact />
                    </Link>
                    <div className="min-w-0">
                      <Link
                        to={`/anime/${entry.anime.id}`}
                        className="block truncate text-sm font-semibold text-white transition-colors hover:text-[#E11D48]"
                      >
                        {shownTitle}
                      </Link>
                      {entry.notes && <p className="mt-0.5 line-clamp-1 text-xs text-zinc-300">“{entry.notes}”</p>}
                    </div>
                  </div>

                  <div className="flex shrink-0 items-center gap-4 font-mono text-xs">
                    <WatchStatusBadge status={entry.status} />
                    <span className="text-zinc-200">
                      {entry.episodesWatched}/{total ?? '∞'}
                    </span>
                    <span className="w-10 text-right font-semibold text-white">
                      {entry.score !== null ? `★ ${entry.score}` : '—'}
                    </span>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </section>
    </div>
  );
}
