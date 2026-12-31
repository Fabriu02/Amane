import { Activity, BarChart3, Clock, Film, Layers, Star } from 'lucide-react';
import { Link } from 'react-router-dom';
import type {
  AnimeFormat,
  ProfileRecentActivityItem,
  UserTrackerStats,
} from '../api/types';
import { formatMessage, useI18n } from '../i18n/I18nContext';
import { formatGenreLabel } from '../utils/animeSearch';
import { CoverImage } from './CoverImage';
import { WatchStatusBadge } from './ui';

export interface ProfileAnalyticsSectionProps {
  stats: UserTrackerStats;
  recentActivity: ProfileRecentActivityItem[];
}

function formatAnimeFormatLabel(
  format: AnimeFormat,
  t: ReturnType<typeof useI18n>['t'],
): string {
  if (format === 'MOVIE') return t.formatMovie;
  if (format === 'SPECIAL') return t.formatSpecial;
  return format;
}

export function ProfileAnalyticsSection({
  stats,
  recentActivity,
}: ProfileAnalyticsSectionProps) {
  const { formatTitle, lang, t } = useI18n();
  const dateLocale = lang === 'en' ? 'en-US' : 'es-AR';

  const statusSegments = [
    { key: 'WATCHING', label: t.watchStatusWatching, count: stats.watchingCount, colorClass: 'bg-emerald-500' },
    { key: 'COMPLETED', label: t.watchStatusCompleted, count: stats.completedCount, colorClass: 'bg-[#E11D48]' },
    { key: 'PLANNING', label: t.watchStatusPlanning, count: stats.planningCount, colorClass: 'bg-zinc-400' },
    { key: 'ON_HOLD', label: t.watchStatusOnHold, count: stats.onHoldCount ?? 0, colorClass: 'bg-amber-400' },
    { key: 'DROPPED', label: t.watchStatusDropped, count: stats.droppedCount ?? 0, colorClass: 'bg-zinc-700' },
  ];

  const totalForStatuses = statusSegments.reduce((sum, item) => sum + item.count, 0);

  const scoreCountByValue = new Map<number, number>();
  for (const item of stats.scoreDistribution ?? []) {
    scoreCountByValue.set(item.score, item.count);
  }
  const scoreBuckets = Array.from({ length: 10 }, (_, idx) => {
    const score = idx + 1;
    return { score, count: scoreCountByValue.get(score) ?? 0 };
  });
  const maxScoreBucketCount = Math.max(1, ...scoreBuckets.map((item) => item.count));
  const totalScoredCount =
    stats.scoredEntriesCount ?? scoreBuckets.reduce((sum, item) => sum + item.count, 0);

  const topGenres = stats.topGenres ?? [];
  const maxGenreCount = Math.max(1, ...topGenres.map((item) => item.count));
  const topStudios = (stats.topStudios ?? []).slice(0, 5);
  const formatBreakdown = stats.formatBreakdown ?? [];
  const maxFormatCount = Math.max(1, ...formatBreakdown.map((item) => item.count));
  const releaseYearBreakdown = stats.releaseYearBreakdown ?? [];
  const visibleRecentActivity = recentActivity.slice(0, 5);

  if (stats.totalEntries === 0 && visibleRecentActivity.length === 0) {
    return (
      <div className="rounded-[6px] border border-zinc-800 bg-[#111114] p-6 text-sm text-zinc-400">
        {t.analyticsNoStatsYet}
      </div>
    );
  }

  return (
    <div className="space-y-6">
      {/* Status Distribution + Score Histogram */}
      <div className="grid gap-6 lg:grid-cols-2">
        <section className="space-y-4 rounded-[6px] border border-zinc-800 bg-[#111114] p-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="flex items-center gap-2 font-display text-sm font-bold uppercase tracking-wider text-white">
              <Layers className="h-4 w-4 text-[#E11D48]" aria-hidden="true" />
              <span>{t.analyticsStatusDistribution}</span>
            </h3>
            <span className="font-mono text-xs text-zinc-400">
              {t.analyticsCompletionRate}:{' '}
              <strong className="text-white">
                {stats.completionRatePercent != null
                  ? `${stats.completionRatePercent.toFixed(1)}%`
                  : '—'}
              </strong>
            </span>
          </div>

          <div
            className="flex h-3 w-full overflow-hidden rounded-[3px] bg-zinc-900"
            role="img"
            aria-label={t.analyticsStatusDistribution}
          >
            {totalForStatuses > 0 &&
              statusSegments.map((seg) => {
                if (seg.count <= 0) return null;
                const widthPercent = (seg.count / totalForStatuses) * 100;
                return (
                  <div
                    key={seg.key}
                    style={{ width: `${widthPercent}%` }}
                    title={`${seg.label}: ${seg.count}`}
                    className={`${seg.colorClass} h-full transition-all`}
                  />
                );
              })}
          </div>

          <div className="grid grid-cols-2 gap-x-4 gap-y-2 pt-1 sm:grid-cols-3">
            {statusSegments.map((seg) => (
              <div key={seg.key} className="flex items-center justify-between gap-2 text-xs">
                <span className="inline-flex min-w-0 items-center gap-1.5 text-zinc-300">
                  <span className={`h-2.5 w-2.5 shrink-0 rounded-[2px] ${seg.colorClass}`} aria-hidden="true" />
                  <span className="truncate">{seg.label}</span>
                </span>
                <span className="font-mono font-semibold text-white">{seg.count}</span>
              </div>
            ))}
          </div>
        </section>

        <section className="space-y-4 rounded-[6px] border border-zinc-800 bg-[#111114] p-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="flex items-center gap-2 font-display text-sm font-bold uppercase tracking-wider text-white">
              <BarChart3 className="h-4 w-4 text-[#E11D48]" aria-hidden="true" />
              <span>{t.analyticsScoreDistribution}</span>
            </h3>
            <span className="font-mono text-xs text-zinc-400">
              {formatMessage(t.analyticsScoredCount, { count: totalScoredCount })}
            </span>
          </div>

          <div className="grid grid-cols-10 items-end gap-1.5 pt-2">
            {scoreBuckets.map((bucket) => {
              const heightPercent =
                bucket.count === 0 ? 4 : Math.max(10, Math.round((bucket.count / maxScoreBucketCount) * 100));
              return (
                <div key={bucket.score} className="flex flex-col items-center gap-1.5">
                  <span className="font-mono text-[10px] text-zinc-400">
                    {bucket.count > 0 ? bucket.count : ''}
                  </span>
                  <div className="flex h-24 w-full items-end rounded-[2px] bg-[#09090B] p-0.5">
                    <div
                      style={{ height: `${heightPercent}%` }}
                      className={[
                        'w-full rounded-[2px] transition-all',
                        bucket.count > 0 ? 'bg-[#E11D48]' : 'bg-zinc-800/70',
                      ].join(' ')}
                    />
                  </div>
                  <span className="font-mono text-[11px] font-semibold text-zinc-300">
                    {bucket.score}
                  </span>
                </div>
              );
            })}
          </div>
        </section>
      </div>

      {/* Top Genres + Top Studios */}
      {(topGenres.length > 0 || topStudios.length > 0) && (
        <div className="grid gap-6 lg:grid-cols-2">
          {topGenres.length > 0 && (
            <section className="space-y-4 rounded-[6px] border border-zinc-800 bg-[#111114] p-5">
              <h3 className="font-display text-sm font-bold uppercase tracking-wider text-white">
                {t.analyticsTopGenres}
              </h3>

              <div className="space-y-3">
                {topGenres.map((item) => {
                  const widthPercent = Math.max(6, Math.round((item.count / maxGenreCount) * 100));
                  const hours = Math.round(item.minutesWatched / 60);
                  return (
                    <div key={item.genre} className="space-y-1.5">
                      <div className="flex flex-wrap items-baseline justify-between gap-2 text-xs">
                        <span className="font-medium text-white">
                          {formatGenreLabel(item.genre, lang)}
                        </span>
                        <span className="font-mono text-[11px] text-zinc-400">
                          {formatMessage(t.analyticsWorksCount, { count: item.count })} ·{' '}
                          {formatMessage(t.analyticsHoursShort, { hours })} ·{' '}
                          <span className="text-zinc-200">
                            {item.meanScore != null
                              ? formatMessage(t.analyticsMeanPrefix, { score: item.meanScore.toFixed(2) })
                              : '—'}
                          </span>
                        </span>
                      </div>
                      <div className="h-2 w-full overflow-hidden rounded-[2px] bg-[#09090B]">
                        <div
                          style={{ width: `${widthPercent}%` }}
                          className="h-full rounded-[2px] bg-[#E11D48]"
                        />
                      </div>
                    </div>
                  );
                })}
              </div>
            </section>
          )}

          {topStudios.length > 0 && (
            <section className="space-y-4 rounded-[6px] border border-zinc-800 bg-[#111114] p-5">
              <h3 className="font-display text-sm font-bold uppercase tracking-wider text-white">
                {t.analyticsTopStudios}
              </h3>

              <div className="divide-y divide-zinc-800/80">
                {topStudios.map((studio, index) => (
                  <div
                    key={studio.studio}
                    className="flex items-center justify-between gap-3 py-2.5 first:pt-0 last:pb-0"
                  >
                    <div className="flex min-w-0 items-center gap-3">
                      <span className="font-mono text-xs font-bold text-[#E11D48]">
                        #{index + 1}
                      </span>
                      <span className="truncate text-sm font-medium text-white">
                        {studio.studio}
                      </span>
                    </div>
                    <div className="flex shrink-0 items-center gap-3 font-mono text-xs text-zinc-400">
                      <span>{formatMessage(t.analyticsWorksCount, { count: studio.count })}</span>
                      <span className="inline-flex items-center gap-1 font-semibold text-white">
                        <Star className="h-3 w-3 fill-amber-400 text-amber-400" aria-hidden="true" />
                        {studio.meanScore != null ? studio.meanScore.toFixed(2) : '—'}
                      </span>
                    </div>
                  </div>
                ))}
              </div>
            </section>
          )}
        </div>
      )}

      {/* Format Breakdown + Release Decades */}
      {(formatBreakdown.length > 0 || releaseYearBreakdown.length > 0) && (
        <div className="grid gap-6 lg:grid-cols-2">
          {formatBreakdown.length > 0 && (
            <section className="space-y-4 rounded-[6px] border border-zinc-800 bg-[#111114] p-5">
              <h3 className="flex items-center gap-2 font-display text-sm font-bold uppercase tracking-wider text-white">
                <Film className="h-4 w-4 text-[#E11D48]" aria-hidden="true" />
                <span>{t.analyticsFormatBreakdown}</span>
              </h3>

              <div className="space-y-2.5">
                {formatBreakdown.map((item) => {
                  const widthPercent = Math.max(6, Math.round((item.count / maxFormatCount) * 100));
                  const hours = Math.round(item.minutesWatched / 60);
                  return (
                    <div key={item.format} className="space-y-1">
                      <div className="flex items-center justify-between gap-2 text-xs">
                        <span className="font-mono font-semibold text-zinc-200">
                          {formatAnimeFormatLabel(item.format, t)}
                        </span>
                        <span className="font-mono text-zinc-400">
                          {formatMessage(t.analyticsWorksCount, { count: item.count })} ·{' '}
                          {formatMessage(t.analyticsHoursShort, { hours })}
                        </span>
                      </div>
                      <div className="h-1.5 w-full overflow-hidden rounded-[2px] bg-[#09090B]">
                        <div
                          style={{ width: `${widthPercent}%` }}
                          className="h-full rounded-[2px] bg-zinc-400"
                        />
                      </div>
                    </div>
                  );
                })}
              </div>
            </section>
          )}

          {releaseYearBreakdown.length > 0 && (
            <section className="space-y-4 rounded-[6px] border border-zinc-800 bg-[#111114] p-5">
              <h3 className="flex items-center gap-2 font-display text-sm font-bold uppercase tracking-wider text-white">
                <Clock className="h-4 w-4 text-[#E11D48]" aria-hidden="true" />
                <span>{t.analyticsDecadeBreakdown}</span>
              </h3>

              <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3">
                {releaseYearBreakdown.map((item) => (
                  <div
                    key={item.decade}
                    className="rounded-[4px] border border-zinc-800 bg-[#09090B] p-3"
                  >
                    <p className="font-mono text-xs font-semibold text-white">
                      {item.decade === 'Classic' ? t.analyticsClassicDecade : item.decade}
                    </p>
                    <p className="mt-1 font-mono text-[11px] text-zinc-400">
                      {formatMessage(t.analyticsWorksCount, { count: item.count })}
                    </p>
                    <p className="mt-0.5 font-mono text-[11px] text-[#E11D48]">
                      {item.meanScore != null
                        ? formatMessage(t.analyticsMeanPrefix, { score: item.meanScore.toFixed(2) })
                        : '—'}
                    </p>
                  </div>
                ))}
              </div>
            </section>
          )}
        </div>
      )}

      {/* Recent Activity (strictly zero private notes per RN-025) */}
      <section className="space-y-4 rounded-[6px] border border-zinc-800 bg-[#111114] p-5">
        <h3 className="flex items-center gap-2 font-display text-sm font-bold uppercase tracking-wider text-white">
          <Activity className="h-4 w-4 text-[#E11D48]" aria-hidden="true" />
          <span>{t.analyticsRecentActivity}</span>
        </h3>

        {visibleRecentActivity.length === 0 ? (
          <p className="text-sm text-zinc-400">{t.analyticsNoActivityYet}</p>
        ) : (
          <div className="divide-y divide-zinc-800/80">
            {visibleRecentActivity.map((item) => {
              const shownTitle = formatTitle(item.anime);
              const total = item.anime.totalEpisodes;
              return (
                <div
                  key={`${item.anime.id}-${item.updatedAt}`}
                  className="flex flex-wrap items-center justify-between gap-3 py-3 first:pt-0 last:pb-0"
                >
                  <div className="flex min-w-0 items-center gap-3">
                    <Link
                      to={`/anime/${item.anime.id}`}
                      className="h-14 w-10 shrink-0 overflow-hidden rounded-[4px] bg-[#09090B] ring-1 ring-white/10"
                    >
                      <CoverImage src={item.anime.coverImageUrl} title={shownTitle} compact />
                    </Link>
                    <div className="min-w-0">
                      <Link
                        to={`/anime/${item.anime.id}`}
                        className="block truncate text-sm font-semibold text-white transition-colors hover:text-[#E11D48]"
                      >
                        {shownTitle}
                      </Link>
                      <p className="mt-0.5 font-mono text-[11px] text-zinc-400">
                        {new Date(item.updatedAt).toLocaleDateString(dateLocale)}
                      </p>
                    </div>
                  </div>

                  <div className="flex shrink-0 items-center gap-3 font-mono text-xs">
                    <WatchStatusBadge status={item.status} />
                    <span className="text-zinc-200">
                      {item.episodesWatched}/{total ?? '∞'} {t.epsShort}
                    </span>
                    <span className="w-10 text-right font-semibold text-white">
                      {item.score != null ? `★ ${item.score}` : '—'}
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
