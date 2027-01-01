import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  Award,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  Info,
  LayoutGrid,
  List,
  RefreshCw,
  Star,
  X,
} from 'lucide-react';
import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type {
  AnimeDetail,
  AnimeEpisodeHeatmapCell,
  AnimeEpisodeItem,
  EpisodeConfidenceLabel,
} from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { formatMessage, useI18n } from '../i18n/I18nContext';
import { Button, ToggleSwitch, useToast } from './ui';

const PAGE_SIZE = 25;
const SCORE_VALUES = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10] as const;
type EpisodesViewMode = 'heatmap' | 'list';

interface HeatmapLegendItem {
  tag: string;
  labelKey:
    | 'heatmapLegend9'
    | 'heatmapLegend8'
    | 'heatmapLegend7'
    | 'heatmapLegend6'
    | 'heatmapLegendBelow6'
    | 'heatmapLegendNoScore';
  swatchClass: string;
}

const HEATMAP_LEGEND: HeatmapLegendItem[] = [
  { tag: '>=9.0', labelKey: 'heatmapLegend9', swatchClass: 'bg-emerald-500/20 border-emerald-400/50 text-emerald-200' },
  { tag: '8.0+', labelKey: 'heatmapLegend8', swatchClass: 'bg-green-500/15 border-green-400/40 text-green-200' },
  { tag: '7.0+', labelKey: 'heatmapLegend7', swatchClass: 'bg-amber-500/15 border-amber-400/40 text-amber-200' },
  { tag: '6.0+', labelKey: 'heatmapLegend6', swatchClass: 'bg-orange-500/15 border-orange-400/40 text-orange-200' },
  { tag: '<6.0', labelKey: 'heatmapLegendBelow6', swatchClass: 'bg-rose-500/20 border-rose-400/50 text-rose-200' },
  { tag: '—', labelKey: 'heatmapLegendNoScore', swatchClass: 'bg-[#111114] border-zinc-800 text-zinc-400' },
];

function hasCommunityRating(
  cell: Pick<AnimeEpisodeHeatmapCell, 'communityScore' | 'voteCount'>,
): boolean {
  return cell.communityScore != null && cell.voteCount > 0;
}

function getDisplayScore(
  cell: Pick<AnimeEpisodeHeatmapCell, 'communityScore' | 'voteCount' | 'externalScore'>,
): string {
  if (hasCommunityRating(cell) && cell.communityScore != null) return cell.communityScore.toFixed(1);
  if (cell.externalScore != null) return cell.externalScore.toFixed(1);
  return '—';
}

function getHeatmapCellClasses(
  cell: Pick<AnimeEpisodeHeatmapCell, 'aired' | 'communityScore' | 'voteCount' | 'externalScore'>,
): string {
  const score = hasCommunityRating(cell) ? cell.communityScore : cell.externalScore;
  if (!cell.aired || score == null) {
    return `bg-[#111114] border-zinc-800 text-zinc-400 hover:border-zinc-600 ${!cell.aired ? 'opacity-50' : ''}`.trim();
  }
  if (score >= 9.0) return 'bg-emerald-500/20 border-emerald-400/50 text-emerald-200 hover:border-emerald-300';
  if (score >= 8.0) return 'bg-green-500/15 border-green-400/40 text-green-200 hover:border-green-300';
  if (score >= 7.0) return 'bg-amber-500/15 border-amber-400/40 text-amber-200 hover:border-amber-300';
  if (score >= 6.0) return 'bg-orange-500/15 border-orange-400/40 text-orange-200 hover:border-orange-300';
  return 'bg-rose-500/20 border-rose-400/50 text-rose-200 hover:border-rose-300';
}

function confidenceText(
  label: EpisodeConfidenceLabel | null,
  t: ReturnType<typeof useI18n>['t'],
): string | null {
  if (label === 'REPRESENTATIVE_SAMPLE') return t.representative;
  if (label === 'IN_CALIBRATION') return t.calibrating;
  return null;
}

interface EpisodeBadgesProps {
  aired: boolean;
  isFiller: boolean;
  isRecap: boolean;
}

function EpisodeBadges({ aired, isFiller, isRecap }: EpisodeBadgesProps) {
  const { t } = useI18n();
  if (aired && !isFiller && !isRecap) return null;

  return (
    <div className="flex flex-wrap items-center gap-1.5">
      {isFiller && (
        <span className="rounded-[3px] border border-amber-500/40 bg-amber-500/10 px-1.5 py-0.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-amber-300">
          {t.episodeBadgeFiller}
        </span>
      )}
      {isRecap && (
        <span className="rounded-[3px] border border-zinc-700 bg-zinc-800/70 px-1.5 py-0.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-zinc-300">
          {t.episodeBadgeRecap}
        </span>
      )}
      {!aired && (
        <span className="rounded-[3px] border border-zinc-700 bg-zinc-900 px-1.5 py-0.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-zinc-400">
          {t.episodeBadgeUpcoming}
        </span>
      )}
    </div>
  );
}

