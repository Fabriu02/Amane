import { useQuery } from '@tanstack/react-query';
import { ArrowRight, Newspaper } from 'lucide-react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';

export function NewsPage() {
  const { data, isLoading } = useQuery({
    queryKey: ['sequel-alerts'],
    queryFn: () => api.getSequelAlerts(),
  });

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div>
        <div className="flex items-center gap-2">
          <Newspaper className="h-6 w-6 text-indigo-400" />
          <h1 className="font-display text-2xl font-bold text-white">Novedades y Secuelas</h1>
        </div>
        <p className="mt-1 text-sm text-zinc-400">
          Alertas automáticas de nuevas temporadas, películas, OVAs y spin-offs de obras en tu lista (F-NOT-001, RN-043).
        </p>
      </div>

      {isLoading ? (
        <p className="text-sm text-zinc-400">Cargando novedades...</p>
      ) : !data || data.content.length === 0 ? (
        <p className="rounded-2xl border border-zinc-800 bg-zinc-900/40 p-10 text-center text-sm text-zinc-400">
          Aún no hay secuelas nuevas detectadas para las obras de tu lista.
        </p>
      ) : (
        <div className="space-y-3">
          {data.content.map((alert) => (
            <div
              key={`${alert.followedAnime.id}-${alert.sequelAnime.id}`}
              className="flex flex-col items-start justify-between gap-4 rounded-2xl border border-zinc-800 bg-zinc-900/60 p-4 sm:flex-row sm:items-center"
            >
              <div className="flex items-center gap-3">
                <Link to={`/anime/${alert.followedAnime.id}`} className="text-sm font-medium text-zinc-300 hover:text-white">
                  {alert.followedAnime.canonicalTitle}
                </Link>
                <ArrowRight className="h-4 w-4 shrink-0 text-indigo-400" />
                <div>
                  <div className="flex items-center gap-2">
                    <Link
                      to={`/anime/${alert.sequelAnime.id}`}
                      className="text-sm font-bold text-white hover:text-indigo-300"
                    >
                      {alert.sequelAnime.canonicalTitle}
                    </Link>
                    <span className="rounded bg-indigo-500/20 px-1.5 py-0.5 text-[10px] font-semibold text-indigo-300">
                      {alert.relationType}
                    </span>
                    <span className="rounded bg-zinc-800 px-1.5 py-0.5 text-[10px] text-zinc-300">
                      {alert.sequelAnime.format}
                    </span>
                  </div>
                  <p className="mt-0.5 text-xs text-zinc-400">
                    Estado: {alert.sequelAnime.airingStatus}
                    {alert.sequelAnime.seasonYear ? ` · ${alert.sequelAnime.season ?? ''} ${alert.sequelAnime.seasonYear}` : ''}
                  </p>
                </div>
              </div>
              <Link
                to={`/anime/${alert.sequelAnime.id}`}
                className="rounded-lg border border-zinc-700 px-3 py-1.5 text-xs font-medium text-zinc-200 hover:border-indigo-500"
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
