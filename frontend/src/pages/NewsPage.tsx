import { useQuery } from '@tanstack/react-query';
import { ArrowRight } from 'lucide-react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { CoverImage } from '../components/CoverImage';
import { ListRowSkeleton } from '../components/Skeletons';
import { useI18n } from '../i18n/I18nContext';

export function NewsPage() {
  const { formatTitle } = useI18n();
  const { data, isLoading } = useQuery({
    queryKey: ['sequel-alerts'],
    queryFn: () => api.getSequelAlerts(),
  });

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <header className="border-b border-zinc-800/90 pb-4">
        <p className="font-mono text-[10px] uppercase tracking-[0.18em] text-zinc-500">Continuidad de franquicias</p>
        <h1 className="mt-1 font-display text-2xl font-bold text-white">Novedades y Secuelas</h1>
      </header>

      {isLoading ? (
        <ListRowSkeleton count={3} />
      ) : !data || data.content.length === 0 ? (
        <p className="py-16 text-center font-mono text-xs uppercase tracking-widest text-zinc-500">
          Sin secuelas pendientes para las obras que seguís
        </p>
      ) : (
        <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
          {data.content.map((alert) => (
            <div
              key={`${alert.followedAnime.id}-${alert.sequelAnime.id}`}
              className="flex flex-col items-start justify-between gap-4 py-4 sm:flex-row sm:items-center"
            >
              <div className="flex items-center gap-3.5">
                <Link
                  to={`/anime/${alert.sequelAnime.id}`}
                  className="h-14 w-10 shrink-0 overflow-hidden rounded-[3px] bg-[#111114] ring-1 ring-white/10"
                >
                  <CoverImage src={alert.sequelAnime.coverImageUrl} title={formatTitle(alert.sequelAnime)} compact />
                </Link>
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Link
                      to={`/anime/${alert.followedAnime.id}`}
                      className="text-xs text-zinc-400 hover:text-white"
                    >
                      {formatTitle(alert.followedAnime)}
                    </Link>
                    <ArrowRight className="h-3 w-3 shrink-0 text-[#E11D48]" />
                    <Link
                      to={`/anime/${alert.sequelAnime.id}`}
                      className="text-sm font-semibold text-white hover:text-[#E11D48]"
                    >
                      {formatTitle(alert.sequelAnime)}
                    </Link>
                  </div>
                  <p className="mt-1 font-mono text-[11px] uppercase tracking-wider text-zinc-500">
                    <span className="text-[#E11D48]">{alert.relationType}</span>
                    {' · '}
                    {alert.sequelAnime.format}
                    {' · '}
                    {alert.sequelAnime.airingStatus}
                    {alert.sequelAnime.seasonYear
                      ? ` · ${alert.sequelAnime.season ?? ''} ${alert.sequelAnime.seasonYear}`
                      : ''}
                  </p>
                </div>
              </div>

              <Link
                to={`/anime/${alert.sequelAnime.id}`}
                className="font-mono text-xs uppercase tracking-wider text-zinc-300 hover:text-[#E11D48]"
              >
                Abrir →
              </Link>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
