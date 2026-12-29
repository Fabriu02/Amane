import { useQuery } from '@tanstack/react-query';
import { ArrowRight, Newspaper } from 'lucide-react';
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
      <div>
        <div className="flex items-center gap-2">
          <Newspaper className="h-6 w-6 text-rose-400" />
          <h1 className="font-display text-2xl font-extrabold text-white">Novedades y Secuelas</h1>
        </div>
        <p className="mt-1 text-sm text-zinc-400">
          Alertas automáticas de nuevas temporadas, películas, OVAs y spin-offs de obras en tu lista (F-NOT-001, RN-043).
        </p>
      </div>

      {isLoading ? (
        <ListRowSkeleton count={3} />
      ) : !data || data.content.length === 0 ? (
        <div className="rounded-2xl border border-white/[0.07] bg-zinc-900/40 p-12 text-center">
          <p className="text-sm text-zinc-400">Aún no hay secuelas nuevas detectadas para las obras de tu lista.</p>
        </div>
      ) : (
        <div className="space-y-3">
          {data.content.map((alert) => (
            <div
              key={`${alert.followedAnime.id}-${alert.sequelAnime.id}`}
              className="flex flex-col items-start justify-between gap-4 rounded-2xl border border-white/[0.07] bg-zinc-900/55 p-4 transition-colors hover:border-rose-500/35 sm:flex-row sm:items-center"
            >
              <div className="flex items-center gap-3.5">
                <Link
                  to={`/anime/${alert.sequelAnime.id}`}
                  className="h-16 w-12 shrink-0 overflow-hidden rounded-lg border border-white/10 bg-zinc-800"
                >
                  <CoverImage src={alert.sequelAnime.coverImageUrl} title={formatTitle(alert.sequelAnime)} compact />
                </Link>
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Link
                      to={`/anime/${alert.followedAnime.id}`}
                      className="text-xs font-medium text-zinc-400 hover:text-white"
                    >
                      {formatTitle(alert.followedAnime)}
                    </Link>
                    <ArrowRight className="h-3.5 w-3.5 shrink-0 text-rose-400" />
                    <Link
                      to={`/anime/${alert.sequelAnime.id}`}
                      className="text-sm font-bold text-white transition-colors hover:text-rose-300"
                    >
                      {formatTitle(alert.sequelAnime)}
                    </Link>
                    <span className="rounded-md bg-rose-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-rose-300">
                      {alert.relationType}
                    </span>
                    <span className="rounded-md bg-zinc-800 px-1.5 py-0.5 text-[10px] text-zinc-300">
                      {alert.sequelAnime.format}
                    </span>
                  </div>
                  <p className="mt-1 font-mono text-xs text-zinc-400">
                    Estado: {alert.sequelAnime.airingStatus}
                    {alert.sequelAnime.seasonYear
                      ? ` · ${alert.sequelAnime.season ?? ''} ${alert.sequelAnime.seasonYear}`
                      : ''}
                  </p>
                </div>
              </div>
              <Link
                to={`/anime/${alert.sequelAnime.id}`}
                className="rounded-xl border border-white/10 bg-zinc-900 px-3.5 py-2 text-xs font-semibold text-zinc-200 transition-colors hover:border-rose-500/50 hover:text-white"
              >
                Ver ficha
              </Link>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
