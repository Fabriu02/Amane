import { useQuery } from '@tanstack/react-query';
import { ArrowUpRight, Info, LogIn, Search, X } from 'lucide-react';
import {
  useEffect,
  useId,
  useMemo,
  useRef,
  useState,
  type KeyboardEvent,
} from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { api } from '../api/client';
import type { AnimeFormat, AnimeSummary } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { AnimeCard } from '../components/AnimeCard';
import { CoverImage } from '../components/CoverImage';
import { AnimeGridSkeleton } from '../components/Skeletons';
import { Button, SelectField, TextInput } from '../components/ui';
import { formatMessage, translateSeason, useI18n } from '../i18n/I18nContext';
import { CANONICAL_GENRES, formatGenreLabel } from '../utils/animeSearch';

export function ExplorePage() {
  const { user, loginWithOidc } = useAuth();
  const { t, formatTitle, lang } = useI18n();
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();

  const formats: Array<{ value: '' | AnimeFormat; label: string }> = [
    { value: '', label: t.formatAll },
    { value: 'TV', label: 'TV' },
    { value: 'MOVIE', label: t.formatMovie },
    { value: 'OVA', label: 'OVA' },
    { value: 'ONA', label: 'ONA' },
    { value: 'SPECIAL', label: t.formatSpecial },
  ];

  const genreParam = searchParams.get('genre') ?? '';
  const [rawQuery, setRawQuery] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [suggestQuery, setSuggestQuery] = useState('');
  const [format, setFormat] = useState<'' | AnimeFormat>('');
  const [genre, setGenre] = useState(genreParam);
  const [seasonalSort, setSeasonalSort] = useState<'POPULARITY' | 'SCORE'>('POPULARITY');
  const [dropdownOpen, setDropdownOpen] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);
  const comboboxRef = useRef<HTMLDivElement>(null);
  const listboxId = useId();

  useEffect(() => {
    setGenre(genreParam);
  }, [genreParam]);

  const trimmedRaw = rawQuery.trim();

  useEffect(() => {
    if (!trimmedRaw) {
      setDebouncedQuery('');
      return;
    }
    const timer = setTimeout(() => {
      setDebouncedQuery(trimmedRaw);
    }, 320);
    return () => clearTimeout(timer);
  }, [trimmedRaw]);

  useEffect(() => {
    if (!trimmedRaw) {
      setSuggestQuery('');
      return;
    }
    const timer = setTimeout(() => {
      setSuggestQuery(trimmedRaw);
    }, 120);
    return () => clearTimeout(timer);
  }, [trimmedRaw]);

  useEffect(() => {
    function handleOutsideClick(event: MouseEvent) {
      if (comboboxRef.current && !comboboxRef.current.contains(event.target as Node)) {
        setDropdownOpen(false);
        setActiveIndex(-1);
      }
    }
    document.addEventListener('mousedown', handleOutsideClick);
    return () => document.removeEventListener('mousedown', handleOutsideClick);
  }, []);

  const isSearching = debouncedQuery.length >= 1 || format !== '' || genre !== '';

  const { data: suggestData, isFetching: suggestLoading } = useQuery({
    queryKey: ['catalog-suggest', suggestQuery, format, genre],
    queryFn: () =>
      api.suggestAnimes({
        q: suggestQuery,
        format: format || undefined,
        genre: genre || undefined,
        limit: 8,
      }),
    enabled: suggestQuery.length >= 1,
    placeholderData: (prev) => prev,
  });

  const { data: genresData } = useQuery({
    queryKey: ['catalog-genres'],
    queryFn: () => api.getCatalogGenres(),
    staleTime: 5 * 60 * 1000,
  });

  const { data: searchData, isFetching: searchLoading } = useQuery({
    queryKey: ['catalog-search', debouncedQuery, format, genre],
    queryFn: () =>
      api.searchAnimes({
        q: debouncedQuery.length >= 1 ? debouncedQuery : undefined,
        format: format || undefined,
        genre: genre || undefined,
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

  const genreOptions = genresData?.items ?? [...CANONICAL_GENRES];

  const suggestionItems = useMemo(() => {
    const seen = new Set<string>();
    const out: AnimeSummary[] = [];
    for (const item of suggestData?.items ?? []) {
      if (!seen.has(item.id)) {
        seen.add(item.id);
        out.push(item);
      }
    }
    if (debouncedQuery.length >= 2 && searchData && out.length < 8) {
      for (const item of searchData.content) {
        if (!seen.has(item.id)) {
          seen.add(item.id);
          out.push(item);
        }
        if (out.length >= 8) break;
      }
    }
    return out.slice(0, 8);
  }, [suggestData, searchData, debouncedQuery]);

  useEffect(() => {
    setActiveIndex(-1);
  }, [trimmedRaw, format, genre, suggestionItems.length]);

  const dropdownVisible = dropdownOpen && trimmedRaw.length >= 1;

  function updateGenre(nextGenre: string) {
    setGenre(nextGenre);
    const nextParams = new URLSearchParams(searchParams);
    if (nextGenre) nextParams.set('genre', nextGenre);
    else nextParams.delete('genre');
    setSearchParams(nextParams, { replace: true });
  }

  function clearFilters() {
    setRawQuery('');
    setFormat('');
    setDebouncedQuery('');
    setSuggestQuery('');
    setGenre('');
    setDropdownOpen(false);
    setActiveIndex(-1);
    setSearchParams({}, { replace: true });
  }

  function goToAnime(animeId: string) {
    setDropdownOpen(false);
    setActiveIndex(-1);
    navigate(`/anime/${animeId}`);
  }

  function handleSearchKeyDown(e: KeyboardEvent<HTMLInputElement>) {
    if (!dropdownVisible) {
      if (e.key === 'Escape') {
        setDropdownOpen(false);
        setActiveIndex(-1);
      }
      return;
    }
    const count = suggestionItems.length;
    if (e.key === 'ArrowDown') {
      e.preventDefault();
      if (count === 0) return;
      setActiveIndex((prev) => (prev + 1) % count);
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      if (count === 0) return;
      setActiveIndex((prev) => (prev <= 0 ? count - 1 : prev - 1));
    } else if (e.key === 'Enter') {
      if (activeIndex >= 0 && suggestionItems[activeIndex]) {
        e.preventDefault();
        goToAnime(suggestionItems[activeIndex].id);
      } else {
        setDropdownOpen(false);
        setActiveIndex(-1);
      }
    } else if (e.key === 'Escape') {
      e.preventDefault();
      setDropdownOpen(false);
      setActiveIndex(-1);
    }
  }

  const catalogDegraded =
    searchData?.catalogDegraded || trending?.catalogDegraded || seasonal?.catalogDegraded || false;

  const spotlight = trending?.items[0];
  const restTrending = trending?.items.slice(1, 13) ?? [];

  return (
    <div className="space-y-12">
      {/* Barra de búsqueda con Label siempre visible (DdS Componentes de Entrada pág. 16) */}
      <section className="flex flex-col gap-4 border-b border-zinc-800/90 pb-6 lg:flex-row lg:items-end lg:justify-between">
        <div ref={comboboxRef} className="relative flex-1 lg:max-w-md">
          <TextInput
            label={t.searchLabel}
            value={rawQuery}
            role="combobox"
            aria-expanded={dropdownVisible}
            aria-controls={listboxId}
            aria-autocomplete="list"
            aria-activedescendant={
              dropdownVisible && activeIndex >= 0 && suggestionItems[activeIndex]
                ? `${listboxId}-option-${suggestionItems[activeIndex].id}`
                : undefined
            }
            autoComplete="off"
            onChange={(e) => {
              const next = e.target.value;
              setRawQuery(next);
              setActiveIndex(-1);
              setDropdownOpen(next.trim().length >= 1);
            }}
            onFocus={() => {
              if (trimmedRaw.length >= 1) setDropdownOpen(true);
            }}
            onKeyDown={handleSearchKeyDown}
            placeholder={t.searchPlaceholder}
            leftIcon={<Search className="h-4 w-4" />}
            rightSlot={
              rawQuery ? (
                <button
                  type="button"
                  aria-label={t.clearSearch}
                  onClick={() => {
                    setRawQuery('');
                    setDropdownOpen(false);
                    setActiveIndex(-1);
                  }}
                  className="inline-flex h-7 w-7 items-center justify-center rounded text-zinc-400 hover:bg-zinc-800 hover:text-white"
                >
                  <X className="h-3.5 w-3.5" />
                </button>
              ) : null
            }
          />

          {dropdownVisible && (
            <div className="absolute left-0 right-0 top-full z-30 mt-1.5 overflow-hidden rounded-[4px] border border-zinc-800 bg-[#111114] shadow-[0_18px_44px_-14px_rgba(0,0,0,0.95)]">
              {suggestionItems.length > 0 ? (
                <ul
                  id={listboxId}
                  role="listbox"
                  aria-label={t.titleSuggestionsAria}
                  className="max-h-96 overflow-y-auto"
                >
                  {suggestionItems.map((item, index) => {
                    const title = formatTitle(item);
                    const altTitle =
                      item.canonicalTitle !== title
                        ? item.canonicalTitle
                        : item.englishTitle && item.englishTitle !== title
                          ? item.englishTitle
                          : null;
                    const rating = item.amaneScore ?? item.globalScore;
                    const itemGenres = (item.genres ?? [])
                      .slice(0, 2)
                      .map((g) => formatGenreLabel(g, lang))
                      .join(', ');
                    const meta = [
                      item.format,
                      item.seasonYear ? String(item.seasonYear) : null,
                      itemGenres || null,
                    ]
                      .filter(Boolean)
                      .join(' · ');
                    const isActive = index === activeIndex;
                    return (
                      <li
                        key={item.id}
                        id={`${listboxId}-option-${item.id}`}
                        role="option"
                        aria-selected={isActive}
                        onMouseDown={(e) => e.preventDefault()}
                        onMouseEnter={() => setActiveIndex(index)}
                        onClick={() => goToAnime(item.id)}
                        className={`flex cursor-pointer items-center gap-3 px-3 py-2 transition-colors ${
                          isActive ? 'bg-[#E11D48]/15' : 'hover:bg-zinc-800/60'
                        }`}
                      >
                        <div className="h-12 w-8 shrink-0 overflow-hidden rounded-[3px] bg-[#111114] ring-1 ring-white/10">
                          <CoverImage src={item.coverImageUrl} title={title} compact />
                        </div>
                        <div className="min-w-0 flex-1">
                          <div className="flex items-baseline justify-between gap-2">
                            <span className="truncate text-sm font-semibold text-white">{title}</span>
                            {rating != null && (
                              <span className="shrink-0 font-mono text-xs text-zinc-200">
                                ★ {rating.toFixed(1)}
                              </span>
                            )}
                          </div>
                          <p className="truncate font-mono text-[11px] uppercase tracking-wider text-zinc-400">
                            {altTitle ? `${altTitle} · ` : ''}
                            {meta}
                          </p>
                        </div>
                      </li>
                    );
                  })}
                </ul>
              ) : (
                <p role="status" className="px-3 py-3 text-sm text-zinc-400">
                  {suggestLoading || searchLoading ? t.searchingTitles : t.noMatchesYet}
                </p>
              )}
            </div>
          )}
        </div>

        <div className="flex flex-wrap items-end gap-4">
          <div className="space-y-1.5">
            <span className="block text-sm font-medium text-zinc-300">{t.formatLabel}</span>
            <div role="group" aria-label={t.filterByFormatAria} className="flex flex-wrap items-center gap-1">
              {formats.map((f) => (
                <button
                  key={f.value || 'ALL'}
                  type="button"
                  aria-pressed={format === f.value}
                  onClick={() => setFormat(f.value)}
                  className={`min-h-9 rounded-[4px] px-3 py-1.5 font-mono text-xs uppercase tracking-wider transition-all active:scale-[0.98] ${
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

          <div className="w-52">
            <SelectField
              label={t.genreLabel}
              compact
              value={genre}
              onChange={(e) => updateGenre(e.target.value)}
            >
              <option value="">{t.allGenresLabel}</option>
              {genreOptions.map((g) => (
                <option key={g} value={g}>
                  {formatGenreLabel(g, lang)}
                </option>
              ))}
            </SelectField>
          </div>

          {(rawQuery !== '' || format !== '' || genre !== '') && (
            <Button variant="secondary" size="sm" onClick={clearFilters}>
              {t.clearFilters}
            </Button>
          )}
        </div>
      </section>

      {catalogDegraded && (
        <div
          role="status"
          className="flex items-start gap-3 rounded-[4px] border border-amber-500/40 bg-amber-950/30 px-4 py-3 text-sm text-amber-100"
        >
          <Info className="mt-0.5 h-4 w-4 shrink-0 text-amber-400" aria-hidden="true" />
          <p>{t.catalogDegradedBanner}</p>
        </div>
      )}

      {isSearching ? (
        <section className="space-y-6">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-zinc-800/90 pb-4">
            <div className="flex items-baseline gap-3">
              <h1 className="font-display text-xl font-bold tracking-tight text-white">{t.resultsTitle}</h1>
              <span className="font-mono text-xs text-zinc-400">
                {searchLoading
                  ? t.searching
                  : formatMessage(t.worksFoundCount, { count: searchData?.totalElements ?? 0 })}
              </span>
            </div>
            <Button variant="secondary" size="sm" onClick={clearFilters}>
              {t.clearFilters}
            </Button>
          </div>

          {searchLoading && !searchData ? (
            <AnimeGridSkeleton count={6} />
          ) : searchData && searchData.content.length === 0 ? (
            <div className="space-y-3 py-16 text-center">
              <p className="text-base font-medium text-zinc-200">{t.searchEmptyTitle}</p>
              <p className="text-sm text-zinc-400">{t.searchEmptyHint}</p>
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
            <section className="grid gap-6 border-b border-zinc-800/90 pb-10 md:grid-cols-[156px_1fr_auto] md:items-end">
              <Link
                to={`/anime/${spotlight.id}`}
                className="aspect-[2/3] w-40 overflow-hidden rounded-[4px] bg-[#111114] ring-1 ring-white/15 transition-all hover:ring-[#E11D48] md:w-full"
              >
                <CoverImage src={spotlight.coverImageUrl} title={formatTitle(spotlight)} />
              </Link>

              <div className="space-y-3">
                <div className="flex flex-wrap items-center gap-2 font-mono text-xs uppercase tracking-[0.16em] text-zinc-400">
                  <span className="font-semibold text-[#E11D48]">{t.featuredToday}</span>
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
                    className="inline-flex min-h-10 items-center gap-1.5 rounded-[4px] border border-zinc-700 px-4 py-2 text-sm font-medium text-zinc-100 transition-colors hover:border-zinc-500 hover:bg-zinc-900"
                  >
                    <span>{t.viewFullDetails}</span>
                    <ArrowUpRight className="h-4 w-4" aria-hidden="true" />
                  </Link>
                  <span className="font-mono text-xs text-zinc-400">
                    {spotlight.totalEpisodes
                      ? formatMessage(t.episodesCount, { count: spotlight.totalEpisodes })
                      : t.airingBadge}
                  </span>
                </div>
              </div>

              {!user && (
                <div className="space-y-3 border-t border-zinc-800 pt-4 md:max-w-[260px] md:border-l md:border-t-0 md:pl-6 md:pt-0">
                  <p className="text-sm leading-relaxed text-zinc-300">{t.guestExploreCta}</p>
                  <Button
                    variant="primary"
                    size="md"
                    fullWidth
                    leftIcon={<LogIn className="h-4 w-4" aria-hidden="true" />}
                    onClick={() => void loginWithOidc()}
                  >
                    {t.signIn}
                  </Button>
                </div>
              )}
            </section>
          )}

          {communityTop && communityTop.items.length > 0 && (
            <section className="space-y-6">
              <div className="flex items-baseline gap-3 border-b border-zinc-800/90 pb-3">
                <span className="font-mono text-xs text-[#E11D48]">01</span>
                <h2 className="font-display text-lg font-bold uppercase tracking-wider text-white">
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
              <h2 className="font-display text-lg font-bold uppercase tracking-wider text-white">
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
                <h2 className="font-display text-lg font-bold uppercase tracking-wider text-white">
                  {t.seasonalTitle}
                </h2>
                <span className="font-mono text-xs text-zinc-400">
                  {translateSeason(seasonal?.season ?? 'FALL', t)} {seasonal?.seasonYear ?? 2026}
                </span>
              </div>

              <div role="group" aria-label={t.sortSeasonalAria} className="flex items-center gap-2 font-mono text-xs">
                <button
                  type="button"
                  aria-pressed={seasonalSort === 'POPULARITY'}
                  onClick={() => setSeasonalSort('POPULARITY')}
                  className={`min-h-9 px-2 transition-colors ${
                    seasonalSort === 'POPULARITY'
                      ? 'border-b-2 border-[#E11D48] font-semibold text-white'
                      : 'text-zinc-400 hover:text-zinc-100'
                  }`}
                >
                  {t.mostPopular}
                </button>
                <button
                  type="button"
                  aria-pressed={seasonalSort === 'SCORE'}
                  onClick={() => setSeasonalSort('SCORE')}
                  className={`min-h-9 px-2 transition-colors ${
                    seasonalSort === 'SCORE'
                      ? 'border-b-2 border-[#E11D48] font-semibold text-white'
                      : 'text-zinc-400 hover:text-zinc-100'
                  }`}
                >
                  {t.highestRated}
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
