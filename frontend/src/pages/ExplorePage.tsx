import { useQuery } from '@tanstack/react-query';
import { ArrowUpRight, Search, X } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { AnimeFormat } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { AnimeCard } from '../components/AnimeCard';
import { CoverImage } from '../components/CoverImage';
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
  const { user, loginWithOidc } = useAuth();
  const { t, formatTitle } = useI18n();
  const [rawQuery, setRawQuery] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [format, setFormat] = useState<'' | AnimeFormat>('');
  const [seasonalSort, setSeasonalSort] = useState<'POPULARITY' | 'SCORE'>('POPULARITY');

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

  const spotlight = trending?.items[0];
  const restTrending = trending?.items.slice(1, 13) ?? [];

  return (
    <div className="space-y-12">
      {/* Swiss Command & Filter Bar */}
      <div className="flex flex-col gap-4 border-b border-zinc-800/90 pb-5 md:flex-row md:items-center md:justify-between">
        <div className="relative flex-1 md:max-w-md">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-zinc-500" />
          <input
            type="text"
            aria-label={t.searchPlaceholder}
            value={rawQuery}
            onChange={(e) => setRawQuery(e.target.value)}
            placeholder={t.searchPlaceholder}
            className="w-full rounded-[4px] border border-zinc-800 bg-[#111114] py-2 pl-9 pr-8 text-xs text-white placeholder-zinc-500 transition-colors focus:border-[#E11D48]"
          />
          {rawQuery && (
            <button
              type="button"
              aria-label="Limpiar búsqueda"
              onClick={() => setRawQuery('')}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 text-zinc-500 hover:text-white"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-1">
          {FORMATS.map((f) => (
            <button
              key={f.label}
              onClick={() => setFormat(f.value)}
              className={`rounded-[3px] px-2.5 py-1 font-mono text-[11px] uppercase tracking-wider transition-colors ${
                format === f.value
                  ? 'bg-[#E11D48] font-semibold text-white'
                  : 'text-zinc-500 hover:bg-zinc-900 hover:text-zinc-200'
              }`}
            >
              {f.label}
            </button>
          ))}
        </div>
      </div>

      {rawQuery.trim().length > 0 && rawQuery.trim().length < 3 && (
        <p className="-mt-8 font-mono text-[11px] text-zinc-500">Ingresá al menos 3 caracteres para buscar.</p>
      )}

      {catalogDegraded && (
        <div className="border-l-2 border-amber-500 bg-zinc-900/60 px-4 py-2.5 font-mono text-xs text-amber-200">
          MODO CACHÉ LOCAL — AniList temporalmente no disponible; sirviendo catálogo desde PostgreSQL (ADR-003).
        </div>
      )}

      {isSearching ? (
        <section className="space-y-6">
          <div className="flex items-baseline justify-between border-b border-zinc-800/90 pb-3">
            <div className="flex items-baseline gap-3">
              <span className="font-mono text-xs text-[#E11D48]">00</span>
              <h1 className="font-display text-xl font-bold tracking-tight text-white">Búsqueda</h1>
              <span className="font-mono text-xs text-zinc-500">
                {searchLoading ? 'consultando...' : `${searchData?.totalElements ?? 0} obras`}
              </span>
            </div>
            <button
              onClick={() => {
                setRawQuery('');
                setFormat('');
              }}
              className="font-mono text-[11px] uppercase tracking-wider text-zinc-400 hover:text-[#E11D48]"
            >
              Restablecer
            </button>
          </div>

          {searchLoading && !searchData ? (
            <AnimeGridSkeleton count={6} />
          ) : searchData && searchData.content.length === 0 ? (
            <p className="py-16 text-center font-mono text-xs uppercase tracking-widest text-zinc-500">
              Sin coincidencias para el filtro actual
            </p>
          ) : (
            <div className="grid grid-cols-2 gap-x-4 gap-y-8 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
              {searchData?.content.map((anime) => (
                <AnimeCard key={anime.id} anime={anime} />
              ))}
            </div>
          )}
        </section>
      ) : (
        <>
          {/* Editorial Spotlight (#1 Real Live Anime) */}
          {spotlight && (
            <section className="grid gap-6 border-b border-zinc-800/90 pb-10 md:grid-cols-[140px_1fr_auto] md:items-end">
              <Link
                to={`/anime/${spotlight.id}`}
                className="aspect-[2/3] w-32 overflow-hidden rounded-[4px] bg-[#111114] ring-1 ring-white/15 transition-all hover:ring-[#E11D48] md:w-full"
              >
                <CoverImage src={spotlight.coverImageUrl} title={formatTitle(spotlight)} />
              </Link>

              <div className="space-y-3">
                <div className="flex items-center gap-2 font-mono text-[11px] uppercase tracking-[0.16em] text-zinc-400">
                  <span className="text-[#E11D48]">#01 TENDENCIA</span>
                  <span>/</span>
                  <span>{spotlight.format}</span>
                  {spotlight.seasonYear && (
                    <>
                      <span>/</span>
                      <span>{spotlight.seasonYear}</span>
                    </>
                  )}
                  {(spotlight.amaneScore ?? spotlight.globalScore) != null && (
                    <>
                      <span>/</span>
                      <span className="text-zinc-200">
                        ★ {(spotlight.amaneScore ?? spotlight.globalScore ?? 0).toFixed(1)}
                      </span>
                    </>
                  )}
                </div>

                <Link to={`/anime/${spotlight.id}`} className="block group">
                  <h1 className="font-display text-2xl font-bold leading-tight text-white transition-colors group-hover:text-[#E11D48] sm:text-4xl">
                    {formatTitle(spotlight)}
                  </h1>
                </Link>

                <div className="flex flex-wrap items-center gap-4 pt-1">
                  <Link
                    to={`/anime/${spotlight.id}`}
                    className="inline-flex items-center gap-1.5 font-mono text-xs font-semibold uppercase tracking-wider text-white hover:text-[#E11D48]"
                  >
                    Abrir ficha
                    <ArrowUpRight className="h-3.5 w-3.5" />
                  </Link>
                  <span className="font-mono text-xs text-zinc-500">
                    {spotlight.totalEpisodes ? `${spotlight.totalEpisodes} episodios` : 'Emisión en curso'}
                  </span>
                </div>
              </div>

              {!user && (
                <div className="border-t border-zinc-800 pt-4 md:max-w-[230px] md:border-l md:border-t-0 md:pl-6 md:pt-0">
                  <p className="text-xs leading-relaxed text-zinc-400">
                    Llevá tu registro de episodios al día y recibí recomendaciones directas de tus amigos.
                  </p>
                  <button
                    onClick={() => void loginWithOidc()}
                    className="mt-3 w-full rounded-[4px] bg-[#E11D48] px-3.5 py-2 text-xs font-semibold text-white transition-colors hover:bg-rose-500"
                  >
                    Iniciar sesión
                  </button>
                </div>
              )}
            </section>
          )}

          {communityTop && communityTop.items.length > 0 && (
            <section className="space-y-5">
              <div className="flex items-baseline gap-3 border-b border-zinc-800/90 pb-2.5">
                <span className="font-mono text-xs text-[#E11D48]">01</span>
                <h2 className="font-display text-base font-bold uppercase tracking-wider text-white">
                  {t.communityTopTitle}
                </h2>
              </div>
              <div className="grid grid-cols-2 gap-x-4 gap-y-8 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
                {communityTop.items.map((anime) => (
                  <AnimeCard key={anime.id} anime={anime} />
                ))}
              </div>
            </section>
          )}

          <section className="space-y-5">
            <div className="flex items-baseline gap-3 border-b border-zinc-800/90 pb-2.5">
              <span className="font-mono text-xs text-[#E11D48]">
                {communityTop && communityTop.items.length > 0 ? '02' : '01'}
              </span>
              <h2 className="font-display text-base font-bold uppercase tracking-wider text-white">
                {t.trendingTitle}
              </h2>
            </div>
            {trendingLoading ? (
              <AnimeGridSkeleton count={6} />
            ) : (
              <div className="grid grid-cols-2 gap-x-4 gap-y-8 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
                {restTrending.map((anime) => (
                  <AnimeCard key={anime.id} anime={anime} />
                ))}
              </div>
            )}
          </section>

          <section className="space-y-5">
            <div className="flex flex-wrap items-baseline justify-between gap-3 border-b border-zinc-800/90 pb-2.5">
              <div className="flex items-baseline gap-3">
                <span className="font-mono text-xs text-[#E11D48]">
                  {communityTop && communityTop.items.length > 0 ? '03' : '02'}
                </span>
                <h2 className="font-display text-base font-bold uppercase tracking-wider text-white">
                  {t.seasonalTitle}
                </h2>
                <span className="font-mono text-xs text-zinc-500">
                  {seasonal?.season ?? 'FALL'} {seasonal?.seasonYear ?? 2026}
                </span>
              </div>

              <div className="flex items-center gap-3 font-mono text-[11px] uppercase tracking-wider">
                <button
                  onClick={() => setSeasonalSort('POPULARITY')}
                  className={
                    seasonalSort === 'POPULARITY'
                      ? 'border-b border-[#E11D48] pb-0.5 font-semibold text-white'
                      : 'text-zinc-500 hover:text-zinc-200'
                  }
                >
                  Popularidad
                </button>
                <button
                  onClick={() => setSeasonalSort('SCORE')}
                  className={
                    seasonalSort === 'SCORE'
                      ? 'border-b border-[#E11D48] pb-0.5 font-semibold text-white'
                      : 'text-zinc-500 hover:text-zinc-200'
                  }
                >
                  Nota
                </button>
              </div>
            </div>

            {seasonalLoading ? (
              <AnimeGridSkeleton count={6} />
            ) : (
              <div className="grid grid-cols-2 gap-x-4 gap-y-8 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
                {seasonal?.items.slice(0, 12).map((anime) => (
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
