import { useQuery } from '@tanstack/react-query';
import { Sparkles } from 'lucide-react';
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
    <div className="space-y-6">
      <div>
        <div className="flex items-center gap-2">
          <Sparkles className="h-6 w-6 text-rose-400" />
          <h1 className="font-display text-2xl font-extrabold text-white">{t.discoveryTitle}</h1>
        </div>
        <p className="mt-1 text-sm text-zinc-400">{t.discoverySubtitle}</p>
      </div>

      {data?.coldStart && (
        <div className="rounded-2xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">
          <strong>Modo arranque en frío (RN-038):</strong> calificá al menos 3 animes con nota ≥ 7 para calibrar tu
          motor de afinidad personal. Mientras tanto, te mostramos tendencias destacadas.
        </div>
      )}

      {isLoading ? (
        <AnimeGridSkeleton count={4} cols="lg:grid-cols-4" />
      ) : (
        <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
          {data?.items.map((item) => (
            <AnimeCard
              key={item.anime.id}
              anime={item.anime}
              footer={
                <p className="rounded-xl border border-rose-500/20 bg-rose-500/10 px-2.5 py-2 text-xs leading-relaxed text-rose-200">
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
