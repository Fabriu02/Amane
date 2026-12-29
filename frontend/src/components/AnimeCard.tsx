import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import type { AnimeSummary } from '../api/types';
import { useI18n } from '../i18n/I18nContext';
import { CoverImage } from './CoverImage';

export function AnimeCard({ anime, footer }: { anime: AnimeSummary; footer?: ReactNode }) {
  const { formatTitle } = useI18n();
  const shownTitle = formatTitle(anime);
  const rating = anime.amaneScore ?? anime.globalScore;
  const episodeLabel = anime.totalEpisodes
    ? `${anime.totalEpisodes} eps`
    : anime.airingStatus === 'NOT_YET_AIRED'
      ? 'Próximamente'
      : anime.format === 'MOVIE'
        ? '1 ep'
        : anime.airingStatus === 'AIRING'
          ? 'Abierto'
          : null;

  return (
    <article className="group flex flex-col">
      <Link
        to={`/anime/${anime.id}`}
        className="relative aspect-[2/3] w-full overflow-hidden rounded-[4px] bg-[#111114] ring-1 ring-white/10 transition-all duration-150 group-hover:ring-[#E11D48]"
      >
        <CoverImage
          src={anime.coverImageUrl}
          title={shownTitle}
          className="h-full w-full object-cover transition-opacity duration-200 group-hover:opacity-90"
        />

        {anime.airingStatus === 'AIRING' && (
          <span className="absolute left-2 top-2 inline-flex items-center gap-1 rounded-[3px] bg-[#09090B]/95 px-1.5 py-0.5 font-mono text-[10px] font-semibold uppercase tracking-wider text-white ring-1 ring-white/15">
            <span className="h-1.5 w-1.5 rounded-full bg-[#E11D48]" aria-hidden="true" />
            En emisión
          </span>
        )}

        {rating != null && (
          <span className="absolute bottom-2 right-2 rounded-[3px] bg-[#09090B]/95 px-1.5 py-0.5 font-mono text-[11px] font-semibold text-zinc-100 ring-1 ring-white/15">
            ★ {rating.toFixed(1)}
          </span>
        )}
      </Link>

      <div className="mt-2.5 flex flex-1 flex-col justify-between">
        <div>
          <Link
            to={`/anime/${anime.id}`}
            className="line-clamp-1 text-[13px] font-medium leading-snug text-zinc-100 transition-colors group-hover:text-[#E11D48]"
            title={shownTitle}
          >
            {shownTitle}
          </Link>
          <p className="mt-0.5 font-mono text-[11px] uppercase tracking-wider text-zinc-400">
            {anime.format}
            {episodeLabel ? ` · ${episodeLabel}` : ''}
            {anime.seasonYear ? ` · ${anime.seasonYear}` : ''}
          </p>
        </div>

        {footer && <div className="mt-2.5">{footer}</div>}
      </div>
    </article>
  );
}
