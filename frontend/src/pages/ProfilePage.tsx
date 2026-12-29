import { useQuery } from '@tanstack/react-query';
import { Lock } from 'lucide-react';
import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api/client';
import { ApiError } from '../api/mockApi';
import type { Visibility, WatchStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { CoverImage } from '../components/CoverImage';
import { ListRowSkeleton } from '../components/Skeletons';
import { useI18n } from '../i18n/I18nContext';

const TABS: Array<{ value: '' | WatchStatus; label: string }> = [
  { value: '', label: 'Todos' },
  { value: 'WATCHING', label: 'Viendo' },
  { value: 'COMPLETED', label: 'Completado' },
  { value: 'PLANNING', label: 'Planificado' },
  { value: 'ON_HOLD', label: 'Pausado' },
  { value: 'DROPPED', label: 'Abandonado' },
];

const VISIBILITY_LABEL: Record<Visibility, string> = {
  PUBLIC: 'LISTA PÚBLICA',
  FRIENDS_ONLY: 'SOLO AMIGOS',
  PRIVATE: 'PRIVADA',
};

export function ProfilePage() {
  const { username: routeUsername } = useParams<{ username?: string }>();
  const { user } = useAuth();
  const { formatTitle } = useI18n();
  const [statusFilter, setStatusFilter] = useState<'' | WatchStatus>('');

  const targetUsername = routeUsername ?? user?.username ?? '';
  const isOwnProfile =
    Boolean(user?.username) && targetUsername.toLowerCase() === (user?.username ?? '').toLowerCase();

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
    queryKey: ['user-list', targetUsername, statusFilter],
    queryFn: () => api.getUserList(targetUsername, statusFilter || undefined),
    enabled: Boolean(profile),
    retry: false,
  });

  if (loadingProfile) {
    return <ListRowSkeleton count={4} />;
  }

  if (profileError || !profile) {
    return (
      <div className="py-16 text-center">
        <p className="font-mono text-xs uppercase tracking-widest text-zinc-500">
          404 · Perfil @{targetUsername} no encontrado (RN-020 / RN-031)
        </p>
        <Link to="/" className="mt-4 inline-block font-mono text-xs text-[#E11D48] hover:underline">
          ← Volver al catálogo
        </Link>
      </div>
    );
  }

  const isListPrivate =
    listError instanceof ApiError && (listError.status === 403 || listError.errorCode === 'LIST_PRIVATE');

  return (
    <div className="space-y-10">
      {/* Swiss Editorial Profile Masthead */}
      <header className="space-y-6">
        <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
          <div className="space-y-2">
            <div className="flex items-center gap-3 font-mono text-[10px] uppercase tracking-[0.18em] text-zinc-500">
              <span className="text-[#E11D48]">{VISIBILITY_LABEL[profile.listVisibility]}</span>
              <span>/</span>
              <span>DESDE {new Date(profile.createdAt).toLocaleDateString()}</span>
            </div>
            <h1 className="font-display text-3xl font-bold text-white">@{profile.username}</h1>
            {profile.bio && <p className="max-w-2xl text-sm text-zinc-400">{profile.bio}</p>}
          </div>

          {isOwnProfile && (
            <div className="flex items-center gap-2">
              <Link
                to="/list"
                className="rounded-[4px] bg-[#E11D48] px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-rose-500"
              >
                Editar lista
              </Link>
              <Link
                to="/settings"
                className="rounded-[4px] border border-zinc-800 bg-[#111114] px-3.5 py-1.5 text-xs text-zinc-300 hover:border-zinc-600 hover:text-white"
              >
                Ajustes
              </Link>
            </div>
          )}
        </div>

        {/* 6-Column Typographic Stat Strip (Zero decorative icons) */}
        {!isListPrivate && (
          <div className="grid grid-cols-2 gap-y-5 border-y border-zinc-800/90 py-5 sm:grid-cols-3 lg:grid-cols-6 lg:divide-x lg:divide-zinc-800/90">
            <div className="lg:pr-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-500">Obras</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">{profile.stats.totalEntries}</p>
            </div>
            <div className="lg:px-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-500">Viendo</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">{profile.stats.watchingCount}</p>
            </div>
            <div className="lg:px-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-500">Completadas</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">{profile.stats.completedCount}</p>
            </div>
            <div className="lg:px-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-500">Episodios</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">
                {profile.stats.totalEpisodesWatched.toLocaleString()}
              </p>
            </div>
            <div className="lg:px-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-500">Rewatches</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">{profile.stats.totalRewatches}</p>
            </div>
            <div className="lg:pl-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-500">Nota Media</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-[#E11D48]">
                {profile.stats.meanScore != null ? Number(profile.stats.meanScore).toFixed(2) : '—'}
              </p>
            </div>
          </div>
        )}
      </header>

      {/* Anime Ledger */}
      <section className="space-y-4">
        {!isListPrivate && (
          <div className="flex flex-wrap gap-5 border-b border-zinc-800/90">
            {TABS.map((tab) => (
              <button
                key={tab.label}
                onClick={() => setStatusFilter(tab.value)}
                className={`-mb-px border-b-2 pb-2.5 font-mono text-xs uppercase tracking-wider transition-colors ${
                  statusFilter === tab.value
                    ? 'border-[#E11D48] font-semibold text-white'
                    : 'border-transparent text-zinc-500 hover:text-zinc-200'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>
        )}

        {isListPrivate ? (
          <div className="flex items-center gap-3 border-y border-zinc-800/90 py-10 text-zinc-400">
            <Lock className="h-4 w-4 text-zinc-500" />
            <p className="font-mono text-xs">
              Lista restringida por configuración de privacidad ({VISIBILITY_LABEL[profile.listVisibility]} · RN-024).
            </p>
          </div>
        ) : loadingList ? (
          <ListRowSkeleton count={3} />
        ) : !listData || listData.content.length === 0 ? (
          <p className="py-12 text-center font-mono text-xs uppercase tracking-widest text-zinc-500">
            Sin entradas en esta categoría
          </p>
        ) : (
          <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
            {listData.content.map((entry) => {
              const total = entry.anime.totalEpisodes;
              return (
                <div key={entry.id} className="flex items-center justify-between gap-4 py-3">
                  <div className="flex min-w-0 items-center gap-3.5">
                    <Link
                      to={`/anime/${entry.anime.id}`}
                      className="h-13 w-9 shrink-0 overflow-hidden rounded-[3px] bg-[#111114] ring-1 ring-white/10"
                    >
                      <CoverImage src={entry.anime.coverImageUrl} title={formatTitle(entry.anime)} compact />
                    </Link>
                    <div className="min-w-0">
                      <Link
                        to={`/anime/${entry.anime.id}`}
                        className="block truncate text-sm font-medium text-white hover:text-[#E11D48]"
                      >
                        {formatTitle(entry.anime)}
                      </Link>
                      {entry.notes && <p className="mt-0.5 line-clamp-1 text-xs text-zinc-400">“{entry.notes}”</p>}
                    </div>
                  </div>

                  <div className="flex shrink-0 items-center gap-5 font-mono text-xs">
                    <span className="hidden uppercase text-zinc-500 sm:inline">{entry.status}</span>
                    <span className="text-zinc-300">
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
