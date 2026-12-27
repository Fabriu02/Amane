import { useQuery } from '@tanstack/react-query';
import { AlertCircle, Award, Flame, Search, Sparkles } from 'lucide-react';
import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { AnimeFormat } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { AnimeCard } from '../components/AnimeCard';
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
  const { user, enableMockDemo } = useAuth();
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

  const { data: trending } = useQuery({
    queryKey: ['catalog-trending'],
    queryFn: () => api.getTrending(),
  });

  const { data: seasonal } = useQuery({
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
    <div className="space-y-8">
      {!user && (
        <div className="flex flex-col justify-between gap-4 rounded-2xl border border-indigo-500/30 bg-gradient-to-r from-indigo-950/60 via-zinc-900 to-zinc-900 p-6 sm:flex-row sm:items-center">
          <div>
            <h1 className="font-display text-2xl font-bold text-white">Registrá rápido. Descubrí mejor.</h1>
            <p className="mt-1 text-sm text-zinc-300">
              Amane es tu tracker minimalista de anime con buzón de recomendaciones entre amigos y motor de afinidad.
            </p>
          </div>
          <button
            onClick={() => void enableMockDemo()}
            className="shrink-0 rounded-xl bg-indigo-600 px-5 py-2.5 text-sm font-semibold text-white shadow-lg shadow-indigo-500/20 hover:bg-indigo-500"
          >
            Entrar al Mockup Interactivo
          </button>
        </div>
      )}

      {/* Search Bar */}
      <div className="space-y-3">
        <div className="relative">
          <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-500" />
          <input
            type="text"
            value={rawQuery}
            onChange={(e) => setRawQuery(e.target.value)}
            placeholder={t.searchPlaceholder}
            className="w-full rounded-xl border border-zinc-800 bg-zinc-900/90 py-3 pl-10 pr-4 text-sm text-white placeholder-zinc-500 focus:border-indigo-500 focus:outline-none"
          />
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {FORMATS.map((f) => (
            <button
              key={f.label}
              onClick={() => setFormat(f.value)}
              className={`rounded-full px-3 py-1 text-xs font-medium transition ${
                format === f.value
                  ? 'bg-indigo-600 text-white'
                  : 'border border-zinc-800 bg-zinc-900 text-zinc-400 hover:text-zinc-200'
              }`}
            >
              {f.label}
            </button>
          ))}
          {rawQuery.trim().length > 0 && rawQuery.trim().length < 3 && (
            <span className="text-xs text-zinc-500">Escribí al menos 3 caracteres para buscar...</span>
          )}
        </div>
      </div>

      {catalogDegraded && (
        <div className="flex items-center gap-2.5 rounded-xl border border-amber-500/30 bg-amber-500/10 px-4 py-3 text-xs text-amber-200">
          <AlertCircle className="h-4 w-4 shrink-0 text-amber-400" />
          Catálogo externo temporalmente degradado (AniList): mostrando resultados desde caché local PostgreSQL (ADR-003).
        </div>
      )}

      {isSearching ? (
        <section className="space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="font-display text-lg font-semibold text-white">
              Resultados de búsqueda {searchLoading ? '(buscando...)' : `(${searchData?.totalElements ?? 0})`}
            </h2>
            <button
              onClick={() => {
                setRawQuery('');
                setFormat('');
              }}
              className="text-xs text-indigo-400 hover:underline"
            >
              Limpiar filtros
            </button>
          </div>
          {searchData && searchData.content.length === 0 ? (
            <p className="rounded-xl border border-zinc-800 bg-zinc-900/40 p-8 text-center text-sm text-zinc-400">
              No se encontraron animes que coincidan con la búsqueda.
            </p>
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
                <h2 className="font-display text-lg font-semibold text-white">{t.communityTopTitle}</h2>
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
              <Flame className="h-5 w-5 text-orange-400" />
              <h2 className="font-display text-lg font-semibold text-white">{t.trendingTitle}</h2>
            </div>
            <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
              {trending?.items.map((anime) => (
                <AnimeCard key={anime.id} anime={anime} />
              ))}
            </div>
          </section>

          <section className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <Sparkles className="h-5 w-5 text-indigo-400" />
                <h2 className="font-display text-lg font-semibold text-white">
                  Temporada Actual ({seasonal?.season ?? 'FALL'} {seasonal?.seasonYear ?? 2026} · JST)
                </h2>
              </div>
              <div className="flex rounded-lg border border-zinc-800 bg-zinc-900 p-0.5 text-xs">
                <button
                  onClick={() => setSeasonalSort('POPULARITY')}
                  className={`rounded-md px-2.5 py-1 ${
                    seasonalSort === 'POPULARITY' ? 'bg-indigo-600 text-white' : 'text-zinc-400'
                  }`}
                >
                  Popularidad
                </button>
                <button
                  onClick={() => setSeasonalSort('SCORE')}
                  className={`rounded-md px-2.5 py-1 ${
                    seasonalSort === 'SCORE' ? 'bg-indigo-600 text-white' : 'text-zinc-400'
                  }`}
                >
                  Mejor nota
                </button>
              </div>
            </div>
            <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
              {seasonal?.items.map((anime) => (
                <AnimeCard key={anime.id} anime={anime} />
              ))}
            </div>
          </section>
        </>
      )}
    </div>
  );
}
