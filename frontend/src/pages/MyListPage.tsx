import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Minus, Plus, RotateCcw, StickyNote, Trash2, XCircle } from 'lucide-react';
import { useEffect, useState, type KeyboardEvent } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { AnimeEntryResponse, WatchStatus } from '../api/types';
import { CoverImage } from '../components/CoverImage';
import { useI18n } from '../i18n/I18nContext';

const TABS: Array<{ value: '' | WatchStatus; label: string }> = [
  { value: '', label: 'Todos' },
  { value: 'WATCHING', label: 'Viendo' },
  { value: 'PLANNING', label: 'Planificado' },
  { value: 'COMPLETED', label: 'Completado' },
  { value: 'ON_HOLD', label: 'Pausado' },
  { value: 'DROPPED', label: 'Abandonado' },
];

const STATUS_LABELS: Record<WatchStatus, string> = {
  WATCHING: 'Viendo',
  PLANNING: 'Planificado',
  COMPLETED: 'Completado',
  ON_HOLD: 'Pausado',
  DROPPED: 'Abandonado',
};

function EpisodeProgressControl({
  episodesWatched,
  totalEpisodes,
  onDecrement,
  onIncrement,
  onSet,
}: {
  episodesWatched: number;
  totalEpisodes: number | null;
  onDecrement: () => void;
  onIncrement: () => void;
  onSet: (targetEpisode: number) => void;
}) {
  const [draft, setDraft] = useState(String(episodesWatched));

  useEffect(() => {
    setDraft(String(episodesWatched));
  }, [episodesWatched]);

  function commit() {
    const trimmed = draft.trim();
    if (!trimmed) {
      setDraft(String(episodesWatched));
      return;
    }
    const parsed = Number.parseInt(trimmed, 10);
    if (Number.isNaN(parsed) || parsed < 0) {
      setDraft(String(episodesWatched));
      return;
    }
    const clamped = totalEpisodes !== null ? Math.min(parsed, totalEpisodes) : parsed;
    setDraft(String(clamped));
    if (clamped !== episodesWatched) {
      onSet(clamped);
    }
  }

  function handleKeyDown(e: KeyboardEvent<HTMLInputElement>) {
    if (e.key === 'Enter') {
      e.currentTarget.blur();
    } else if (e.key === 'Escape') {
      setDraft(String(episodesWatched));
      e.currentTarget.blur();
    }
  }

  return (
    <div
      className="flex items-center overflow-hidden rounded-lg border border-zinc-700 bg-zinc-950"
      title="Podés usar - / + o escribir directamente el número de episodios vistos y presionar Enter"
    >
      <button
        type="button"
        onClick={onDecrement}
        disabled={episodesWatched <= 0}
        className="px-2 py-1.5 text-zinc-300 hover:bg-zinc-800 disabled:opacity-30"
        title="Restar 1 episodio (-1)"
      >
        <Minus className="h-3.5 w-3.5" />
      </button>

      <div className="flex items-center gap-1 border-x border-zinc-800 px-2 py-1 font-mono text-xs">
        <input
          type="text"
          inputMode="numeric"
          aria-label="Episodios vistos"
          value={draft}
          onFocus={(e) => e.currentTarget.select()}
          onChange={(e) => setDraft(e.target.value.replace(/[^0-9]/g, ''))}
          onBlur={commit}
          onKeyDown={handleKeyDown}
          className="w-11 rounded bg-zinc-900/90 px-1 py-0.5 text-center font-mono text-xs font-semibold text-white focus:bg-indigo-950/70 focus:outline-none focus:ring-1 focus:ring-indigo-500"
        />
        <span className="text-zinc-500">/ {totalEpisodes ?? '∞'}</span>
      </div>

      <button
        type="button"
        onClick={onIncrement}
        disabled={totalEpisodes !== null && episodesWatched >= totalEpisodes}
        className="px-2 py-1.5 text-indigo-300 hover:bg-indigo-600 hover:text-white disabled:opacity-30"
        title="Sumar 1 episodio (+1)"
      >
        <Plus className="h-3.5 w-3.5" />
      </button>
    </div>
  );
}

export function MyListPage() {
  const queryClient = useQueryClient();
  const { formatTitle } = useI18n();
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
    await queryClient.invalidateQueries({ queryKey: ['user-profile'] });
    await queryClient.invalidateQueries({ queryKey: ['user-list'] });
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
    if (!window.confirm(`¿Eliminar "${formatTitle(entry.anime)}" de tu lista personal? (RN-026)`)) {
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
            Ingresá directamente la cantidad de episodios vistos o usá +1 / -1, calificaciones y rewatches.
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
            const canComplete = total !== null && entry.anime.airingStatus === 'FINISHED';
            const canRewatch = entry.status === 'COMPLETED' && canComplete;
            const pct = total ? Math.min(100, Math.round((entry.episodesWatched / total) * 100)) : null;
            const shownTitle = formatTitle(entry.anime);

            return (
              <div
                key={entry.id}
                className="rounded-2xl border border-zinc-800/80 bg-zinc-900/50 p-4 transition hover:border-zinc-700"
              >
                <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
                  <div className="flex items-center gap-3.5">
                    <Link to={`/anime/${entry.anime.id}`} className="h-16 w-12 shrink-0 overflow-hidden rounded-lg bg-zinc-800">
                      <CoverImage src={entry.anime.coverImageUrl} title={shownTitle} compact />
                    </Link>
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <Link
                          to={`/anime/${entry.anime.id}`}
                          className="text-sm font-semibold text-white hover:text-indigo-300"
                        >
                          {shownTitle}
                        </Link>
                        <span className="rounded bg-zinc-800 px-1.5 py-0.5 text-[10px] font-medium text-zinc-300">
                          {STATUS_LABELS[entry.status]}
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

                      {pct !== null && (
                        <div className="mt-2 flex items-center gap-2.5">
                          <div className="h-1.5 w-36 overflow-hidden rounded-full bg-zinc-800">
                            <div className="h-full rounded-full bg-indigo-500" style={{ width: `${pct}%` }} />
                          </div>
                          <span className="text-[11px] text-zinc-500">{pct}%</span>
                        </div>
                      )}
                    </div>
                  </div>

                  {/* Quick controls: inline numeric episode input (MAL style) + status + score */}
                  <div className="flex flex-wrap items-center gap-2">
                    <EpisodeProgressControl
                      episodesWatched={entry.episodesWatched}
                      totalEpisodes={total}
                      onDecrement={() => void runAction(() => api.updateProgress(entry.anime.id, 'DECREMENT'))}
                      onIncrement={() => void runAction(() => api.updateProgress(entry.anime.id, 'INCREMENT'))}
                      onSet={(target) => void runAction(() => api.updateProgress(entry.anime.id, 'SET', target))}
                    />

                    <select
                      aria-label="Estado"
                      value={entry.status}
                      onChange={(e) =>
                        void runAction(() =>
                          api.updateEntry(entry.anime.id, { status: e.target.value as WatchStatus }),
                        )
                      }
                      className="rounded-lg border border-zinc-700 bg-zinc-950 px-2 py-1.5 text-xs text-zinc-200"
                    >
                      <option value="WATCHING">Viendo</option>
                      <option value="PLANNING">Planificado</option>
                      <option value="COMPLETED" disabled={!canComplete}>
                        Completado
                      </option>
                      <option value="ON_HOLD">Pausado</option>
                      <option value="DROPPED">Abandonado</option>
                    </select>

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
