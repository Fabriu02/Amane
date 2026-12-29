import { useQuery } from '@tanstack/react-query';
import { Info } from 'lucide-react';
import { api } from '../api/client';
import { AnimeCard } from '../components/AnimeCard';
import { AnimeGridSkeleton } from '../components/Skeletons';
import { SectionRouteTabs } from '../components/ui';
import { useI18n } from '../i18n/I18nContext';

export function DiscoveryPage() {
  const { lang, t } = useI18n();
  const { data, isLoading } = useQuery({
    queryKey: ['discovery', lang],
    queryFn: () => api.getDiscovery(15),
  });

  return (
    <div className="space-y-8">
      <header className="space-y-4">
        <div>
          <p className="font-mono text-[11px] uppercase tracking-[0.16em] text-zinc-400">{t.discoverNav}</p>
          <h1 className="mt-1 font-display text-2xl font-bold text-white">{t.discoveryTitle}</h1>
          <p className="mt-1 text-xs text-zinc-400">{t.discoverySubtitle}</p>
        </div>

        <SectionRouteTabs
          label="Secciones de Descubrir"
          items={[
            { to: '/discovery', label: t.discovery, active: true },
            { to: '/news', label: t.news, active: false },
          ]}
        />
      </header>

      {data?.coldStart && (
        <div
          role="status"
          className="flex items-start gap-3 rounded-[4px] border border-zinc-800 bg-[#111114] px-4 py-3 text-xs text-zinc-200"
        >
          <Info className="mt-0.5 h-4 w-4 shrink-0 text-[#E11D48]" aria-hidden="true" />
          <p>
            <strong className="font-semibold text-white">Estamos afinando tu perfil:</strong> calificá al menos 3 obras
            con nota 7 o superior en tu lista para recibir sugerencias personalizadas por géneros y estudios.
          </p>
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
                <p className="border-l-2 border-[#E11D48] pl-2.5 text-[11px] leading-relaxed text-zinc-300">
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
