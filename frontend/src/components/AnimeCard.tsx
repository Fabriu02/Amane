import { Star } from 'lucide-react';
import { Link } from 'react-router-dom';
import type { AnimeSummary } from '../api/types';
import { useI18n } from '../i18n/I18nContext';
import { CoverImage } from './CoverImage';

export function AnimeCard({ anime, footer }: { anime: AnimeSummary; footer?: React.ReactNode }) {
  const { formatTitle } = useI18n();
  const shownTitle = formatTitle(anime);

  return (
    <div className="group flex flex-col overflow-hidden rounded-2xl border border-white/[0.07] bg-zinc-900/60 shadow-sm transition-colors duration-200 hover:border-rose-500/45 hover:bg-zinc-900/90">
      <Link
        to={`/anime/${anime.id}`}
        className="relative aspect-[3/4] w-full overflow-hidden bg-zinc-950"
      >
        <CoverImage
          src={anime.coverImageUrl}
          title={shownTitle}
          className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.03]"
        />
        <div className="pointer-events-none absolute inset-x-0 bottom-0 h-16 bg-gradient-to-t from-black/75 via-black/20 to-transparent" />

        <div className="absolute left-2.5 top-2.5 flex flex-wrap gap-1">
          <span className="rounded-md border border-white/10 bg-black/75 px-1.5 py-0.5 text-[10px] font-semibold tracking-wide text-zinc-100 backdrop-blur-md">
            {anime.format}
          </span>
          {anime.airingStatus === 'AIRING' && (
            <span className="rounded-md bg-emerald-500/95 px-1.5 py-0.5 text-[10px] font-bold tracking-wide text-zinc-950 shadow-sm">
              EN EMISIÓN
            </span>
          )}
        </div>

        {(anime.amaneScore != null || anime.globalScore !== null) && (
          <div className="absolute right-2.5 top-2.5 flex items-center gap-1 rounded-md border border-white/10 bg-black/80 px-1.5 py-0.5 font-mono text-[11px] font-semibold text-amber-300 backdrop-blur-md">
            <Star className="h-3 w-3 fill-amber-400 text-amber-400" />
            {(anime.amaneScore ?? anime.globalScore ?? 0).toFixed(1)}
          </div>
        )}
      </Link>

      <div className="flex flex-1 flex-col justify-between p-3.5">
        <div>
          <Link
            to={`/anime/${anime.id}`}
            className="line-clamp-2 text-sm font-semibold leading-snug text-zinc-100 transition-colors duration-150 group-hover:text-rose-300"
          >
            {shownTitle}
          </Link>
          <p className="mt-1.5 font-mono text-[11px] text-zinc-400">
            {anime.totalEpisodes ? `${anime.totalEpisodes} eps` : 'Emisión abierta'}
            {anime.seasonYear ? ` · ${anime.seasonYear}` : ''}
          </p>
        </div>
        {footer && <div className="mt-3">{footer}</div>}
      </div>
    </div>
  );
}
