import { useQuery } from '@tanstack/react-query';
import { Sparkles } from 'lucide-react';
import { api } from '../api/client';
import { AnimeCard } from '../components/AnimeCard';

export function DiscoveryPage() {
  const { data, isLoading } = useQuery({
    queryKey: ['discovery'],
    queryFn: () => api.getDiscovery(15),
  });

  return (
    <div className="space-y-6">
      <div>
        <div className="flex items-center gap-2">
          <Sparkles className="h-6 w-6 text-indigo-400" />
          <h1 className="font-display text-2xl font-bold text-white">Descubrimiento por Afinidad</h1>
        </div>
        <p className="mt-1 text-sm text-zinc-400">
          Sugerencias personalizadas excluyendo obras ya registradas en tu lista (RN-010, RN-036..038).
        </p>
      </div>

      {data?.coldStart && (
        <div className="rounded-xl border border-indigo-500/30 bg-indigo-500/10 p-4 text-sm text-indigo-200">
          <strong>Modo arranque en frío (RN-038):</strong> calificá al menos 3 animes con nota ≥ 7 para calibrar tu
          motor de afinidad personal. Mientras tanto, te mostramos tendencias destacadas.
        </div>
      )}

      {isLoading ? (
        <p className="text-sm text-zinc-400">Calculando afinidad...</p>
      ) : (
        <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
          {data?.items.map((item) => (
            <AnimeCard
              key={item.anime.id}
              anime={item.anime}
              footer={
                <p className="rounded-lg bg-indigo-500/10 px-2.5 py-2 text-xs leading-relaxed text-indigo-200">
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