function ScoreSourcesFootnote() {
  const { t } = useI18n();
  return (
    <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 rounded-[4px] border border-zinc-800/80 bg-[#09090B]/70 px-3 py-2 text-[11px] text-zinc-400">
      <span className="inline-flex items-center gap-1.5 font-mono uppercase tracking-wider text-zinc-300">
        <Info className="h-3.5 w-3.5 text-zinc-400" aria-hidden="true" />
        <span>{t.episodesSourcesLabel}</span>
      </span>
      <span>
        <strong className="font-mono font-semibold text-amber-300">{t.episodesSourceAmaneBadge}</strong>
        {' — '}
        {t.episodesSourceAmaneDesc}
      </span>
      <span className="hidden text-zinc-700 sm:inline" aria-hidden="true">
        ·
      </span>
      <span>
        <strong className="font-mono font-semibold text-zinc-200">{t.episodesSourceMalBadge}</strong>
        {' — '}
        {t.episodesSourceMalDesc}
      </span>
    </div>
  );
}

interface EpisodeDetailedSourcesProps {
  communityScore: number | null;
  voteCount: number;
  confidenceLabel: EpisodeConfidenceLabel | null;
  externalScore: number | null;
}

function EpisodeDetailedSources({
  communityScore,
  voteCount,
  confidenceLabel,
  externalScore,
}: EpisodeDetailedSourcesProps) {
  const { t } = useI18n();
  const confidence = confidenceText(confidenceLabel, t);
  const hasAmane = communityScore != null && voteCount > 0;

  return (
    <div className="grid gap-2 sm:grid-cols-2">
      <div className="flex items-center justify-between gap-2 rounded-[4px] border border-zinc-800/90 bg-[#111114] px-3 py-2">
        <span className="font-mono text-[11px] uppercase tracking-wider text-zinc-400">
          {t.episodeSourceDetailAmane}
        </span>
        {hasAmane ? (
          <div className="flex flex-wrap items-center justify-end gap-1.5 font-mono text-xs">
            <span className="inline-flex items-center gap-1 font-bold text-white">
              <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" aria-hidden="true" />
              {communityScore.toFixed(2)}
            </span>
            <span className="text-zinc-400">
              ({formatMessage(t.episodeVotesCount, { count: voteCount })}
              {confidence ? ` · ${confidence}` : ''})
            </span>
          </div>
        ) : (
          <span className="font-mono text-xs text-zinc-500">{t.episodeNoCommunityScore}</span>
        )}
      </div>

      <div className="flex items-center justify-between gap-2 rounded-[4px] border border-zinc-800/90 bg-[#111114] px-3 py-2">
        <span className="font-mono text-[11px] uppercase tracking-wider text-zinc-400">
          {t.episodeSourceDetailMal}
        </span>
        {externalScore != null ? (
          <span className="font-mono text-xs font-semibold text-zinc-200">
            {externalScore.toFixed(2)} <span className="text-zinc-500">/ 10</span>
          </span>
        ) : (
          <span className="font-mono text-xs text-zinc-500">{t.episodeNoExternalScore}</span>
        )}
      </div>
    </div>
  );
}

interface CompactRowScoreProps {
  communityScore: number | null;
  voteCount: number;
  externalScore: number | null;
}

function CompactRowScore({ communityScore, voteCount, externalScore }: CompactRowScoreProps) {
  const { t } = useI18n();
  const hasAmane = communityScore != null && voteCount > 0;

  if (hasAmane) {
    return (
      <div className="flex items-center gap-2 font-mono text-xs">
        <span className="inline-flex items-center gap-1 rounded-[3px] border border-amber-500/30 bg-amber-500/10 px-2 py-0.5 font-semibold text-amber-200">
          <span className="text-[10px] uppercase tracking-wider text-amber-300/90">
            {t.episodeSourceTagAmane}
          </span>
          <Star className="h-3 w-3 fill-amber-400 text-amber-400" aria-hidden="true" />
          <span>{communityScore.toFixed(2)}</span>
        </span>
        {externalScore != null && (
          <span className="hidden text-[11px] text-zinc-400 md:inline">
            {t.episodeSourceTagMal} {externalScore.toFixed(2)}
          </span>
        )}
      </div>
    );
  }

  if (externalScore != null) {
    return (
      <span className="inline-flex items-center gap-1.5 rounded-[3px] border border-zinc-800 bg-[#09090B] px-2 py-0.5 font-mono text-xs text-zinc-200">
        <span className="text-[10px] uppercase tracking-wider text-zinc-400">
          {t.episodeSourceTagMal}
        </span>
        <span className="font-semibold">{externalScore.toFixed(2)}</span>
      </span>
    );
  }

  return <span className="font-mono text-xs text-zinc-500">—</span>;
}

interface EpisodeRatingControlProps {
  episodeNumber: number;
  episodeTitle: string;
  aired: boolean;
  userScore: number | null;
  busy: boolean;
  onRate: (episodeNumber: number, score: number) => void;
  onClear: (episodeNumber: number) => void;
}

function EpisodeRatingControl({
  episodeNumber,
  episodeTitle,
  aired,
  userScore,
  busy,
  onRate,
  onClear,
}: EpisodeRatingControlProps) {
  const { t } = useI18n();
  const disabled = !aired || busy;
  const disabledTitle = !aired ? t.episodeNotAiredDisabledReason : undefined;

  return (
    <div className="flex flex-wrap items-center gap-1.5">
      <span className="mr-1 font-mono text-[11px] uppercase tracking-wider text-zinc-400">
        {t.episodeYourScoreLabel}:
      </span>
      <div
        role="group"
        aria-label={formatMessage(t.episodeScoreAria, { number: episodeNumber, title: episodeTitle })}
        className="flex flex-wrap items-center gap-1"
      >
        {SCORE_VALUES.map((score) => {
          const isSelected = userScore === score;
          return (
            <button
              key={score}
              type="button"
              disabled={disabled}
              title={disabledTitle}
              aria-pressed={isSelected}
              aria-label={`${formatMessage(t.episodeRatingSelectAria, { number: episodeNumber })}: ${score}`}
              onClick={() => onRate(episodeNumber, score)}
              className={[
                'h-7 min-w-7 rounded-[3px] border px-1.5 font-mono text-xs font-semibold transition-colors',
                'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#E11D48]',
                isSelected
                  ? 'border-[#E11D48] bg-[#E11D48] text-white'
                  : 'border-zinc-800 bg-[#111114] text-zinc-300 hover:border-zinc-600 hover:text-white',
                disabled ? 'cursor-not-allowed opacity-45' : '',
              ].join(' ')}
            >
              {score}
            </button>
          );
        })}
      </div>

      {userScore != null && (
        <button
          type="button"
          disabled={disabled}
          title={disabledTitle}
          onClick={() => onClear(episodeNumber)}
          className="ml-1 inline-flex h-7 items-center gap-1 rounded-[3px] border border-zinc-800 bg-transparent px-2 font-mono text-[11px] text-zinc-400 transition-colors hover:border-zinc-600 hover:text-zinc-200 disabled:cursor-not-allowed disabled:opacity-45"
        >
          <X className="h-3 w-3" aria-hidden="true" />
          <span>{t.episodeClearRating}</span>
        </button>
      )}
    </div>
  );
}

export function AnimeEpisodesSection({ anime }: { anime: AnimeDetail }) {
  const { user } = useAuth();
  const { formatTitle, t } = useI18n();
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const [viewMode, setViewMode] = useState<EpisodesViewMode>('heatmap');
  const [page, setPage] = useState(0);
  const [selectedEpisodeNumber, setSelectedEpisodeNumber] = useState<number | null>(null);
  const [hideFiller, setHideFiller] = useState(false);
  const [mutatingEpisode, setMutatingEpisode] = useState<number | null>(null);

  useEffect(() => {
    setViewMode('heatmap');
    setPage(0);
    setSelectedEpisodeNumber(null);
    setHideFiller(false);
  }, [anime.id]);

  const {
    data: overview,
    isLoading,
    isFetching,
    isError,
    refetch,
  } = useQuery({
    queryKey: ['anime-episodes', anime.id, page, PAGE_SIZE],
    queryFn: () => api.getAnimeEpisodes(anime.id, page, PAGE_SIZE),
    enabled: Boolean(anime.id),
  });

  const isActiveUser = user?.accountStatus === 'ACTIVE';
  const animeTitle = formatTitle(anime);

  async function handleRateEpisode(episodeNumber: number, score: number) {
    setMutatingEpisode(episodeNumber);
    try {
      await api.rateAnimeEpisode(anime.id, episodeNumber, score);
      await queryClient.invalidateQueries({ queryKey: ['anime-episodes', anime.id] });
      notify(formatMessage(t.episodesRatingSavedToast, { score, number: episodeNumber }), 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : t.episodesRatingError, 'error');
    } finally {
      setMutatingEpisode(null);
    }
  }

  async function handleClearEpisodeRating(episodeNumber: number) {
    setMutatingEpisode(episodeNumber);
    try {
      await api.deleteAnimeEpisodeRating(anime.id, episodeNumber);
      await queryClient.invalidateQueries({ queryKey: ['anime-episodes', anime.id] });
      notify(formatMessage(t.episodesRatingClearedToast, { number: episodeNumber }), 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : t.episodesRatingError, 'error');
    } finally {
      setMutatingEpisode(null);
    }
  }

  function handleSelectEpisode(episodeNumber: number, toggleIfSame = false) {
    if (toggleIfSame && selectedEpisodeNumber === episodeNumber) {
      setSelectedEpisodeNumber(null);
      return;
    }
    setSelectedEpisodeNumber(episodeNumber);
    const targetPage = Math.floor((episodeNumber - 1) / PAGE_SIZE);
    if (targetPage >= 0 && targetPage !== page) {
      setPage(targetPage);
    }
  }

  const summary = overview?.summary;
  const heatmap = overview?.heatmap ?? [];
  const hasFillers = heatmap.some((cell) => cell.isFiller);
  const visibleHeatmap = hideFiller ? heatmap.filter((cell) => !cell.isFiller) : heatmap;
  const pageContent = overview?.page.content ?? [];
  const visibleRows = hideFiller ? pageContent.filter((ep) => !ep.isFiller) : pageContent;

  const selectedFromPage: AnimeEpisodeItem | undefined =
    selectedEpisodeNumber != null
      ? pageContent.find((ep) => ep.episodeNumber === selectedEpisodeNumber)
      : undefined;
  const selectedFromHeatmap: AnimeEpisodeHeatmapCell | undefined =
    selectedEpisodeNumber != null
      ? heatmap.find((cell) => cell.episodeNumber === selectedEpisodeNumber)
      : undefined;
  const selectedEpisode = selectedFromPage ?? selectedFromHeatmap;

  const currentVisibleIndex =
    selectedEpisodeNumber != null
      ? visibleHeatmap.findIndex((cell) => cell.episodeNumber === selectedEpisodeNumber)
      : -1;
  const prevEpisodeNumber =
    currentVisibleIndex > 0 ? visibleHeatmap[currentVisibleIndex - 1].episodeNumber : null;
  const nextEpisodeNumber =
    currentVisibleIndex >= 0 && currentVisibleIndex + 1 < visibleHeatmap.length
      ? visibleHeatmap[currentVisibleIndex + 1].episodeNumber
      : null;

  const isNotYetAiredOrEmpty =
    anime.airingStatus === 'NOT_YET_AIRED' || (summary != null && summary.knownEpisodesCount === 0);

  return (
    <section className="space-y-5 pt-4" aria-labelledby="episodes-section-heading">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-zinc-800/90 pb-3">
        <div className="flex flex-wrap items-baseline gap-3">
          <span className="font-mono text-xs text-[#E11D48]">{t.episodesSectionEyebrow}</span>
          <h2
            id="episodes-section-heading"
            className="font-display text-lg font-bold uppercase tracking-wider text-white"
          >
            {t.episodesSectionTitle}
          </h2>
          {summary && summary.knownEpisodesCount > 0 && (
            <span className="font-mono text-xs text-zinc-400">
              {formatMessage(t.episodesSummaryCount, {
                aired: summary.airedEpisodesCount,
                rated: summary.ratedEpisodesCount,
              })}
            </span>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          {summary?.highestRatedEpisodeNumber != null && summary.highestRatedEpisodeScore != null && (
            <button
              type="button"
              onClick={() => handleSelectEpisode(summary.highestRatedEpisodeNumber!)}
              className="inline-flex items-center gap-2 rounded-[4px] border border-emerald-500/40 bg-emerald-500/10 px-2.5 py-1 font-mono text-xs text-emerald-200 transition-colors hover:border-emerald-400"
            >
              <Award className="h-3.5 w-3.5 text-emerald-400" aria-hidden="true" />
              <span className="uppercase tracking-wider text-emerald-300/90">{t.bestEpisodeLabel}:</span>
              <span className="font-semibold text-white">
                {formatMessage(t.episodeBestPill, {
                  number: summary.highestRatedEpisodeNumber,
                  score: summary.highestRatedEpisodeScore.toFixed(2),
                })}
              </span>
            </button>
          )}

          {summary && summary.knownEpisodesCount > 0 && (
            <div
              role="group"
              aria-label={t.episodesViewSwitchAria}
              className="inline-flex items-center rounded-[4px] border border-zinc-800 bg-[#111114] p-0.5"
            >
              <button
                type="button"
                aria-pressed={viewMode === 'heatmap'}
                onClick={() => setViewMode('heatmap')}
                className={[
                  'inline-flex items-center gap-1.5 rounded-[3px] px-2.5 py-1 font-mono text-xs font-semibold transition-colors',
                  viewMode === 'heatmap'
                    ? 'bg-[#E11D48] text-white'
                    : 'text-zinc-400 hover:text-zinc-200',
                ].join(' ')}
              >
                <LayoutGrid className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t.episodesViewHeatmap}</span>
              </button>
              <button
                type="button"
                aria-pressed={viewMode === 'list'}
                onClick={() => setViewMode('list')}
                className={[
                  'inline-flex items-center gap-1.5 rounded-[3px] px-2.5 py-1 font-mono text-xs font-semibold transition-colors',
                  viewMode === 'list'
                    ? 'bg-[#E11D48] text-white'
                    : 'text-zinc-400 hover:text-zinc-200',
                ].join(' ')}
              >
                <List className="h-3.5 w-3.5" aria-hidden="true" />
                <span>
                  {formatMessage(t.episodesViewList, { count: summary.knownEpisodesCount })}
                </span>
              </button>
            </div>
          )}
        </div>
      </div>

      {summary?.catalogDegraded && (
        <div
          role="status"
          className="flex flex-wrap items-center justify-between gap-2.5 rounded-[4px] border border-amber-500/30 bg-amber-500/10 px-3.5 py-2.5 text-xs text-amber-200"
        >
          <div className="flex items-center gap-2.5">
            <AlertTriangle className="h-4 w-4 shrink-0 text-amber-400" aria-hidden="true" />
            <span>{t.episodesCatalogDegradedNote}</span>
          </div>
          <button
            type="button"
            disabled={isFetching}
            onClick={() => void refetch()}
            className="inline-flex items-center gap-1.5 rounded-[3px] border border-amber-400/40 bg-amber-500/15 px-2.5 py-1 font-mono text-[11px] font-semibold text-amber-100 transition-colors hover:border-amber-300 hover:bg-amber-500/25 disabled:cursor-not-allowed disabled:opacity-50"
          >
            <RefreshCw className={`h-3 w-3 ${isFetching ? 'animate-spin' : ''}`} aria-hidden="true" />
            <span>{isFetching ? t.episodesRetryingSync : t.episodesRetrySync}</span>
          </button>
        </div>
      )}

      {isLoading ? (
        <div
          className="space-y-3 rounded-[6px] border border-zinc-800 bg-[#111114] p-5"
          aria-busy="true"
        >
          <div className="h-4 w-40 animate-pulse rounded bg-zinc-900" />
          <div className="grid grid-cols-6 gap-2 sm:grid-cols-10 md:grid-cols-14">
            {Array.from({ length: 12 }).map((_, idx) => (
              <div key={idx} className="h-12 animate-pulse rounded-[4px] bg-zinc-900" />
            ))}
          </div>
        </div>
      ) : isError ? (
        <div
          role="alert"
          className="rounded-[6px] border border-rose-500/40 bg-[#111114] p-5 text-sm text-rose-200"
        >
          {t.episodesLoadError}
        </div>
      ) : isNotYetAiredOrEmpty ? (
        <div className="rounded-[6px] border border-zinc-800 bg-[#111114] p-6 text-sm text-zinc-300">
          {anime.airingStatus === 'NOT_YET_AIRED' ? t.episodesNotYetAiredNote : t.episodesEmptyTitle}
        </div>
      ) : (
        overview && (
          <div className="space-y-4">
            {viewMode === 'heatmap' ? (
              /* VIEW 1: HEATMAP + SINGLE EPISODE INSPECTOR */
              <div className="space-y-4 rounded-[6px] border border-zinc-800 bg-[#111114] p-4 sm:p-5">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div className="flex flex-wrap items-center gap-4">
                    <h3 className="font-mono text-xs font-semibold uppercase tracking-[0.15em] text-zinc-300">
                      {t.episodesHeatmapTitle}
                    </h3>
                    {hasFillers && (
                      <ToggleSwitch
                        label={t.hideFillerToggle}
                        checked={hideFiller}
                        onChange={setHideFiller}
                      />
                    )}
                  </div>

                  <div className="flex flex-wrap items-center gap-3">
                    {HEATMAP_LEGEND.map((item) => (
                      <span
                        key={item.tag}
                        title={t[item.labelKey]}
                        className="inline-flex items-center gap-1.5 font-mono text-[11px] text-zinc-400"
                      >
                        <span
                          aria-hidden="true"
                          className={`inline-block h-3 w-3 rounded-[2px] border ${item.swatchClass}`}
                        />
                        <span>{item.tag}</span>
                      </span>
                    ))}
                  </div>
                </div>

                {visibleHeatmap.length === 0 ? (
                  <p className="py-4 text-xs text-zinc-400">{t.episodeAllFillersHidden}</p>
                ) : (
                  <div
                    role="group"
                    aria-label={t.episodesHeatmapAria}
                    className="grid grid-cols-5 gap-2 sm:grid-cols-8 md:grid-cols-10 lg:grid-cols-14"
                  >
                    {visibleHeatmap.map((cell) => {
                      const displayScore = getDisplayScore(cell);
                      const isSelected = selectedEpisodeNumber === cell.episodeNumber;
                      const cellTitle =
                        cell.title ?? formatMessage(t.episodeFallbackTitle, { number: cell.episodeNumber });
                      const sourceName = hasCommunityRating(cell)
                        ? t.episodeSourceDetailAmane
                        : cell.externalScore != null
                          ? t.episodeSourceDetailMal
                          : t.heatmapLegendNoScore;
                      const baseTooltip = formatMessage(t.heatmapCellTooltipSource, {
                        number: cell.episodeNumber,
                        title: cellTitle,
                        source: sourceName,
                        score: displayScore,
                      });
                      const fullTooltip =
                        cell.userScore != null
                          ? `${baseTooltip} · ${formatMessage(t.episodeYourVotePill, { score: cell.userScore })}`
                          : baseTooltip;

                      return (
                        <button
                          key={cell.episodeNumber}
                          type="button"
                          title={fullTooltip}
                          aria-pressed={isSelected}
                          aria-label={formatMessage(t.heatmapCellAria, {
                            number: cell.episodeNumber,
                            score: displayScore,
                          })}
                          onClick={() => handleSelectEpisode(cell.episodeNumber, true)}
                          className={[
                            'relative flex flex-col items-center justify-center rounded-[4px] border px-1.5 py-2 text-center transition-all',
                            'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#E11D48]',
                            getHeatmapCellClasses(cell),
                            isSelected ? 'ring-2 ring-[#E11D48] ring-offset-1 ring-offset-[#111114]' : '',
                          ].join(' ')}
                        >
                          {cell.userScore != null && (
                            <span
                              aria-hidden="true"
                              className="absolute top-1 right-1 h-1.5 w-1.5 rounded-full bg-[#E11D48]"
                            />
                          )}
                          <span className="font-mono text-[10px] opacity-80">#{cell.episodeNumber}</span>
                          <span className="mt-0.5 font-mono text-xs font-bold leading-none">
                            {displayScore}
                          </span>
                        </button>
                      );
                    })}
                  </div>
                )}

                <ScoreSourcesFootnote />

                {selectedEpisode ? (
                  <div className="space-y-3.5 rounded-[4px] border border-zinc-800 bg-[#09090B] p-4">
                    <div className="flex flex-wrap items-start justify-between gap-3">
                      <div className="min-w-0 flex-1 space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <p className="font-mono text-[11px] font-semibold uppercase tracking-[0.15em] text-[#E11D48]">
                            {t.selectedEpisodeTitle} · #{selectedEpisode.episodeNumber}
                          </p>
                          <EpisodeBadges
                            aired={selectedEpisode.aired}
                            isFiller={selectedEpisode.isFiller}
                            isRecap={selectedEpisode.isRecap}
                          />
                          {selectedFromPage?.airedDate && (
                            <span className="font-mono text-xs text-zinc-500">
                              · {selectedFromPage.airedDate}
                            </span>
                          )}
                        </div>
                        <h4 className="font-display text-base font-bold text-white">
                          {selectedEpisode.title ??
                            formatMessage(t.episodeFallbackTitle, {
                              number: selectedEpisode.episodeNumber,
                            })}
                        </h4>
                        {selectedFromPage?.romanjiTitle &&
                          selectedFromPage.romanjiTitle !== selectedEpisode.title && (
                            <p className="text-xs italic text-zinc-400">{selectedFromPage.romanjiTitle}</p>
                          )}
                      </div>

                      <div className="flex items-center gap-1.5">
                        <button
                          type="button"
                          disabled={prevEpisodeNumber == null}
                          aria-label={t.episodeInspectorPrevAria}
                          onClick={() => prevEpisodeNumber != null && handleSelectEpisode(prevEpisodeNumber)}
                          className="inline-flex h-7 items-center gap-1 rounded-[3px] border border-zinc-800 bg-[#111114] px-2 font-mono text-[11px] text-zinc-300 transition-colors hover:border-zinc-600 hover:text-white disabled:cursor-not-allowed disabled:opacity-40"
                        >
                          <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>{t.episodeInspectorPrev}</span>
                        </button>
                        <button
                          type="button"
                          disabled={nextEpisodeNumber == null}
                          aria-label={t.episodeInspectorNextAria}
                          onClick={() => nextEpisodeNumber != null && handleSelectEpisode(nextEpisodeNumber)}
                          className="inline-flex h-7 items-center gap-1 rounded-[3px] border border-zinc-800 bg-[#111114] px-2 font-mono text-[11px] text-zinc-300 transition-colors hover:border-zinc-600 hover:text-white disabled:cursor-not-allowed disabled:opacity-40"
                        >
                          <span>{t.episodeInspectorNext}</span>
                          <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                        </button>
                        <button
                          type="button"
                          aria-label={t.close}
                          onClick={() => setSelectedEpisodeNumber(null)}
                          className="ml-1 rounded p-1 text-zinc-400 transition-colors hover:text-white"
                        >
                          <X className="h-4 w-4" />
                        </button>
                      </div>
                    </div>

                    <EpisodeDetailedSources
                      communityScore={selectedEpisode.communityScore}
                      voteCount={selectedEpisode.voteCount}
                      confidenceLabel={selectedEpisode.confidenceLabel}
                      externalScore={selectedEpisode.externalScore}
                    />

                    <div className="border-t border-zinc-800/80 pt-3">
                      {isActiveUser ? (
                        <EpisodeRatingControl
                          episodeNumber={selectedEpisode.episodeNumber}
                          episodeTitle={`${animeTitle} · ${
                            selectedEpisode.title ??
                            formatMessage(t.episodeFallbackTitle, {
                              number: selectedEpisode.episodeNumber,
                            })
                          }`}
                          aired={selectedEpisode.aired}
                          userScore={selectedEpisode.userScore}
                          busy={mutatingEpisode === selectedEpisode.episodeNumber}
                          onRate={(epNum, score) => void handleRateEpisode(epNum, score)}
                          onClear={(epNum) => void handleClearEpisodeRating(epNum)}
                        />
                      ) : (
                        <p className="text-xs text-zinc-400">{t.episodesSignInToRateHint}</p>
                      )}
                    </div>
                  </div>
                ) : (
                  <p className="text-xs text-zinc-400">
                    {isActiveUser ? t.episodesSelectToRateHint : t.episodesSelectToInspectHint}
                  </p>
                )}
              </div>
            ) : (
              /* VIEW 2: COMPACT EDITORIAL LIST WITH CLICK-TO-EXPAND INLINE RATING */
              <div className="space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <ScoreSourcesFootnote />
                  {hasFillers && (
                    <ToggleSwitch
                      label={t.hideFillerToggle}
                      checked={hideFiller}
                      onChange={setHideFiller}
                    />
                  )}
                </div>

                <div
                  role="list"
                  aria-label={t.episodesListAria}
                  className="divide-y divide-zinc-800/90 rounded-[6px] border border-zinc-800 bg-[#111114]"
                >
                  {visibleRows.length === 0 ? (
                    <p className="p-5 text-sm text-zinc-400">{t.episodeAllFillersHidden}</p>
                  ) : (
                    visibleRows.map((ep) => {
                      const epTitle =
                        ep.title ?? formatMessage(t.episodeFallbackTitle, { number: ep.episodeNumber });
                      const isExpanded = selectedEpisodeNumber === ep.episodeNumber;
                      return (
                        <div
                          key={ep.episodeNumber}
                          role="listitem"
                          className={isExpanded ? 'bg-zinc-900/60' : ''}
                        >
                          <button
                            type="button"
                            aria-expanded={isExpanded}
                            onClick={() => handleSelectEpisode(ep.episodeNumber, true)}
                            className="flex w-full items-center justify-between gap-3 px-4 py-2.5 text-left transition-colors hover:bg-zinc-900/40 focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-[#E11D48]"
                          >
                            <div className="flex min-w-0 flex-1 flex-wrap items-center gap-x-2.5 gap-y-1">
                              <span className="w-8 shrink-0 font-mono text-xs font-semibold text-[#E11D48]">
                                #{ep.episodeNumber}
                              </span>
                              <span className="truncate text-sm font-medium text-white">{epTitle}</span>
                              {ep.airedDate && (
                                <span className="hidden font-mono text-[11px] text-zinc-500 sm:inline">
                                  {ep.airedDate}
                                </span>
                              )}
                              <EpisodeBadges
                                aired={ep.aired}
                                isFiller={ep.isFiller}
                                isRecap={ep.isRecap}
                              />
                            </div>

                            <div className="flex shrink-0 items-center gap-2">
                              {ep.userScore != null ? (
                                <span className="rounded-[3px] border border-[#E11D48]/50 bg-[#E11D48]/15 px-2 py-0.5 font-mono text-[11px] font-semibold text-rose-200">
                                  {formatMessage(t.episodeYourVotePill, { score: ep.userScore })}
                                </span>
                              ) : (
                                isActiveUser &&
                                ep.aired && (
                                  <span className="hidden font-mono text-[11px] text-zinc-500 sm:inline">
                                    {t.episodeRateActionHint}
                                  </span>
                                )
                              )}
                              <CompactRowScore
                                communityScore={ep.communityScore}
                                voteCount={ep.voteCount}
                                externalScore={ep.externalScore}
                              />
                              <ChevronDown
                                className={`h-4 w-4 text-zinc-500 transition-transform ${
                                  isExpanded ? 'rotate-180 text-zinc-200' : ''
                                }`}
                                aria-hidden="true"
                              />
                            </div>
                          </button>

                          {isExpanded && (
                            <div className="space-y-3 border-t border-zinc-800/80 bg-[#09090B]/80 px-4 py-3.5">
                              {(ep.romanjiTitle && ep.romanjiTitle !== ep.title) || ep.airedDate ? (
                                <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-zinc-400">
                                  {ep.romanjiTitle && ep.romanjiTitle !== ep.title && (
                                    <span className="italic">{ep.romanjiTitle}</span>
                                  )}
                                  {ep.airedDate && (
                                    <span className="font-mono text-zinc-500">{ep.airedDate}</span>
                                  )}
                                </div>
                              ) : null}

                              <EpisodeDetailedSources
                                communityScore={ep.communityScore}
                                voteCount={ep.voteCount}
                                confidenceLabel={ep.confidenceLabel}
                                externalScore={ep.externalScore}
                              />

                              <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
                                {isActiveUser ? (
                                  <EpisodeRatingControl
                                    episodeNumber={ep.episodeNumber}
                                    episodeTitle={`${animeTitle} · ${epTitle}`}
                                    aired={ep.aired}
                                    userScore={ep.userScore}
                                    busy={mutatingEpisode === ep.episodeNumber}
                                    onRate={(epNum, score) => void handleRateEpisode(epNum, score)}
                                    onClear={(epNum) => void handleClearEpisodeRating(epNum)}
                                  />
                                ) : (
                                  <p className="text-xs text-zinc-400">{t.episodesSignInToRateHint}</p>
                                )}

                                <div className="flex items-center gap-1.5">
                                  <button
                                    type="button"
                                    disabled={prevEpisodeNumber == null}
                                    aria-label={t.episodeInspectorPrevAria}
                                    onClick={() =>
                                      prevEpisodeNumber != null && handleSelectEpisode(prevEpisodeNumber)
                                    }
                                    className="inline-flex h-7 items-center gap-1 rounded-[3px] border border-zinc-800 bg-[#111114] px-2 font-mono text-[11px] text-zinc-300 transition-colors hover:border-zinc-600 hover:text-white disabled:cursor-not-allowed disabled:opacity-40"
                                  >
                                    <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                                    <span>{t.episodeInspectorPrev}</span>
                                  </button>
                                  <button
                                    type="button"
                                    disabled={nextEpisodeNumber == null}
                                    aria-label={t.episodeInspectorNextAria}
                                    onClick={() =>
                                      nextEpisodeNumber != null && handleSelectEpisode(nextEpisodeNumber)
                                    }
                                    className="inline-flex h-7 items-center gap-1 rounded-[3px] border border-zinc-800 bg-[#111114] px-2 font-mono text-[11px] text-zinc-300 transition-colors hover:border-zinc-600 hover:text-white disabled:cursor-not-allowed disabled:opacity-40"
                                  >
                                    <span>{t.episodeInspectorNext}</span>
                                    <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                                  </button>
                                </div>
                              </div>
                            </div>
                          )}
                        </div>
                      );
                    })
                  )}
                </div>

                {overview.page.totalPages > 1 && (
                  <div className="flex items-center justify-between gap-3 pt-1">
                    <Button
                      variant="secondary"
                      size="sm"
                      disabled={page <= 0}
                      leftIcon={<ChevronLeft className="h-4 w-4" />}
                      onClick={() => setPage((p) => Math.max(0, p - 1))}
                    >
                      {t.episodesPrevPage}
                    </Button>

                    <span className="font-mono text-xs text-zinc-400">
                      {formatMessage(t.episodesPageIndicator, {
                        page: overview.page.page + 1,
                        total: overview.page.totalPages,
                      })}
                    </span>

                    <Button
                      variant="secondary"
                      size="sm"
                      disabled={page + 1 >= overview.page.totalPages}
                      rightIcon={<ChevronRight className="h-4 w-4" />}
                      onClick={() => setPage((p) => p + 1)}
                    >
                      {t.episodesNextPage}
                    </Button>
                  </div>
                )}
              </div>
            )}
          </div>
        )
      )}
    </section>
  );
}
