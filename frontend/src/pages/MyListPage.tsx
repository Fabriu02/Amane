import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowRightLeft, Minus, Plus, RotateCcw, Search, StickyNote, Trash2, X, XCircle } from 'lucide-react';
import { useEffect, useMemo, useState, type KeyboardEvent } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { AnimeEntryResponse, WatchStatus } from '../api/types';
import { CoverImage } from '../components/CoverImage';
import { MalTransferModal } from '../components/MalTransferModal';
import { ListRowSkeleton } from '../components/Skeletons';
import {
  Button,
  ConfirmModal,
  SelectField,
  Tabs,
  TextArea,
  TextInput,
  WatchStatusBadge,
  useToast,
  type TabOption,
} from '../components/ui';
import { formatMessage, useI18n } from '../i18n/I18nContext';
import { CANONICAL_GENRES, formatGenreLabel, scoreFlexibleAnimeMatch } from '../utils/animeSearch';

function chipClass(active: boolean): string {
  return `min-h-8 rounded-[4px] px-3 py-1 font-mono text-xs uppercase tracking-wider transition-all active:scale-[0.98] ${
    active
      ? 'bg-[#E11D48] font-semibold text-white'
      : 'border border-zinc-800 bg-[#111114] text-zinc-300 hover:border-zinc-600 hover:text-white'
  }`;
}

function EpisodeProgressControl({
  episodesWatched,
  totalEpisodes,
  busy,
  onDecrement,
  onIncrement,
  onSet,
}: {
  episodesWatched: number;
  totalEpisodes: number | null;
  busy: boolean;
  onDecrement: () => void;
  onIncrement: () => void;
  onSet: (targetEpisode: number) => void;
}) {
  const { t } = useI18n();
  const [draft, setDraft] = useState(String(episodesWatched));

  useEffect(() => {
    setDraft(String(episodesWatched));
  }, [episodesWatched]);

  function commit() {
    const trimmed = draft.trim();
    if (!trimmed) {
      setDraft(String(episodesWatched));
      return;
    }
    const parsed = Number.parseInt(trimmed, 10);
    if (Number.isNaN(parsed) || parsed < 0) {
      setDraft(String(episodesWatched));
      return;
    }
    const clamped = totalEpisodes !== null ? Math.min(parsed, totalEpisodes) : parsed;
    setDraft(String(clamped));
    if (clamped !== episodesWatched) {
      onSet(clamped);
    }
  }

  function handleKeyDown(e: KeyboardEvent<HTMLInputElement>) {
    if (e.key === 'Enter') {
      e.currentTarget.blur();
    } else if (e.key === 'Escape') {
      setDraft(String(episodesWatched));
      e.currentTarget.blur();
    }
  }

  const atZero = episodesWatched <= 0;
  const atMax = totalEpisodes !== null && episodesWatched >= totalEpisodes;

  return (
    <div
      className="flex min-h-9 items-center rounded-[4px] border border-zinc-800 bg-[#111114]"
      title={t.episodeControlTitle}
    >
      <span title={atZero ? t.alreadyZeroEpisodes : undefined}>
        <button
          type="button"
          onClick={onDecrement}
          disabled={atZero || busy}
          aria-label={t.subtractEpisode}
          title={atZero ? t.alreadyZeroEpisodes : t.subtractEpisode}
          className="inline-flex h-9 w-9 items-center justify-center text-zinc-300 transition-all hover:bg-zinc-800 hover:text-white active:scale-95 disabled:cursor-not-allowed disabled:opacity-30"
        >
          <Minus className="h-4 w-4" />
        </button>
      </span>

      <div className="flex items-center gap-1 border-x border-zinc-800 px-2.5 py-0.5 font-mono text-sm">
        <input
          type="text"
          inputMode="numeric"
          disabled={busy}
          aria-label={t.episodesWatchedAria}
          value={draft}
          onFocus={(e) => e.currentTarget.select()}
          onChange={(e) => setDraft(e.target.value.replace(/[^0-9]/g, ''))}
          onBlur={commit}
          onKeyDown={handleKeyDown}
          className="w-11 bg-transparent py-0.5 text-right font-mono text-sm font-semibold text-white focus:outline-none disabled:opacity-50"
        />
        <span className="text-zinc-400">/{totalEpisodes ?? '∞'}</span>
      </div>

      <span title={atMax ? t.alreadyMaxEpisodes : undefined}>
        <button
          type="button"
          onClick={onIncrement}
          disabled={atMax || busy}
          aria-label={t.addEpisode}
          title={atMax ? t.alreadyMaxEpisodes : t.addEpisode}
          className="inline-flex h-9 w-9 items-center justify-center text-zinc-200 transition-all hover:bg-[#E11D48] hover:text-white active:scale-95 disabled:cursor-not-allowed disabled:opacity-30"
        >
          <Plus className="h-4 w-4" />
        </button>
      </span>
    </div>
  );
}

