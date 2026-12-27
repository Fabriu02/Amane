import { Star } from 'lucide-react';
import { Link } from 'react-router-dom';
import type { AnimeSummary } from '../api/types';
import { useI18n } from '../i18n/I18nContext';

export function AnimeCard({ anime, footer }: { anime: AnimeSummary; footer?: React.ReactNode }) {
  const { formatTitle } = useI18n();
  const shownTitle = formatTitle(anime);
  return (
    <div className="group flex flex-col overflow-hidden rounded-xl border border-zinc-800/80 bg-zinc-900/50 transition hover:border-indigo-500/50">
      <Link to={`/anime/${anime.id}`} className="relative aspect-[3/4] w-full overflow-hidden bg-zinc-900">
        {anime.coverImageUrl ? (
          <img
            src={anime.coverImageUrl}
            alt={anime.canonicalTitle}
            loading="lazy"
            className="h-full w-full object-cover transition duration-300 group-hover:scale-105"
          />
        ) : (
          <div className="flex h-full items-center justify-center text-xs text-zinc-600">Sin portada</div>
        )}
        <div className="absolute left-2 top-2 flex gap-1">
          <span className="rounded bg-zinc-950/85 px-1.5 py-0.5 text-[10px] font-semibold text-zinc-200 backdrop-blur">
            {anime.format}
          </span>
          {anime.airingStatus === 'AIRING' && (
            <span className="rounded bg-emerald-500/90 px-1.5 py-0.5 text-[10px] font-semibold text-zinc-950">
              EN EMISIÓN
            </span>
          )}
        </div>
        {(anime.amaneScore != null || anime.globalScore !== null) && (
          <div className="absolute right-2 top-2 flex items-center gap-1 rounded bg-zinc-950/85 px-1.5 py-0.5 text-[11px] font-semibold text-amber-300 backdrop-blur">
            <Star className="h-3 w-3 fill-amber-400 text-amber-400" />
            {(anime.amaneScore ?? anime.globalScore ?? 0).toFixed(1)}
          </div>
        )}
      </Link>

      <div className="flex flex-1 flex-col justify-between p-3">
        <div>
          <Link
            to={`/anime/${anime.id}`}
            className="line-clamp-2 text-sm font-semibold text-zinc-100 group-hover:text-indigo-300"
          >
            {shownTitle}
          </Link>
          <p className="mt-1 text-xs text-zinc-500">
            {anime.totalEpisodes ? `${anime.totalEpisodes} eps` : 'Eps por confirmar'}
            {anime.seasonYear ? ` · ${anime.seasonYear}` : ''}
          </p>
        </div>
        {footer && <div className="mt-2.5">{footer}</div>}
      </div>
    </div>
  );
}
