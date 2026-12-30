import { useQuery } from '@tanstack/react-query';
import { ArrowRight } from 'lucide-react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { AiringStatus } from '../api/types';
import { CoverImage } from '../components/CoverImage';
import { ListRowSkeleton } from '../components/Skeletons';
import { SectionRouteTabs } from '../components/ui';
import { translateSeason, useI18n } from '../i18n/I18nContext';

export function NewsPage() {
  const { formatTitle, t } = useI18n();
  const { data, isLoading } = useQuery({
    queryKey: ['sequel-alerts'],
    queryFn: () => api.getSequelAlerts(),
  });

  const airingLabels: Record<AiringStatus, string> = {
    FINISHED: t.airingFinished,
    AIRING: t.airingBadge,
    NOT_YET_AIRED: t.upcoming,
  };

  return (
    <div className="space-y-6">
      <header className="space-y-4">
        <div>
          <p className="font-mono text-xs uppercase tracking-[0.16em] text-zinc-400">{t.discoverNav}</p>
          <h1 className="mt-1 font-display text-2xl font-bold text-white sm:text-3xl">{t.newsTitle}</h1>
          <p className="mt-1 text-sm text-zinc-400">{t.newsSubtitle}</p>
        </div>

        <SectionRouteTabs
          label={t.discoverSectionsAria}
          items={[
            { to: '/discovery', label: t.discovery, active: false },
            { to: '/news', label: t.news, active: true, badge: data?.totalElements },
          ]}
        />
      </header>

      {isLoading ? (
        <ListRowSkeleton count={3} />
      ) : !data || data.content.length === 0 ? (
        <div className="space-y-2 py-16 text-center">
          <p className="text-base font-medium text-zinc-200">{t.newsEmptyTitle}</p>
          <p className="text-sm text-zinc-400">{t.newsEmptyHint}</p>
        </div>
      ) : (
        <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
          {data.content.map((alert) => (
            <div
              key={`${alert.followedAnime.id}-${alert.sequelAnime.id}`}
              className="flex flex-col items-start justify-between gap-4 py-4 sm:flex-row sm:items-center"
            >
              <div className="flex items-center gap-4">
                <Link
                  to={`/anime/${alert.sequelAnime.id}`}
                  className="h-20 w-14 shrink-0 overflow-hidden rounded-[4px] bg-[#111114] ring-1 ring-white/10"
                >
                  <CoverImage src={alert.sequelAnime.coverImageUrl} title={formatTitle(alert.sequelAnime)} compact />
                </Link>
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Link
                      to={`/anime/${alert.followedAnime.id}`}
                      className="text-sm text-zinc-400 hover:text-white"
                    >
                      {formatTitle(alert.followedAnime)}
                    </Link>
                    <ArrowRight className="h-4 w-4 shrink-0 text-[#E11D48]" aria-hidden="true" />
                    <Link
                      to={`/anime/${alert.sequelAnime.id}`}
                      className="text-base font-semibold text-white transition-colors hover:text-[#E11D48]"
                    >
                      {formatTitle(alert.sequelAnime)}
                    </Link>
                  </div>
                  <p className="mt-1 font-mono text-xs text-zinc-400">
                    <span className="font-semibold text-[#E11D48]">
                      {alert.relationType === 'SEQUEL' ? t.directSequel : t.continuation}
                    </span>
                    {' · '}
                    {alert.sequelAnime.format}
                    {' · '}
                    {airingLabels[alert.sequelAnime.airingStatus]}
                    {alert.sequelAnime.seasonYear
                      ? ` · ${alert.sequelAnime.season ? `${translateSeason(alert.sequelAnime.season, t)} ` : ''}${alert.sequelAnime.seasonYear}`
                      : ''}
                  </p>
                </div>
              </div>

              <Link
                to={`/anime/${alert.sequelAnime.id}`}
                className="inline-flex min-h-9 items-center rounded-[4px] border border-zinc-700 px-3.5 py-1.5 text-xs font-medium text-zinc-100 transition-colors hover:border-zinc-500 hover:bg-zinc-900"
              >
                {t.viewDetailsArrow}
              </Link>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
