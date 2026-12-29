import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, X } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { RecommendationDirection } from '../api/types';
import { CoverImage } from '../components/CoverImage';
import { ListRowSkeleton } from '../components/Skeletons';
import { useI18n } from '../i18n/I18nContext';

export function InboxPage() {
  const queryClient = useQueryClient();
  const { formatTitle } = useI18n();
  const [direction, setDirection] = useState<RecommendationDirection>('RECEIVED');

  const { data, isLoading } = useQuery({
    queryKey: ['recommendations', direction],
    queryFn: () => api.getRecommendations(direction),
  });

  async function refresh() {
    await queryClient.invalidateQueries({ queryKey: ['recommendations'] });
    await queryClient.invalidateQueries({ queryKey: ['my-list'] });
    await queryClient.invalidateQueries({ queryKey: ['user-profile'] });
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div>
        <p className="font-mono text-[10px] uppercase tracking-[0.18em] text-zinc-500">Intercambio directo</p>
        <h1 className="mt-1 font-display text-2xl font-bold text-white">Buzón de Recomendaciones</h1>
      </div>

      <div className="flex gap-6 border-b border-zinc-800/90">
        {(
          [
            ['RECEIVED', 'Recibidas'],
            ['SENT', 'Enviadas'],
          ] as const
        ).map(([dir, label]) => (
          <button
            key={dir}
            onClick={() => setDirection(dir)}
            className={`-mb-px border-b-2 pb-2.5 font-mono text-xs uppercase tracking-wider transition-colors ${
              direction === dir
                ? 'border-[#E11D48] font-semibold text-white'
                : 'border-transparent text-zinc-500 hover:text-zinc-200'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {isLoading ? (
        <ListRowSkeleton count={3} />
      ) : !data || data.content.length === 0 ? (
        <p className="py-16 text-center font-mono text-xs uppercase tracking-widest text-zinc-500">
          Bandeja vacía
        </p>
      ) : (
        <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
          {data.content.map((rec) => (
            <div
              key={rec.id}
              className="flex flex-col gap-4 py-4 sm:flex-row sm:items-center sm:justify-between"
            >
              <div className="flex items-start gap-3.5">
                <Link
                  to={`/anime/${rec.anime.id}`}
                  className="h-16 w-11 shrink-0 overflow-hidden rounded-[3px] bg-[#111114] ring-1 ring-white/10"
                >
                  <CoverImage src={rec.anime.coverImageUrl} title={formatTitle(rec.anime)} compact />
                </Link>
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Link
                      to={`/anime/${rec.anime.id}`}
                      className="text-sm font-semibold text-white hover:text-[#E11D48]"
                    >
                      {formatTitle(rec.anime)}
                    </Link>
                    <span className="font-mono text-[10px] uppercase text-zinc-500">[{rec.status}]</span>
                  </div>
                  <p className="mt-0.5 font-mono text-[11px] text-zinc-500">
                    {direction === 'RECEIVED' ? (
                      rec.senderUsername ? (
                        <>
                          DE{' '}
                          <Link to={`/users/${rec.senderUsername}`} className="text-zinc-200 hover:text-[#E11D48]">
                            @{rec.senderUsername}
                          </Link>
                        </>
                      ) : (
                        'DE @ELIMINADO'
                      )
                    ) : (
                      <>
                        PARA{' '}
                        <Link to={`/users/${rec.recipientUsername}`} className="text-zinc-200 hover:text-[#E11D48]">
                          @{rec.recipientUsername}
                        </Link>
                      </>
                    )}{' '}
                    · {new Date(rec.sentAt).toLocaleDateString()}
                  </p>
                  <p className="mt-2 border-l-2 border-zinc-700 pl-3 text-xs text-zinc-300">“{rec.reason}”</p>
                </div>
              </div>

              {direction === 'RECEIVED' && rec.status === 'PENDING' && (
                <div className="flex shrink-0 items-center gap-2">
                  <button
                    onClick={async () => {
                      await api.acceptRecommendation(rec.id, 'PLANNING');
                      await refresh();
                    }}
                    className="inline-flex items-center gap-1 rounded-[4px] bg-[#E11D48] px-3 py-1.5 text-xs font-semibold text-white hover:bg-rose-500"
                  >
                    <Check className="h-3.5 w-3.5" />
                    Aceptar
                  </button>
                  <button
                    onClick={async () => {
                      await api.dismissRecommendation(rec.id);
                      await refresh();
                    }}
                    className="inline-flex items-center gap-1 rounded-[4px] border border-zinc-800 px-3 py-1.5 text-xs text-zinc-400 hover:border-zinc-600 hover:text-white"
                  >
                    <X className="h-3.5 w-3.5" />
                    Descartar
                  </button>
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
