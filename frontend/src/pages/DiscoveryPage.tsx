import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import { AnimeCard } from '../components/AnimeCard';
import { AnimeGridSkeleton } from '../components/Skeletons';
import { useI18n } from '../i18n/I18nContext';

export function DiscoveryPage() {
  const { lang, t } = useI18n();
  const { data, isLoading } = useQuery({
    queryKey: ['discovery', lang],
    queryFn: () => api.getDiscovery(15),
  });

  return (
    <div className="space-y-8">
      <header className="border-b border-zinc-800/90 pb-4">
        <p className="font-mono text-[10px] uppercase tracking-[0.18em] text-[#E11D48]">Motor 60 / 25 / 15</p>
        <h1 className="mt-1 font-display text-2xl font-bold text-white">{t.discoveryTitle}</h1>
        <p className="mt-1 text-xs text-zinc-400">{t.discoverySubtitle}</p>
      </header>

      {data?.coldStart && (
        <div className="border-l-2 border-[#E11D48] bg-[#111114] px-4 py-3 text-xs text-zinc-300">
          <span className="font-mono font-semibold uppercase text-white">Arranque en frío (RN-038):</span> calificá al
          menos 3 obras con nota ≥ 7 para activar el perfilado por géneros y estudios.
        </div>
      )}

      {isLoading ? (
        <AnimeGridSkeleton count={5} cols="lg:grid-cols-5" />
      ) : (
        <div className="grid grid-cols-2 gap-x-5 gap-y-9 sm:grid-cols-3 lg:grid-cols-5">
          {data?.items.map((item) => (
            <AnimeCard
              key={item.anime.id}
              anime={item.anime}
              footer={
                <p className="border-l-2 border-[#E11D48] pl-2.5 text-[11px] leading-relaxed text-zinc-400">
                  {item.explanation}
                </p>
              }
            />
          ))}
        </div>
      )}
    </div>
  );
}
