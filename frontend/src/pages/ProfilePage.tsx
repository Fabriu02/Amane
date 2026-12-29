import { useQuery } from '@tanstack/react-query';
import {
  Calendar,
  Edit3,
  Eye,
  Film,
  Globe,
  ListChecks,
  Lock,
  RotateCcw,
  Settings,
  Star,
  Users,
} from 'lucide-react';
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

function VisibilityBadge({ visibility }: { visibility: Visibility }) {
  if (visibility === 'PUBLIC') {
    return (
      <span className="inline-flex items-center gap-1 rounded-full border border-emerald-500/30 bg-emerald-500/10 px-2.5 py-0.5 text-xs font-medium text-emerald-300">
        <Globe className="h-3 w-3" />
        Lista pública
      </span>
    );
  }
  if (visibility === 'FRIENDS_ONLY') {
    return (
      <span className="inline-flex items-center gap-1 rounded-full border border-rose-500/30 bg-rose-500/10 px-2.5 py-0.5 text-xs font-medium text-rose-300">
        <Users className="h-3 w-3" />
        Solo amigos
      </span>
    );
  }
  return (
    <span className="inline-flex items-center gap-1 rounded-full border border-white/10 bg-zinc-800/80 px-2.5 py-0.5 text-xs font-medium text-zinc-300">
      <Lock className="h-3 w-3" />
      Lista privada
    </span>
  );
}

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
      <div className="mx-auto max-w-xl rounded-2xl border border-white/[0.07] bg-zinc-900/50 p-10 text-center">
        <p className="font-display text-lg font-bold text-white">Usuario no encontrado</p>
        <p className="mt-1 text-xs text-zinc-400">
          El perfil @{targetUsername} no existe o no está disponible (RN-020 / RN-031).
        </p>
        <Link
          to="/"
          className="mt-4 inline-block rounded-xl bg-rose-600 px-4 py-2 text-xs font-semibold text-white hover:bg-rose-500"
        >
          Volver al inicio
        </Link>
      </div>
    );
  }

  const isListPrivate =
    listError instanceof ApiError && (listError.status === 403 || listError.errorCode === 'LIST_PRIVATE');

  return (
    <div className="space-y-8">
      {/* Header del perfil */}
      <section className="rounded-3xl border border-white/[0.08] bg-gradient-to-br from-zinc-900/95 via-zinc-900/70 to-rose-950/30 p-6 shadow-xl">
        <div className="flex flex-col gap-5 sm:flex-row sm:items-start sm:justify-between">
          <div className="flex items-start gap-4">
            <div className="flex h-16 w-16 shrink-0 items-center justify-center rounded-2xl bg-gradient-to-br from-rose-500 to-rose-700 font-display text-2xl font-extrabold text-white shadow-lg shadow-rose-600/25">
              {profile.username.charAt(0).toUpperCase()}
            </div>
            <div className="space-y-1.5">
              <div className="flex flex-wrap items-center gap-2.5">
                <h1 className="font-display text-2xl font-extrabold text-white">@{profile.username}</h1>
                <VisibilityBadge visibility={profile.listVisibility} />
                {isOwnProfile && (
                  <span className="rounded-md bg-rose-500/20 px-2 py-0.5 text-[10px] font-bold uppercase tracking-wider text-rose-300">
                    Tu perfil
                  </span>
                )}
              </div>
              <p className="text-sm text-zinc-300">
                {profile.bio ? (
                  profile.bio
                ) : (
                  <span className="italic text-zinc-500">Sin biografía configurada todavía.</span>
                )}
              </p>
              <p className="inline-flex items-center gap-1.5 text-xs text-zinc-400">
                <Calendar className="h-3.5 w-3.5 text-rose-400" />
                Miembro desde {new Date(profile.createdAt).toLocaleDateString()}
              </p>
            </div>
          </div>

          {isOwnProfile && (
            <div className="flex flex-wrap items-center gap-2">
              <Link
                to="/list"
                className="inline-flex items-center gap-1.5 rounded-xl bg-rose-600 px-3.5 py-2 text-xs font-semibold text-white shadow-md shadow-rose-600/25 transition-colors hover:bg-rose-500"
              >
                <Edit3 className="h-3.5 w-3.5" />
                Gestionar Mi Lista
              </Link>
              <Link
                to="/settings"
                className="inline-flex items-center gap-1.5 rounded-xl border border-white/10 bg-zinc-900 px-3.5 py-2 text-xs font-medium text-zinc-200 transition-colors hover:border-rose-500/50 hover:text-white"
              >
                <Settings className="h-3.5 w-3.5" />
                Editar perfil y privacidad
              </Link>
            </div>
          )}
        </div>

        {/* Estadísticas del Tracker */}
        {!isListPrivate && (
          <div className="mt-6 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
            <div className="rounded-2xl border border-white/[0.06] bg-black/40 p-3.5">
              <div className="flex items-center gap-1.5 text-xs text-zinc-400">
                <ListChecks className="h-3.5 w-3.5 text-rose-400" />
                Total en lista
              </div>
              <p className="mt-1 font-mono text-xl font-bold text-white">{profile.stats.totalEntries}</p>
            </div>
            <div className="rounded-2xl border border-white/[0.06] bg-black/40 p-3.5">
              <div className="flex items-center gap-1.5 text-xs text-zinc-400">
                <Eye className="h-3.5 w-3.5 text-sky-400" />
                Viendo
              </div>
              <p className="mt-1 font-mono text-xl font-bold text-white">{profile.stats.watchingCount}</p>
            </div>
            <div className="rounded-2xl border border-white/[0.06] bg-black/40 p-3.5">
              <div className="flex items-center gap-1.5 text-xs text-zinc-400">
                <Film className="h-3.5 w-3.5 text-emerald-400" />
                Completados
              </div>
              <p className="mt-1 font-mono text-xl font-bold text-white">{profile.stats.completedCount}</p>
            </div>
            <div className="rounded-2xl border border-white/[0.06] bg-black/40 p-3.5">
              <div className="flex items-center gap-1.5 text-xs text-zinc-400">
                <Film className="h-3.5 w-3.5 text-rose-300" />
                Episodios vistos
              </div>
              <p className="mt-1 font-mono text-xl font-bold text-white">
                {profile.stats.totalEpisodesWatched.toLocaleString()}
              </p>
            </div>
            <div className="rounded-2xl border border-white/[0.06] bg-black/40 p-3.5">
              <div className="flex items-center gap-1.5 text-xs text-zinc-400">
                <RotateCcw className="h-3.5 w-3.5 text-rose-400" />
                Rewatches
              </div>
              <p className="mt-1 font-mono text-xl font-bold text-white">{profile.stats.totalRewatches}</p>
            </div>
            <div className="rounded-2xl border border-white/[0.06] bg-black/40 p-3.5">
              <div className="flex items-center gap-1.5 text-xs text-zinc-400">
                <Star className="h-3.5 w-3.5 text-amber-400" />
                Nota media
              </div>
              <p className="mt-1 font-mono text-xl font-bold text-amber-300">
                {profile.stats.meanScore != null ? Number(profile.stats.meanScore).toFixed(2) : '—'}
              </p>
            </div>
          </div>
        )}
      </section>

      {/* Lista de anime del usuario */}
      <section className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="font-display text-lg font-bold text-white">
            {isOwnProfile ? 'Vista pública de tu lista' : `Lista de @${profile.username}`}
          </h2>

          {!isListPrivate && (
            <div className="flex flex-wrap gap-1.5">
              {TABS.map((tab) => (
                <button
                  key={tab.label}
                  onClick={() => setStatusFilter(tab.value)}
                  className={`rounded-full px-3 py-1 text-xs font-semibold transition-colors ${
                    statusFilter === tab.value
                      ? 'bg-rose-600 text-white shadow-sm shadow-rose-600/25'
                      : 'border border-white/[0.07] bg-zinc-900/70 text-zinc-400 hover:border-white/15 hover:text-white'
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>
          )}
        </div>

        {isListPrivate ? (
          <div className="rounded-2xl border border-white/[0.07] bg-zinc-900/40 p-10 text-center">
            <Lock className="mx-auto h-8 w-8 text-zinc-500" />
            <p className="mt-3 text-sm font-semibold text-white">Lista protegida por privacidad (RN-024)</p>
            <p className="mt-1 text-xs text-zinc-400">
              @{profile.username} configuró su lista como{' '}
              {profile.listVisibility === 'FRIENDS_ONLY' ? 'exclusiva para amigos aceptados' : 'privada'}.
            </p>
          </div>
        ) : loadingList ? (
          <ListRowSkeleton count={3} />
        ) : !listData || listData.content.length === 0 ? (
          <div className="rounded-2xl border border-white/[0.07] bg-zinc-900/40 p-10 text-center">
            <p className="text-sm text-zinc-400">No hay animes registrados en este estado.</p>
          </div>
        ) : (
          <div className="grid gap-3 sm:grid-cols-2">
            {listData.content.map((entry) => {
              const total = entry.anime.totalEpisodes;
              const pct = total ? Math.min(100, Math.round((entry.episodesWatched / total) * 100)) : null;

              return (
                <div
                  key={entry.id}
                  className="flex items-start gap-3.5 rounded-2xl border border-white/[0.07] bg-zinc-900/55 p-3.5 transition-colors hover:border-rose-500/35 hover:bg-zinc-900/85"
                >
                  <Link
                    to={`/anime/${entry.anime.id}`}
                    className="h-20 w-14 shrink-0 overflow-hidden rounded-lg border border-white/10 bg-zinc-800"
                  >
                    <CoverImage src={entry.anime.coverImageUrl} title={formatTitle(entry.anime)} compact />
                  </Link>

                  <div className="min-w-0 flex-1">
                    <div className="flex items-start justify-between gap-2">
                      <Link
                        to={`/anime/${entry.anime.id}`}
                        className="line-clamp-1 text-sm font-semibold text-white transition-colors hover:text-rose-300"
                      >
                        {formatTitle(entry.anime)}
                      </Link>
                      {entry.score !== null && (
                        <span className="inline-flex shrink-0 items-center gap-1 rounded-md bg-amber-500/10 px-1.5 py-0.5 font-mono text-xs font-semibold text-amber-300">
                          <Star className="h-3 w-3 fill-amber-400 text-amber-400" />
                          {entry.score}
                        </span>
                      )}
                    </div>

                    <div className="mt-1 flex flex-wrap items-center gap-1.5">
                      <span className="rounded-md bg-zinc-800 px-1.5 py-0.5 text-[10px] font-medium text-zinc-300">
                        {entry.status}
                      </span>
                      <span className="font-mono text-xs text-zinc-400">
                        {entry.episodesWatched} / {total ?? '∞'} eps
                      </span>
                      {entry.rewatchCount > 0 && (
                        <span className="rounded-md bg-rose-500/15 px-1.5 py-0.5 font-mono text-[10px] font-medium text-rose-300">
                          Rewatch ×{entry.rewatchCount}
                        </span>
                      )}
                    </div>

                    {pct !== null && (
                      <div className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-zinc-800">
                        <div
                          className="h-full rounded-full bg-gradient-to-r from-rose-600 to-rose-400"
                          style={{ width: `${pct}%` }}
                        />
                      </div>
                    )}

                    {entry.notes && (
                      <p className="mt-2 line-clamp-2 rounded-lg bg-black/40 px-2.5 py-1.5 text-xs italic text-zinc-300">
                        “{entry.notes}”
                      </p>
                    )}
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
