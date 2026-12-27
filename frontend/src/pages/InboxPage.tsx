import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, Inbox, X } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { RecommendationDirection } from '../api/types';
import { CoverImage } from '../components/CoverImage';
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
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Buzón de Recomendaciones</h1>
          <p className="text-xs text-zinc-400">
            Sugerencias directas de tus amigos centralizadas para que ninguna se pierda en un chat (F-SOC-003).
          </p>
        </div>

        <div className="flex rounded-lg border border-zinc-800 bg-zinc-900 p-0.5 text-xs">
          <button
            onClick={() => setDirection('RECEIVED')}
            className={`rounded-md px-3 py-1.5 font-medium ${
              direction === 'RECEIVED' ? 'bg-indigo-600 text-white' : 'text-zinc-400'
            }`}
          >
            Recibidas
          </button>
          <button
            onClick={() => setDirection('SENT')}
            className={`rounded-md px-3 py-1.5 font-medium ${
              direction === 'SENT' ? 'bg-indigo-600 text-white' : 'text-zinc-400'
            }`}
          >
            Enviadas
          </button>
        </div>
      </div>

      {isLoading ? (
        <p className="text-sm text-zinc-400">Cargando buzón...</p>
      ) : !data || data.content.length === 0 ? (
        <div className="rounded-2xl border border-zinc-800 bg-zinc-900/40 p-10 text-center">
          <Inbox className="mx-auto h-8 w-8 text-zinc-600" />
          <p className="mt-2 text-sm text-zinc-400">No hay recomendaciones en esta bandeja.</p>
        </div>
      ) : (
        <div className="space-y-3">
          {data.content.map((rec) => (
            <div
              key={rec.id}
              className="flex flex-col gap-4 rounded-2xl border border-zinc-800 bg-zinc-900/60 p-4 sm:flex-row sm:items-center sm:justify-between"
            >
              <div className="flex items-start gap-3.5">
                <Link to={`/anime/${rec.anime.id}`} className="h-20 w-14 shrink-0 overflow-hidden rounded-lg bg-zinc-800">
                  <CoverImage src={rec.anime.coverImageUrl} title={formatTitle(rec.anime)} compact />
                </Link>
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Link
                      to={`/anime/${rec.anime.id}`}
                      className="text-sm font-semibold text-white hover:text-indigo-300"
                    >
                      {formatTitle(rec.anime)}
                    </Link>
                    <span className="rounded bg-zinc-800 px-1.5 py-0.5 text-[10px] font-medium text-zinc-300">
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
                            className="font-medium text-indigo-300 hover:underline"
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
                          className="font-medium text-indigo-300 hover:underline"
                        >
                          @{rec.recipientUsername}
                        </Link>
                      </>
                    )}{' '}
                    · {new Date(rec.sentAt).toLocaleString()}
                  </p>
                  <p className="mt-2 rounded-lg bg-zinc-950/70 px-3 py-2 text-sm italic text-zinc-200">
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
                    className="inline-flex items-center gap-1 rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-indigo-500"
                  >
                    <Check className="h-3.5 w-3.5" />
                    Aceptar (+Lista)
                  </button>
                  <button
                    onClick={async () => {
                      await api.dismissRecommendation(rec.id);
                      await refresh();
                    }}
                    className="inline-flex items-center gap-1 rounded-lg border border-zinc-700 px-3 py-2 text-xs text-zinc-300 hover:border-rose-500 hover:text-rose-300"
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