export function MyListPage() {
  const queryClient = useQueryClient();
  const { formatTitle, lang, t } = useI18n();
  const { notify } = useToast();

  const filterTabs: Array<TabOption<'ALL' | WatchStatus>> = [
    { value: 'ALL', label: t.statusTabAll },
    { value: 'WATCHING', label: t.statusTabWatching },
    { value: 'PLANNING', label: t.statusTabPlanning },
    { value: 'COMPLETED', label: t.statusTabCompleted },
    { value: 'ON_HOLD', label: t.statusTabOnHold },
    { value: 'DROPPED', label: t.statusTabDropped },
  ];

  const [tab, setTab] = useState<'ALL' | WatchStatus>('ALL');
  const [rawListQuery, setRawListQuery] = useState('');
  const [debouncedListQuery, setDebouncedListQuery] = useState('');
  const [selectedGenre, setSelectedGenre] = useState('');
  const [editingNoteId, setEditingNoteId] = useState<string | null>(null);
  const [noteDraft, setNoteDraft] = useState('');
  const [busyAnimeId, setBusyAnimeId] = useState<string | null>(null);
  const [entryToDelete, setEntryToDelete] = useState<AnimeEntryResponse | null>(null);
  const [transferOpen, setTransferOpen] = useState(false);

  const trimmedListQuery = rawListQuery.trim();

  useEffect(() => {
    if (!trimmedListQuery) {
      setDebouncedListQuery('');
      return;
    }
    const timer = setTimeout(() => {
      setDebouncedListQuery(trimmedListQuery);
    }, 250);
    return () => clearTimeout(timer);
  }, [trimmedListQuery]);

  const statusFilter = tab === 'ALL' ? undefined : tab;

  const { data: baseData, isLoading } = useQuery({
    queryKey: ['my-list', 'base', tab, selectedGenre],
    queryFn: () => api.getMyList(statusFilter, { genre: selectedGenre || undefined }),
  });

  const hasMorePagesOnServer = (baseData?.totalPages ?? 1) > 1;

  const { data: serverFilteredData } = useQuery({
    queryKey: ['my-list', 'filtered', tab, selectedGenre, debouncedListQuery],
    queryFn: () =>
      api.getMyList(statusFilter, {
        genre: selectedGenre || undefined,
        q: debouncedListQuery || undefined,
      }),
    enabled: debouncedListQuery.length >= 1 && hasMorePagesOnServer,
  });

  const { data: overviewData } = useQuery({
    queryKey: ['my-list', 'overview'],
    queryFn: () => api.getMyList(),
  });

  const genreCounts = useMemo(() => {
    const counts = new Map<string, number>();
    for (const entry of overviewData?.content ?? []) {
      for (const genre of entry.anime.genres ?? []) {
        counts.set(genre, (counts.get(genre) ?? 0) + 1);
      }
    }
    return counts;
  }, [overviewData]);

  const availableGenres = useMemo(() => {
    const present = Array.from(genreCounts.keys()).sort((a, b) => {
      const diff = (genreCounts.get(b) ?? 0) - (genreCounts.get(a) ?? 0);
      return diff !== 0 ? diff : a.localeCompare(b);
    });
    if (present.length === 0) {
      return [...CANONICAL_GENRES];
    }
    if (selectedGenre && !present.some((existing) => existing.toLowerCase() === selectedGenre.toLowerCase())) {
      present.push(selectedGenre);
    }
    return present;
  }, [genreCounts, selectedGenre]);

  const visibleEntries = useMemo(() => {
    const baseEntries = baseData?.content ?? [];
    if (!trimmedListQuery) {
      return baseEntries;
    }
    const scoredLocal = baseEntries
      .map((entry) => ({ entry, score: scoreFlexibleAnimeMatch(entry.anime, trimmedListQuery, lang) }))
      .filter((item) => item.score > 0)
      .sort((a, b) => b.score - a.score)
      .map((item) => item.entry);

    if (hasMorePagesOnServer && debouncedListQuery === trimmedListQuery && serverFilteredData) {
      const seen = new Set(scoredLocal.map((e) => e.id));
      const merged = [...scoredLocal];
      for (const remote of serverFilteredData.content) {
        if (!seen.has(remote.id)) {
          seen.add(remote.id);
          merged.push(remote);
        }
      }
      return merged;
    }
    return scoredLocal;
  }, [baseData, trimmedListQuery, lang, hasMorePagesOnServer, debouncedListQuery, serverFilteredData]);

  const hasActiveFilters = tab !== 'ALL' || selectedGenre !== '' || trimmedListQuery !== '';

  function clearListFilters() {
    setRawListQuery('');
    setDebouncedListQuery('');
    setSelectedGenre('');
    setTab('ALL');
  }

  async function refresh() {
    await queryClient.invalidateQueries({ queryKey: ['my-list'] });
    await queryClient.invalidateQueries({ queryKey: ['user-profile'] });
    await queryClient.invalidateQueries({ queryKey: ['user-list'] });
    await queryClient.invalidateQueries({ queryKey: ['discovery'] });
  }

  async function runAction(animeId: string, fn: () => Promise<unknown>, successMsg: string) {
    setBusyAnimeId(animeId);
    try {
      await fn();
      await refresh();
      notify(successMsg, 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : t.saveChangeError, 'error');
    } finally {
      setBusyAnimeId(null);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="font-mono text-xs uppercase tracking-[0.16em] text-zinc-400">{t.personalTrackerEyebrow}</p>
          <h1 className="mt-1 font-display text-2xl font-bold text-white sm:text-3xl">{t.myList}</h1>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Button
            variant="secondary"
            leftIcon={<ArrowRightLeft className="h-4 w-4" />}
            onClick={() => setTransferOpen(true)}
          >
            {t.malTransferOpen}
          </Button>
          <Link
            to="/"
            className="inline-flex min-h-10 items-center rounded-[4px] border border-zinc-700 px-4 py-2 text-sm font-medium text-zinc-100 transition-colors hover:border-zinc-500 hover:bg-zinc-900"
          >
            + {t.exploreCatalog}
          </Link>
        </div>
      </div>

      <Tabs label={t.filterByStatusAria} value={tab} options={filterTabs} onChange={setTab} />

      <div className="flex flex-col gap-3 border-b border-zinc-800/80 pb-5">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
          <div className="w-full sm:max-w-sm">
            <TextInput
              label={t.listSearchLabel}
              value={rawListQuery}
              onChange={(e) => setRawListQuery(e.target.value)}
              placeholder={t.listSearchPlaceholder}
              leftIcon={<Search className="h-4 w-4" />}
              rightSlot={
                rawListQuery ? (
                  <button
                    type="button"
                    aria-label={t.clearSearch}
                    onClick={() => setRawListQuery('')}
                    className="inline-flex h-7 w-7 items-center justify-center rounded text-zinc-400 hover:bg-zinc-800 hover:text-white"
                  >
                    <X className="h-3.5 w-3.5" />
                  </button>
                ) : null
              }
            />
          </div>
          {hasActiveFilters && (
            <Button variant="secondary" size="sm" onClick={clearListFilters}>
              {t.clearFilters}
            </Button>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label={t.genreLabel}>
          <button
            type="button"
            aria-pressed={selectedGenre === ''}
            onClick={() => setSelectedGenre('')}
            className={chipClass(selectedGenre === '')}
          >
            {t.allGenresLabel}
          </button>
          {availableGenres.map((genre) => {
            const count = genreCounts.get(genre) ?? 0;
            const active = selectedGenre.toLowerCase() === genre.toLowerCase();
            return (
              <button
                key={genre}
                type="button"
                aria-pressed={active}
                onClick={() => setSelectedGenre(genre)}
                className={chipClass(active)}
              >
                {formatGenreLabel(genre, lang)}
                {count > 0 ? ` (${count})` : ''}
              </button>
            );
          })}
        </div>
      </div>

      {isLoading ? (
        <ListRowSkeleton count={5} />
      ) : visibleEntries.length === 0 ? (
        hasActiveFilters ? (
          <div className="space-y-3 border-b border-zinc-800/80 py-16 text-center">
            <p className="text-base font-medium text-zinc-200">{t.listFilteredEmptyTitle}</p>
            <p className="text-sm text-zinc-400">{t.listFilteredEmptyHint}</p>
            <Button variant="secondary" size="sm" onClick={clearListFilters}>
              {t.clearFilters}
            </Button>
          </div>
        ) : (
          <div className="space-y-3 border-b border-zinc-800/80 py-16 text-center">
            <p className="text-base font-medium text-zinc-200">{t.listCategoryEmptyTitle}</p>
            <p className="text-sm text-zinc-400">{t.listCategoryEmptyHint}</p>
          </div>
        )
      ) : (
        <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
          {visibleEntries.map((entry) => {
            const total = entry.anime.totalEpisodes;
            const canComplete = total !== null && entry.anime.airingStatus === 'FINISHED';
            const canRewatch = entry.status === 'COMPLETED' && canComplete;
            const pct = total ? Math.min(100, Math.round((entry.episodesWatched / total) * 100)) : null;
            const shownTitle = formatTitle(entry.anime);
            const isBusy = busyAnimeId === entry.anime.id;

            return (
              <div key={entry.id} className="py-4 transition-colors hover:bg-white/[0.015]">
                <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
                  <div className="flex min-w-0 items-center gap-4">
                    <Link
                      to={`/anime/${entry.anime.id}`}
                      className="h-20 w-14 shrink-0 overflow-hidden rounded-[4px] bg-[#111114] ring-1 ring-white/10"
                    >
                      <CoverImage src={entry.anime.coverImageUrl} title={shownTitle} compact />
                    </Link>

                    <div className="min-w-0 flex-1 space-y-1.5">
                      <div className="flex flex-wrap items-center gap-2">
                        <Link
                          to={`/anime/${entry.anime.id}`}
                          className="truncate text-base font-semibold text-white transition-colors hover:text-[#E11D48]"
                        >
                          {shownTitle}
                        </Link>
                        {entry.rewatchActive && (
                          <span className="rounded-[3px] border border-[#E11D48]/50 bg-[#E11D48]/15 px-2 py-0.5 font-mono text-[11px] font-semibold uppercase text-rose-200">
                            {t.rewatchingBadge}
                          </span>
                        )}
                        {entry.rewatchCount > 0 && (
                          <span className="font-mono text-xs text-zinc-400">
                            ({entry.rewatchCount} {entry.rewatchCount === 1 ? t.rewatchSingular : t.rewatchPlural})
                          </span>
                        )}
                      </div>

                      <div className="flex flex-wrap items-center gap-3">
                        <WatchStatusBadge status={entry.status} />
                        <span className="font-mono text-xs uppercase text-zinc-400">{entry.anime.format}</span>
                        {pct !== null && (
                          <div className="h-1.5 w-28 overflow-hidden rounded-full bg-zinc-800" aria-hidden="true">
                            <div className="h-full bg-[#E11D48] transition-all" style={{ width: `${pct}%` }} />
                          </div>
                        )}
                      </div>

                      {(entry.anime.genres ?? []).length > 0 && (
                        <div className="flex flex-wrap gap-1">
                          {(entry.anime.genres ?? []).slice(0, 3).map((genre) => {
                            const active = selectedGenre.toLowerCase() === genre.toLowerCase();
                            const genreLabel = formatGenreLabel(genre, lang);
                            return (
                              <button
                                key={genre}
                                type="button"
                                onClick={() => setSelectedGenre(genre)}
                                aria-pressed={active}
                                title={formatMessage(t.filterListByGenreTitle, { genre: genreLabel })}
                                className={`rounded-[3px] border px-2 py-0.5 font-mono text-[11px] transition-colors ${
                                  active
                                    ? 'border-[#E11D48] bg-[#E11D48]/15 text-rose-200'
                                    : 'border-zinc-800 bg-[#111114] text-zinc-400 hover:border-[#E11D48] hover:text-white'
                                }`}
                              >
                                {genreLabel}
                              </button>
                            );
                          })}
                        </div>
                      )}
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center gap-2">
                    <EpisodeProgressControl
                      episodesWatched={entry.episodesWatched}
                      totalEpisodes={total}
                      busy={isBusy}
                      onDecrement={() =>
                        void runAction(
                          entry.anime.id,
                          () => api.updateProgress(entry.anime.id, 'DECREMENT'),
                          formatMessage(t.progressUpdatedToast, { title: shownTitle }),
                        )
                      }
                      onIncrement={() =>
                        void runAction(
                          entry.anime.id,
                          () => api.updateProgress(entry.anime.id, 'INCREMENT'),
                          formatMessage(t.progressIncrementedToast, { title: shownTitle }),
                        )
                      }
                      onSet={(target) =>
                        void runAction(
                          entry.anime.id,
                          () => api.updateProgress(entry.anime.id, 'SET', target),
                          formatMessage(t.progressSetToast, { count: target }),
                        )
                      }
                    />

                    <SelectField
                      label={formatMessage(t.entryStatusAria, { title: shownTitle })}
                      hideLabel
                      compact
                      disabled={isBusy}
                      value={entry.status}
                      onChange={(e) =>
                        void runAction(
                          entry.anime.id,
                          () => api.updateEntry(entry.anime.id, { status: e.target.value as WatchStatus }),
                          formatMessage(t.statusUpdatedToast, { title: shownTitle }),
                        )
                      }
                    >
                      <option value="WATCHING">{t.watchStatusWatching}</option>
                      <option value="PLANNING">{t.watchStatusPlanning}</option>
                      <option value="COMPLETED" disabled={!canComplete}>
                        {t.watchStatusCompleted} {!canComplete ? t.airingSuffix : ''}
                      </option>
                      <option value="ON_HOLD">{t.watchStatusOnHold}</option>
                      <option value="DROPPED">{t.watchStatusDropped}</option>
                    </SelectField>

                    <SelectField
                      label={formatMessage(t.entryScoreAria, { title: shownTitle })}
                      hideLabel
                      compact
                      disabled={isBusy}
                      value={entry.score ?? ''}
                      onChange={(e) => {
                        const nextScore = e.target.value ? Number(e.target.value) : null;
                        void runAction(
                          entry.anime.id,
                          () => api.updateEntry(entry.anime.id, { score: nextScore }),
                          nextScore
                            ? formatMessage(t.scoreSavedToast, { score: nextScore })
                            : t.scoreClearedToast,
                        );
                      }}
                    >
                      <option value="">{t.unrated}</option>
                      {[10, 9, 8, 7, 6, 5, 4, 3, 2, 1].map((n) => (
                        <option key={n} value={n}>
                          ★ {n}
                        </option>
                      ))}
                    </SelectField>

                    {canRewatch && !entry.rewatchActive && (
                      <Button
                        variant="secondary"
                        size="sm"
                        disabled={isBusy}
                        title={t.rewatchButtonTitle}
                        leftIcon={<RotateCcw className="h-3.5 w-3.5" />}
                        onClick={() =>
                          void runAction(
                            entry.anime.id,
                            () => api.startRewatch(entry.anime.id),
                            formatMessage(t.rewatchStartedToast, { title: shownTitle }),
                          )
                        }
                      >
                        {t.rewatchButton}
                      </Button>
                    )}

                    {entry.rewatchActive && (
                      <Button
                        variant="secondary"
                        tone="danger"
                        size="sm"
                        disabled={isBusy}
                        title={t.cancelRewatchButtonTitle}
                        leftIcon={<XCircle className="h-3.5 w-3.5" />}
                        onClick={() =>
                          void runAction(
                            entry.anime.id,
                            () => api.cancelRewatch(entry.anime.id),
                            t.rewatchCancelledToast,
                          )
                        }
                      >
                        {t.cancelRewatchButton}
                      </Button>
                    )}

                    <button
                      type="button"
                      onClick={() => {
                        if (editingNoteId === entry.id) {
                          setEditingNoteId(null);
                        } else {
                          setEditingNoteId(entry.id);
                          setNoteDraft(entry.notes ?? '');
                        }
                      }}
                      aria-label={formatMessage(t.personalNoteAria, { title: shownTitle })}
                      aria-expanded={editingNoteId === entry.id}
                      title={entry.notes ? t.editPersonalNoteTitle : t.addPersonalNoteTitle}
                      className={`inline-flex h-9 w-9 items-center justify-center rounded-[4px] border transition-all active:scale-95 ${
                        entry.notes
                          ? 'border-[#E11D48]/60 bg-[#E11D48]/15 text-rose-200'
                          : 'border-zinc-800 bg-[#111114] text-zinc-400 hover:border-zinc-600 hover:text-white'
                      }`}
                    >
                      <StickyNote className="h-4 w-4" />
                    </button>

                    <button
                      type="button"
                      onClick={() => setEntryToDelete(entry)}
                      aria-label={formatMessage(t.removeFromListAria, { title: shownTitle })}
                      title={t.removeFromListTitle}
                      className="inline-flex h-9 w-9 items-center justify-center rounded-[4px] border border-zinc-800 bg-[#111114] text-zinc-400 transition-all hover:border-red-500/60 hover:text-red-300 active:scale-95"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>

                {editingNoteId === entry.id && (
                  <div className="mt-4 space-y-3 rounded-[4px] border border-zinc-800 bg-[#111114]/60 p-4 sm:ml-18">
                    <TextArea
                      label={t.personalNoteLabel}
                      value={noteDraft}
                      onChange={(e) => setNoteDraft(e.target.value)}
                      maxLength={500}
                      rows={2}
                      placeholder={t.personalNotePlaceholder}
                      hint={t.personalNoteHint}
                    />
                    <div className="flex justify-end gap-2">
                      <Button variant="secondary" size="sm" onClick={() => setEditingNoteId(null)} disabled={isBusy}>
                        {t.cancel}
                      </Button>
                      <Button
                        variant="primary"
                        size="sm"
                        loading={isBusy}
                        loadingText={t.saving}
                        onClick={async () => {
                          await runAction(
                            entry.anime.id,
                            () => api.updateEntry(entry.anime.id, { notes: noteDraft.trim() || null }),
                            t.noteSavedToast,
                          );
                          setEditingNoteId(null);
                        }}
                      >
                        {t.saveNote}
                      </Button>
                    </div>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      <ConfirmModal
        open={entryToDelete !== null}
        title={t.removeEntryConfirmTitle}
        description={
          entryToDelete
            ? formatMessage(t.removeEntryConfirmDescription, { title: formatTitle(entryToDelete.anime) })
            : ''
        }
        confirmLabel={t.removeFromListTitle}
        loading={entryToDelete !== null && busyAnimeId === entryToDelete.anime.id}
        onCancel={() => setEntryToDelete(null)}
        onConfirm={async () => {
          if (!entryToDelete) return;
          const target = entryToDelete;
          await runAction(
            target.anime.id,
            () => api.deleteEntry(target.anime.id),
            formatMessage(t.entryRemovedToast, { title: formatTitle(target.anime) }),
          );
          setEntryToDelete(null);
        }}
      />

      <MalTransferModal open={transferOpen} onClose={() => setTransferOpen(false)} />
    </div>
  );
}
