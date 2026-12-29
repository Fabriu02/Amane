import { useQuery } from '@tanstack/react-query';
import { ArrowUpRight, Info, Search, X } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { AnimeFormat } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { AnimeCard } from '../components/AnimeCard';
import { CoverImage } from '../components/CoverImage';
import { AnimeGridSkeleton } from '../components/Skeletons';
import { Button, TextInput } from '../components/ui';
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
    }, 400);
    return () => clearTimeout(timer);
  }, [rawQuery]);

  const trimmedLength = rawQuery.trim().length;
  const searchTooShort = trimmedLength > 0 && trimmedLength < 3;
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
      {/* Barra de búsqueda con Label siempre visible (DdS Componentes de Entrada pág. 16) */}
      <section className="flex flex-col gap-4 border-b border-zinc-800/90 pb-6 lg:flex-row lg:items-end lg:justify-between">
        <div className="flex-1 lg:max-w-md">
          <TextInput
            label={t.searchLabel}
            value={rawQuery}
            onChange={(e) => setRawQuery(e.target.value)}
            placeholder={t.searchPlaceholder}
            leftIcon={<Search className="h-4 w-4" />}
            hint={
              searchTooShort
                ? `Escribí ${3 - trimmedLength} letra${3 - trimmedLength === 1 ? '' : 's'} más para iniciar la búsqueda.`
                : undefined
            }
            rightSlot={
              rawQuery ? (
                <button
                  type="button"
                  aria-label="Limpiar búsqueda"
                  onClick={() => setRawQuery('')}
                  className="inline-flex h-7 w-7 items-center justify-center rounded text-zinc-400 hover:bg-zinc-800 hover:text-white"
                >
                  <X className="h-3.5 w-3.5" />
                </button>
              ) : null
            }
          />
        </div>

        <div className="space-y-1.5">
          <span className="block text-xs font-medium text-zinc-300">Formato</span>
          <div role="group" aria-label="Filtrar por formato" className="flex flex-wrap items-center gap-1">
            {FORMATS.map((f) => (
              <button
                key={f.label}
                type="button"
                aria-pressed={format === f.value}
                onClick={() => setFormat(f.value)}
                className={`min-h-8 rounded-[4px] px-3 py-1 font-mono text-[11px] uppercase tracking-wider transition-all active:scale-[0.98] ${
                  format === f.value
                    ? 'bg-[#E11D48] font-semibold text-white'
                    : 'border border-zinc-800 bg-[#111114] text-zinc-300 hover:border-zinc-600 hover:text-white'
                }`}
              >
                {f.label}
              </button>
            ))}
          </div>
        </div>
      </section>

      {catalogDegraded && (
        <div
          role="status"
          className="flex items-start gap-3 rounded-[4px] border border-amber-500/40 bg-amber-950/30 px-4 py-3 text-xs text-amber-100"
        >
          <Info className="mt-0.5 h-4 w-4 shrink-0 text-amber-400" aria-hidden="true" />
          <p>
            El proveedor externo responde con demora. Estás viendo los títulos guardados en Amane mientras se restablece
            la conexión.
          </p>
        </div>
      )}

      {isSearching ? (
        <section className="space-y-6">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-zinc-800/90 pb-4">
            <div className="flex items-baseline gap-3">
              <h1 className="font-display text-xl font-bold tracking-tight text-white">Resultados</h1>
              <span className="font-mono text-xs text-zinc-400">
                {searchLoading ? 'Buscando...' : `${searchData?.totalElements ?? 0} obras encontradas`}
              </span>
            </div>
            <Button
              variant="secondary"
              size="sm"
              onClick={() => {
                setRawQuery('');
                setFormat('');
              }}
            >
              Limpiar filtros
            </Button>
          </div>

          {searchLoading && !searchData ? (
            <AnimeGridSkeleton count={6} />
          ) : searchData && searchData.content.length === 0 ? (
            <div className="space-y-3 py-16 text-center">
              <p className="text-sm font-medium text-zinc-200">No encontramos obras con esos criterios.</p>
              <p className="text-xs text-zinc-400">Probá con el título original en japonés o quitá el filtro de formato.</p>
            </div>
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
          {spotlight && (
            <section className="grid gap-6 border-b border-zinc-800/90 pb-10 md:grid-cols-[144px_1fr_auto] md:items-end">
              <Link
                to={`/anime/${spotlight.id}`}
                className="aspect-[2/3] w-36 overflow-hidden rounded-[4px] bg-[#111114] ring-1 ring-white/15 transition-all hover:ring-[#E11D48] md:w-full"
              >
                <CoverImage src={spotlight.coverImageUrl} title={formatTitle(spotlight)} />
              </Link>

              <div className="space-y-3">
                <div className="flex flex-wrap items-center gap-2 font-mono text-[11px] uppercase tracking-[0.16em] text-zinc-400">
                  <span className="font-semibold text-[#E11D48]">#01 DESTACADO HOY</span>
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
                      <span className="text-zinc-100">
                        ★ {(spotlight.amaneScore ?? spotlight.globalScore ?? 0).toFixed(1)}
                      </span>
                    </>
                  )}
                </div>

                <Link to={`/anime/${spotlight.id}`} className="group block">
                  <h1 className="font-display text-2xl font-bold leading-tight text-white transition-colors group-hover:text-[#E11D48] sm:text-4xl">
                    {formatTitle(spotlight)}
                  </h1>
                </Link>

                <div className="flex flex-wrap items-center gap-4 pt-1">
                  <Link
                    to={`/anime/${spotlight.id}`}
                    className="inline-flex min-h-10 items-center gap-1.5 rounded-[4px] border border-zinc-700 px-4 py-2 text-xs font-medium text-zinc-100 transition-colors hover:border-zinc-500 hover:bg-zinc-900"
                  >
                    <span>Ver ficha completa</span>
                    <ArrowUpRight className="h-3.5 w-3.5" />
                  </Link>
                  <span className="font-mono text-xs text-zinc-400">
                    {spotlight.totalEpisodes ? `${spotlight.totalEpisodes} episodios` : 'En emisión'}
                  </span>
                </div>
              </div>

              {!user && (
                <div className="space-y-3 border-t border-zinc-800 pt-4 md:max-w-[240px] md:border-l md:border-t-0 md:pl-6 md:pt-0">
                  <p className="text-xs leading-relaxed text-zinc-300">
                    Llevá tu registro de episodios al día y compartí recomendaciones directas con tus amigos.
                  </p>
                  <Button variant="primary" fullWidth onClick={() => void loginWithOidc()}>
                    Iniciar sesión
                  </Button>
                </div>
              )}
            </section>
          )}

          {communityTop && communityTop.items.length > 0 && (
            <section className="space-y-6">
              <div className="flex items-baseline gap-3 border-b border-zinc-800/90 pb-3">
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

          <section className="space-y-6">
            <div className="flex items-baseline gap-3 border-b border-zinc-800/90 pb-3">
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

          <section className="space-y-6">
            <div className="flex flex-wrap items-center justify-between gap-4 border-b border-zinc-800/90 pb-3">
              <div className="flex items-baseline gap-3">
                <span className="font-mono text-xs text-[#E11D48]">
                  {communityTop && communityTop.items.length > 0 ? '03' : '02'}
                </span>
                <h2 className="font-display text-base font-bold uppercase tracking-wider text-white">
                  {t.seasonalTitle}
                </h2>
                <span className="font-mono text-xs text-zinc-400">
                  {seasonal?.season ?? 'FALL'} {seasonal?.seasonYear ?? 2026}
                </span>
              </div>

              <div role="group" aria-label="Ordenar temporada" className="flex items-center gap-2 font-mono text-xs">
                <button
                  type="button"
                  aria-pressed={seasonalSort === 'POPULARITY'}
                  onClick={() => setSeasonalSort('POPULARITY')}
                  className={`min-h-8 px-2 transition-colors ${
                    seasonalSort === 'POPULARITY'
                      ? 'border-b-2 border-[#E11D48] font-semibold text-white'
                      : 'text-zinc-400 hover:text-zinc-100'
                  }`}
                >
                  Más populares
                </button>
                <button
                  type="button"
                  aria-pressed={seasonalSort === 'SCORE'}
                  onClick={() => setSeasonalSort('SCORE')}
                  className={`min-h-8 px-2 transition-colors ${
                    seasonalSort === 'SCORE'
                      ? 'border-b-2 border-[#E11D48] font-semibold text-white'
                      : 'text-zinc-400 hover:text-zinc-100'
                  }`}
                >
                  Mejor nota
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
