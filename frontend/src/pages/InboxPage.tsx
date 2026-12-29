import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, Inbox, X } from 'lucide-react';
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
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="font-display text-2xl font-extrabold text-white">Buzón de Recomendaciones</h1>
          <p className="mt-0.5 text-xs text-zinc-400">
            Sugerencias directas de tus amigos centralizadas para que ninguna se pierda en un chat (F-SOC-003).
          </p>
        </div>

        <div className="flex rounded-xl border border-white/[0.08] bg-zinc-900/80 p-0.5 text-xs font-semibold">
          <button
            onClick={() => setDirection('RECEIVED')}
            className={`rounded-lg px-3.5 py-1.5 transition-colors ${
              direction === 'RECEIVED' ? 'bg-rose-600 text-white shadow-sm' : 'text-zinc-400 hover:text-white'
            }`}
          >
            Recibidas
          </button>
          <button
            onClick={() => setDirection('SENT')}
            className={`rounded-lg px-3.5 py-1.5 transition-colors ${
              direction === 'SENT' ? 'bg-rose-600 text-white shadow-sm' : 'text-zinc-400 hover:text-white'
            }`}
          >
            Enviadas
          </button>
        </div>
      </div>

      {isLoading ? (
        <ListRowSkeleton count={3} />
      ) : !data || data.content.length === 0 ? (
        <div className="rounded-2xl border border-white/[0.07] bg-zinc-900/40 p-12 text-center">
          <Inbox className="mx-auto h-8 w-8 text-zinc-600" />
          <p className="mt-2.5 text-sm text-zinc-400">No hay recomendaciones en esta bandeja.</p>
        </div>
      ) : (
        <div className="space-y-3">
          {data.content.map((rec) => (
            <div
              key={rec.id}
              className="flex flex-col gap-4 rounded-2xl border border-white/[0.07] bg-zinc-900/55 p-4 transition-colors hover:border-rose-500/35 sm:flex-row sm:items-center sm:justify-between"
            >
              <div className="flex items-start gap-3.5">
                <Link
                  to={`/anime/${rec.anime.id}`}
                  className="h-20 w-14 shrink-0 overflow-hidden rounded-lg border border-white/10 bg-zinc-800"
                >
                  <CoverImage src={rec.anime.coverImageUrl} title={formatTitle(rec.anime)} compact />
                </Link>
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Link
                      to={`/anime/${rec.anime.id}`}
                      className="text-sm font-semibold text-white transition-colors hover:text-rose-300"
                    >
                      {formatTitle(rec.anime)}
                    </Link>
                    <span className="rounded-md bg-zinc-800 px-1.5 py-0.5 text-[10px] font-medium text-zinc-300">
                      {rec.status}
                    </span>
                  </div>
                  <p className="mt-1 text-xs text-zinc-400">
                    {direction === 'RECEIVED' ? (
                      rec.senderUsername ? (
                        <>
                          De{' '}
                          <Link
                            to={`/users/${rec.senderUsername}`}
                            className="font-semibold text-rose-300 hover:underline"
                          >
                            @{rec.senderUsername}
                          </Link>
                        </>
                      ) : (
                        'De @usuario eliminado'
                      )
                    ) : (
                      <>
                        Para{' '}
                        <Link
                          to={`/users/${rec.recipientUsername}`}
                          className="font-semibold text-rose-300 hover:underline"
                        >
                          @{rec.recipientUsername}
                        </Link>
                      </>
                    )}{' '}
                    · {new Date(rec.sentAt).toLocaleString()}
                  </p>
                  <p className="mt-2 rounded-xl border border-white/[0.05] bg-black/40 px-3 py-2 text-sm italic text-zinc-200">
                    “{rec.reason}”
                  </p>
                </div>
              </div>

              {direction === 'RECEIVED' && rec.status === 'PENDING' && (
                <div className="flex shrink-0 items-center gap-2">
                  <button
                    onClick={async () => {
                      await api.acceptRecommendation(rec.id, 'PLANNING');
                      await refresh();
                    }}
                    className="inline-flex items-center gap-1 rounded-xl bg-rose-600 px-3.5 py-2 text-xs font-semibold text-white shadow-md shadow-rose-600/25 transition-colors hover:bg-rose-500"
                  >
                    <Check className="h-3.5 w-3.5" />
                    Aceptar (+Lista)
                  </button>
                  <button
                    onClick={async () => {
                      await api.dismissRecommendation(rec.id);
                      await refresh();
                    }}
                    className="inline-flex items-center gap-1 rounded-xl border border-white/10 px-3 py-2 text-xs font-medium text-zinc-300 transition-colors hover:border-red-500/50 hover:text-red-300"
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
