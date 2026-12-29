import { useQuery } from '@tanstack/react-query';
import { AlertCircle, Award, Flame, LogIn, Search, Sparkles, X } from 'lucide-react';
import { useEffect, useState } from 'react';
import { api, isDemoAllowed } from '../api/client';
import type { AnimeFormat } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { AnimeCard } from '../components/AnimeCard';
import { AnimeGridSkeleton } from '../components/Skeletons';
import { useI18n } from '../i18n/I18nContext';

const FORMATS: Array<{ value: '' | AnimeFormat; label: string }> = [
  { value: '', label: 'Todos' },
  { value: 'TV', label: 'TV' },
  { value: 'MOVIE', label: 'Película' },
  { value: 'OVA', label: 'OVA' },
  { value: 'ONA', label: 'ONA' },
  { value: 'SPECIAL', label: 'Especial' },
];

export function ExplorePage() {
  const { user, loginWithOidc, enableMockDemo } = useAuth();
  const { t } = useI18n();
  const [rawQuery, setRawQuery] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [format, setFormat] = useState<'' | AnimeFormat>('');
  const [seasonalSort, setSeasonalSort] = useState<'POPULARITY' | 'SCORE'>('POPULARITY');

  // ADR-003: 450ms debounce + min 3 chars for search
  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedQuery(rawQuery.trim());
    }, 450);
    return () => clearTimeout(timer);
  }, [rawQuery]);

  const isSearching = debouncedQuery.length >= 3 || format !== '';

  const { data: searchData, isFetching: searchLoading } = useQuery({
    queryKey: ['catalog-search', debouncedQuery, format],
    queryFn: () =>
      api.searchAnimes({
        q: debouncedQuery.length >= 3 ? debouncedQuery : undefined,
        format: format || undefined,
      }),
    enabled: isSearching,
  });

  const { data: trending, isLoading: trendingLoading } = useQuery({
    queryKey: ['catalog-trending'],
    queryFn: () => api.getTrending(),
  });

  const { data: seasonal, isLoading: seasonalLoading } = useQuery({
    queryKey: ['catalog-seasonal', seasonalSort],
    queryFn: () => api.getSeasonal(seasonalSort),
  });

  const { data: communityTop } = useQuery({
    queryKey: ['catalog-community-top'],
    queryFn: () => api.getCommunityTop(),
  });

  const catalogDegraded =
    searchData?.catalogDegraded || trending?.catalogDegraded || seasonal?.catalogDegraded || false;

  return (
    <div className="space-y-9">
      {!user && (
        <div className="relative overflow-hidden rounded-3xl border border-rose-500/25 bg-gradient-to-br from-rose-950/45 via-zinc-900/90 to-[#070709] p-6 shadow-xl sm:p-8">
          <div className="relative z-10 flex flex-col justify-between gap-5 sm:flex-row sm:items-center">
            <div className="max-w-xl space-y-2">
              <span className="inline-flex items-center gap-1.5 rounded-full border border-rose-500/30 bg-rose-500/10 px-2.5 py-0.5 text-[11px] font-semibold tracking-wide text-rose-300">
                <Sparkles className="h-3 w-3" />
                Tracker minimalista &amp; descubrimiento social
              </span>
              <h1 className="font-display text-2xl font-extrabold tracking-tight text-white sm:text-3xl">
                Registrá lo que ves. Descubrí qué ver después.
              </h1>
              <p className="text-sm leading-relaxed text-zinc-300">
                Sin muros ruidosos ni distracciones: progreso instantáneo de episodios, buzón directo de recomendaciones
                entre amigos y alertas automáticas de secuelas.
              </p>
            </div>
            <div className="flex shrink-0 flex-wrap items-center gap-2.5">
              <button
                onClick={() => void loginWithOidc()}
                className="inline-flex items-center gap-2 rounded-xl bg-rose-600 px-5 py-3 text-sm font-semibold text-white shadow-lg shadow-rose-600/25 transition-colors duration-200 hover:bg-rose-500"
              >
                <LogIn className="h-4 w-4" />
                Iniciar sesión
              </button>
              {isDemoAllowed() && (
                <button
                  onClick={() => void enableMockDemo()}
                  className="rounded-xl border border-white/10 bg-zinc-900/80 px-4 py-3 text-sm font-medium text-zinc-200 hover:border-rose-500/40"
                >
                  Probar Demo
                </button>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Search & Format Filter Bar */}
      <div className="space-y-3">
        <div className="relative">
          <Search className="pointer-events-none absolute left-4 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-400" />
          <input
            type="text"
            aria-label={t.searchPlaceholder}
            value={rawQuery}
            onChange={(e) => setRawQuery(e.target.value)}
            placeholder={t.searchPlaceholder}
            className="w-full rounded-2xl border border-white/[0.08] bg-zinc-900/75 py-3.5 pl-11 pr-10 text-sm text-white placeholder-zinc-500 shadow-inner transition-colors focus:border-rose-500/70 focus:bg-zinc-900"
          />
          {rawQuery && (
            <button
              type="button"
              aria-label="Limpiar búsqueda"
              onClick={() => setRawQuery('')}
              className="absolute right-3 top-1/2 -translate-y-1/2 rounded-lg p-1 text-zinc-400 hover:bg-white/[0.06] hover:text-white"
            >
              <X className="h-4 w-4" />
            </button>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {FORMATS.map((f) => (
            <button
              key={f.label}
              onClick={() => setFormat(f.value)}
              className={`rounded-full px-3.5 py-1.5 text-xs font-semibold transition-colors duration-150 ${
                format === f.value
                  ? 'bg-rose-600 text-white shadow-sm shadow-rose-600/25'
                  : 'border border-white/[0.07] bg-zinc-900/70 text-zinc-400 hover:border-white/15 hover:text-zinc-100'
              }`}
            >
              {f.label}
            </button>
          ))}
          {rawQuery.trim().length > 0 && rawQuery.trim().length < 3 && (
            <span className="text-xs text-zinc-400">Escribí al menos 3 caracteres para buscar...</span>
          )}
        </div>
      </div>

      {catalogDegraded && (
        <div className="flex items-center gap-2.5 rounded-2xl border border-amber-500/30 bg-amber-500/10 px-4 py-3 text-xs text-amber-200">
          <AlertCircle className="h-4 w-4 shrink-0 text-amber-400" />
          Catálogo externo temporalmente degradado (AniList): mostrando resultados desde caché local PostgreSQL (ADR-003).
        </div>
      )}

      {isSearching ? (
        <section className="space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="font-display text-lg font-bold text-white">
              Resultados de búsqueda{' '}
              <span className="font-mono text-sm font-normal text-zinc-400">
                {searchLoading ? '· buscando...' : `(${searchData?.totalElements ?? 0})`}
              </span>
            </h2>
            <button
              onClick={() => {
                setRawQuery('');
                setFormat('');
              }}
              className="text-xs font-medium text-rose-400 hover:text-rose-300 hover:underline"
            >
              Limpiar filtros
            </button>
          </div>
          {searchLoading && !searchData ? (
            <AnimeGridSkeleton count={5} cols="lg:grid-cols-5" />
          ) : searchData && searchData.content.length === 0 ? (
            <div className="rounded-2xl border border-white/[0.07] bg-zinc-900/40 p-10 text-center">
              <p className="text-sm text-zinc-400">No se encontraron animes que coincidan con tu búsqueda.</p>
            </div>
          ) : (
            <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
              {searchData?.content.map((anime) => (
                <AnimeCard key={anime.id} anime={anime} />
              ))}
            </div>
          )}
        </section>
      ) : (
        <>
          {communityTop && communityTop.items.length > 0 && (
            <section className="space-y-4">
              <div className="flex items-center gap-2">
                <Award className="h-5 w-5 text-amber-400" />
                <h2 className="font-display text-lg font-bold text-white">{t.communityTopTitle}</h2>
              </div>
              <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
                {communityTop.items.map((anime) => (
                  <AnimeCard key={anime.id} anime={anime} />
                ))}
              </div>
            </section>
          )}

          <section className="space-y-4">
            <div className="flex items-center gap-2">
              <Flame className="h-5 w-5 text-rose-500" />
              <h2 className="font-display text-lg font-bold text-white">{t.trendingTitle}</h2>
            </div>
            {trendingLoading ? (
              <AnimeGridSkeleton count={6} />
            ) : (
              <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
                {trending?.items.map((anime) => (
                  <AnimeCard key={anime.id} anime={anime} />
                ))}
              </div>
            )}
          </section>

          <section className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex items-center gap-2">
                <Sparkles className="h-5 w-5 text-rose-400" />
                <h2 className="font-display text-lg font-bold text-white">
                  {t.seasonalTitle}{' '}
                  <span className="font-mono text-sm font-medium text-zinc-400">
                    ({seasonal?.season ?? 'FALL'} {seasonal?.seasonYear ?? 2026} · JST)
                  </span>
                </h2>
              </div>
              <div className="flex rounded-xl border border-white/[0.08] bg-zinc-900/80 p-0.5 text-xs font-medium">
                <button
                  onClick={() => setSeasonalSort('POPULARITY')}
                  className={`rounded-lg px-3 py-1.5 transition-colors ${
                    seasonalSort === 'POPULARITY' ? 'bg-rose-600 text-white shadow-sm' : 'text-zinc-400 hover:text-white'
                  }`}
                >
                  Popularidad
                </button>
                <button
                  onClick={() => setSeasonalSort('SCORE')}
                  className={`rounded-lg px-3 py-1.5 transition-colors ${
                    seasonalSort === 'SCORE' ? 'bg-rose-600 text-white shadow-sm' : 'text-zinc-400 hover:text-white'
                  }`}
                >
                  Mejor nota
                </button>
              </div>
            </div>
            {seasonalLoading ? (
              <AnimeGridSkeleton count={6} />
            ) : (
              <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
                {seasonal?.items.map((anime) => (
                  <AnimeCard key={anime.id} anime={anime} />
                ))}
              </div>
            )}
          </section>
        </>
      )}
    </div>
  );
}
