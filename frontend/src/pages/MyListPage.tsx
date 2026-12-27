import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Minus, Plus, RotateCcw, StickyNote, Trash2, XCircle } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { AnimeEntryResponse, WatchStatus } from '../api/types';

const TABS: Array<{ value: '' | WatchStatus; label: string }> = [
  { value: '', label: 'Todos' },
  { value: 'WATCHING', label: 'Viendo' },
  { value: 'PLANNING', label: 'Planificado' },
  { value: 'COMPLETED', label: 'Completado' },
  { value: 'ON_HOLD', label: 'Pausado' },
  { value: 'DROPPED', label: 'Abandonado' },
];

export function MyListPage() {
  const queryClient = useQueryClient();
  const [statusFilter, setStatusFilter] = useState<'' | WatchStatus>('');
  const [editingNoteId, setEditingNoteId] = useState<string | null>(null);
  const [noteDraft, setNoteDraft] = useState('');
  const [error, setError] = useState<string | null>(null);

  const { data, isLoading } = useQuery({
    queryKey: ['my-list', statusFilter],
    queryFn: () => api.getMyList(statusFilter || undefined),
  });

  async function refresh() {
    await queryClient.invalidateQueries({ queryKey: ['my-list'] });
    await queryClient.invalidateQueries({ queryKey: ['discovery'] });
  }

  async function runAction(fn: () => Promise<unknown>) {
    setError(null);
    try {
      await fn();
      await refresh();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Error al actualizar entrada.');
    }
  }

  function handleDelete(entry: AnimeEntryResponse) {
    if (!window.confirm(`¿Eliminar "${entry.anime.canonicalTitle}" de tu lista personal? (RN-026)`)) {
      return;
    }
    void runAction(() => api.deleteEntry(entry.anime.id));
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Mi Lista</h1>
          <p className="text-xs text-zinc-400">
            Control rápido de episodios (+1 / -1), calificaciones y rewatches sin distracciones.
          </p>
        </div>
        <Link
          to="/"
          className="rounded-lg bg-indigo-600 px-4 py-2 text-xs font-semibold text-white hover:bg-indigo-500"
        >
          + Buscar anime
        </Link>
      </div>

      <div className="flex flex-wrap gap-2">
        {TABS.map((t) => (
          <button
            key={t.label}
            onClick={() => setStatusFilter(t.value)}
            className={`rounded-full px-3.5 py-1.5 text-xs font-medium transition ${
              statusFilter === t.value
                ? 'bg-indigo-600 text-white'
                : 'border border-zinc-800 bg-zinc-900 text-zinc-400 hover:text-white'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      {error && <p className="rounded-xl bg-rose-500/10 px-4 py-2.5 text-sm text-rose-300">{error}</p>}

      {isLoading ? (
        <p className="text-sm text-zinc-400">Cargando tu lista...</p>
      ) : !data || data.content.length === 0 ? (
        <div className="rounded-2xl border border-zinc-800 bg-zinc-900/40 p-10 text-center">
          <p className="text-sm text-zinc-400">No tenés animes registrados en esta vista.</p>
          <Link to="/" className="mt-3 inline-block text-xs font-semibold text-indigo-400 hover:underline">
            Explorar catálogo →
          </Link>
        </div>
      ) : (
        <div className="space-y-3">
          {data.content.map((entry) => {
            const total = entry.anime.totalEpisodes;
            const canRewatch = entry.status === 'COMPLETED' && total !== null && entry.anime.airingStatus === 'FINISHED';
            const pct = total ? Math.min(100, Math.round((entry.episodesWatched / total) * 100)) : null;

            return (
              <div
                key={entry.id}
                className="rounded-2xl border border-zinc-800/80 bg-zinc-900/50 p-4 transition hover:border-zinc-700"
              >
                <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
                  <div className="flex items-center gap-3.5">
                    <Link to={`/anime/${entry.anime.id}`} className="h-16 w-12 shrink-0 overflow-hidden rounded-lg bg-zinc-800">
                      {entry.anime.coverImageUrl && (
                        <img
                          src={entry.anime.coverImageUrl}
                          alt={entry.anime.canonicalTitle}
                          className="h-full w-full object-cover"
                        />
                      )}
                    </Link>
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <Link
                          to={`/anime/${entry.anime.id}`}
                          className="text-sm font-semibold text-white hover:text-indigo-300"
                        >
                          {entry.anime.canonicalTitle}
                        </Link>
                        <span className="rounded bg-zinc-800 px-1.5 py-0.5 text-[10px] font-medium text-zinc-300">
                          {entry.status}
                        </span>
                        {entry.rewatchActive && (
                          <span className="rounded bg-violet-500/20 px-1.5 py-0.5 text-[10px] font-semibold text-violet-300">
                            REWATCH EN CURSO
                          </span>
                        )}
                        {entry.rewatchCount > 0 && (
                          <span className="rounded bg-indigo-500/15 px-1.5 py-0.5 text-[10px] font-medium text-indigo-300">
                            Rewatch ×{entry.rewatchCount}
                          </span>
                        )}
                      </div>

                      <div className="mt-1.5 flex items-center gap-3">
                        <span className="font-mono text-xs text-zinc-300">
                          {entry.episodesWatched} / {total ?? '∞'} eps
                        </span>
                        {pct !== null && (
                          <div className="h-1.5 w-28 overflow-hidden rounded-full bg-zinc-800">
                            <div className="h-full rounded-full bg-indigo-500" style={{ width: `${pct}%` }} />
                          </div>
                        )}
                      </div>
                    </div>
                  </div>

                  {/* Quick controls */}
                  <div className="flex flex-wrap items-center gap-2">
                    <div className="flex items-center overflow-hidden rounded-lg border border-zinc-700 bg-zinc-950">
                      <button
                        onClick={() => void runAction(() => api.updateProgress(entry.anime.id, 'DECREMENT'))}
                        disabled={entry.episodesWatched <= 0}
                        className="px-2.5 py-1.5 text-zinc-300 hover:bg-zinc-800 disabled:opacity-30"
                        title="Restar 1 episodio (-1)"
                      >
                        <Minus className="h-3.5 w-3.5" />
                      </button>
                      <button
                        onClick={() => void runAction(() => api.updateProgress(entry.anime.id, 'INCREMENT'))}
                        disabled={total !== null && entry.episodesWatched >= total}
                        className="border-l border-zinc-700 px-2.5 py-1.5 text-indigo-300 hover:bg-indigo-600 hover:text-white disabled:opacity-30"
                        title="Sumar 1 episodio (+1)"
                      >
                        <Plus className="h-3.5 w-3.5" />
                      </button>
                    </div>

                    <select
                      aria-label="Nota"
                      value={entry.score ?? ''}
                      onChange={(e) =>
                        void runAction(() =>
                          api.updateEntry(entry.anime.id, {
                            score: e.target.value ? Number(e.target.value) : null,
                          }),
                        )
                      }
                      className="rounded-lg border border-zinc-700 bg-zinc-950 px-2 py-1.5 text-xs text-amber-300"
                    >
                      <option value="">Nota —</option>
                      {[10, 9, 8, 7, 6, 5, 4, 3, 2, 1].map((n) => (
                        <option key={n} value={n}>
                          ★ {n}
                        </option>
                      ))}
                    </select>

                    {canRewatch && (
                      <button
                        onClick={() => void runAction(() => api.startRewatch(entry.anime.id))}
                        className="inline-flex items-center gap-1 rounded-lg border border-zinc-700 bg-zinc-950 px-2.5 py-1.5 text-xs text-zinc-300 hover:border-violet-500 hover:text-violet-300"
                        title="Iniciar rewatch (RN-011)"
                      >
                        <RotateCcw className="h-3.5 w-3.5" />
                        Rewatch
                      </button>
                    )}

                    {entry.rewatchActive && (
                      <button
                        onClick={() => void runAction(() => api.cancelRewatch(entry.anime.id))}
                        className="inline-flex items-center gap-1 rounded-lg border border-amber-500/40 bg-amber-500/10 px-2.5 py-1.5 text-xs text-amber-300 hover:bg-amber-500/20"
                        title="Cancelar rewatch sin perder progreso (RN-028)"
                      >
                        <XCircle className="h-3.5 w-3.5" />
                        Cancelar rewatch
                      </button>
                    )}

                    <button
                      onClick={() => {
                        if (editingNoteId === entry.id) {
                          setEditingNoteId(null);
                        } else {
                          setEditingNoteId(entry.id);
                          setNoteDraft(entry.notes ?? '');
                        }
                      }}
                      className={`rounded-lg border p-1.5 ${
                        entry.notes
                          ? 'border-indigo-500/40 bg-indigo-500/10 text-indigo-300'
                          : 'border-zinc-700 bg-zinc-950 text-zinc-400 hover:text-white'
                      }`}
                      title="Notas privadas"
                    >
                      <StickyNote className="h-3.5 w-3.5" />
                    </button>

                    <button
                      onClick={() => handleDelete(entry)}
                      className="rounded-lg border border-zinc-800 bg-zinc-950 p-1.5 text-zinc-500 hover:border-rose-500/40 hover:text-rose-400"
                      title="Eliminar de mi lista (RN-026)"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>

                {editingNoteId === entry.id && (
                  <div className="mt-3 flex flex-col gap-2 border-t border-zinc-800 pt-3">
                    <textarea
                      value={noteDraft}
                      onChange={(e) => setNoteDraft(e.target.value)}
                      maxLength={500}
                      rows={2}
                      placeholder="Nota personal (por defecto solo visible para vos · RN-025)..."
                      className="w-full rounded-lg border border-zinc-700 bg-zinc-950 p-2.5 text-xs text-white"
                    />
                    <div className="flex justify-end gap-2">
                      <button
                        onClick={() => setEditingNoteId(null)}
                        className="px-3 py-1 text-xs text-zinc-400 hover:text-white"
                      >
                        Cancelar
                      </button>
                      <button
                        onClick={async () => {
                          await runAction(() => api.updateEntry(entry.anime.id, { notes: noteDraft || null }));
                          setEditingNoteId(null);
                        }}
                        className="rounded-lg bg-indigo-600 px-3 py-1 text-xs font-semibold text-white hover:bg-indigo-500"
                      >
                        Guardar nota
                      </button>
                    </div>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
