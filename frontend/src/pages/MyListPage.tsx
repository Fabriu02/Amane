import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Minus, Plus, RotateCcw, StickyNote, Trash2, XCircle } from 'lucide-react';
import { useEffect, useState, type KeyboardEvent } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { AnimeEntryResponse, WatchStatus } from '../api/types';
import { CoverImage } from '../components/CoverImage';
import { ListRowSkeleton } from '../components/Skeletons';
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
  WATCHING: 'VIENDO',
  PLANNING: 'PLANIFICADO',
  COMPLETED: 'COMPLETADO',
  ON_HOLD: 'PAUSADO',
  DROPPED: 'ABANDONADO',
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
      className="flex items-center rounded-[3px] border border-zinc-800 bg-[#111114]"
      title="Escribí el número de episodios y presioná Enter, o usá - / +"
    >
      <button
        type="button"
        onClick={onDecrement}
        disabled={episodesWatched <= 0}
        className="px-2 py-1.5 text-zinc-400 transition-colors hover:bg-zinc-800 hover:text-white disabled:opacity-25"
        title="Restar 1 episodio (-1)"
      >
        <Minus className="h-3 w-3" />
      </button>

      <div className="flex items-center gap-1 border-x border-zinc-800 px-2 py-0.5 font-mono text-xs">
        <input
          type="text"
          inputMode="numeric"
          aria-label="Episodios vistos"
          value={draft}
          onFocus={(e) => e.currentTarget.select()}
          onChange={(e) => setDraft(e.target.value.replace(/[^0-9]/g, ''))}
          onBlur={commit}
          onKeyDown={handleKeyDown}
          className="w-10 bg-transparent py-0.5 text-right font-mono text-xs font-semibold text-white focus:outline-none"
        />
        <span className="text-zinc-500">/{totalEpisodes ?? '∞'}</span>
      </div>

      <button
        type="button"
        onClick={onIncrement}
        disabled={totalEpisodes !== null && episodesWatched >= totalEpisodes}
        className="px-2 py-1.5 text-zinc-300 transition-colors hover:bg-[#E11D48] hover:text-white disabled:opacity-25"
        title="Sumar 1 episodio (+1)"
      >
        <Plus className="h-3 w-3" />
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
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="font-mono text-[10px] uppercase tracking-[0.18em] text-zinc-500">Registro personal</p>
          <h1 className="mt-1 font-display text-2xl font-bold text-white">Mi Lista</h1>
        </div>
        <Link
          to="/"
          className="rounded-[4px] border border-zinc-800 bg-[#111114] px-3.5 py-1.5 font-mono text-xs text-zinc-200 transition-colors hover:border-[#E11D48] hover:text-white"
        >
          + Explorar catálogo
        </Link>
      </div>

      {/* Underline Status Filter Bar */}
      <div className="flex flex-wrap gap-5 border-b border-zinc-800/90">
        {TABS.map((t) => (
          <button
            key={t.label}
            onClick={() => setStatusFilter(t.value)}
            className={`-mb-px border-b-2 pb-2.5 font-mono text-xs uppercase tracking-wider transition-colors ${
              statusFilter === t.value
                ? 'border-[#E11D48] font-semibold text-white'
                : 'border-transparent text-zinc-500 hover:text-zinc-200'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      {error && <p className="border-l-2 border-[#E11D48] pl-3 text-xs text-rose-300">{error}</p>}

      {isLoading ? (
        <ListRowSkeleton count={5} />
      ) : !data || data.content.length === 0 ? (
        <div className="border-b border-zinc-800/80 py-16 text-center">
          <p className="font-mono text-xs uppercase tracking-widest text-zinc-500">
            No hay obras registradas en este filtro
          </p>
        </div>
      ) : (
        <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
          {data.content.map((entry) => {
            const total = entry.anime.totalEpisodes;
            const canComplete = total !== null && entry.anime.airingStatus === 'FINISHED';
            const canRewatch = entry.status === 'COMPLETED' && canComplete;
            const pct = total ? Math.min(100, Math.round((entry.episodesWatched / total) * 100)) : null;
            const shownTitle = formatTitle(entry.anime);

            return (
              <div key={entry.id} className="py-3.5 transition-colors hover:bg-white/[0.015]">
                <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                  <div className="flex min-w-0 items-center gap-3.5">
                    <Link
                      to={`/anime/${entry.anime.id}`}
                      className="h-14 w-10 shrink-0 overflow-hidden rounded-[3px] bg-[#111114] ring-1 ring-white/10"
                    >
                      <CoverImage src={entry.anime.coverImageUrl} title={shownTitle} compact />
                    </Link>

                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <Link
                          to={`/anime/${entry.anime.id}`}
                          className="truncate text-sm font-medium text-white transition-colors hover:text-[#E11D48]"
                        >
                          {shownTitle}
                        </Link>
                        {entry.rewatchActive && (
                          <span className="font-mono text-[10px] font-semibold uppercase tracking-wider text-[#E11D48]">
                            [REWATCH]
                          </span>
                        )}
                        {entry.rewatchCount > 0 && (
                          <span className="font-mono text-[10px] text-zinc-500">×{entry.rewatchCount}</span>
                        )}
                      </div>

                      <div className="mt-1.5 flex items-center gap-3">
                        <span className="font-mono text-[10px] uppercase tracking-wider text-zinc-500">
                          {entry.anime.format} · {STATUS_LABELS[entry.status]}
                        </span>
                        {pct !== null && (
                          <div className="h-[2px] w-28 bg-zinc-800">
                            <div className="h-full bg-[#E11D48]" style={{ width: `${pct}%` }} />
                          </div>
                        )}
                      </div>
                    </div>
                  </div>

                  {/* Compact Ledger Controls */}
                  <div className="flex flex-wrap items-center gap-1.5">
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
                      className="rounded-[3px] border border-zinc-800 bg-[#111114] px-2 py-1.5 font-mono text-[11px] text-zinc-300"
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
                      className="rounded-[3px] border border-zinc-800 bg-[#111114] px-2 py-1.5 font-mono text-[11px] text-zinc-200"
                    >
                      <option value="">—</option>
                      {[10, 9, 8, 7, 6, 5, 4, 3, 2, 1].map((n) => (
                        <option key={n} value={n}>
                          ★ {n}
                        </option>
                      ))}
                    </select>

                    {canRewatch && (
                      <button
                        onClick={() => void runAction(() => api.startRewatch(entry.anime.id))}
                        className="rounded-[3px] border border-zinc-800 bg-[#111114] p-1.5 text-zinc-400 hover:border-zinc-600 hover:text-white"
                        title="Iniciar rewatch (RN-011)"
                      >
                        <RotateCcw className="h-3.5 w-3.5" />
                      </button>
                    )}

                    {entry.rewatchActive && (
                      <button
                        onClick={() => void runAction(() => api.cancelRewatch(entry.anime.id))}
                        className="rounded-[3px] border border-[#E11D48]/50 bg-[#111114] p-1.5 text-[#E11D48] hover:bg-[#E11D48] hover:text-white"
                        title="Cancelar rewatch (RN-028)"
                      >
                        <XCircle className="h-3.5 w-3.5" />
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
                      aria-label="Notas privadas"
                      className={`rounded-[3px] border p-1.5 transition-colors ${
                        entry.notes
                          ? 'border-[#E11D48]/50 bg-[#E11D48]/10 text-[#E11D48]'
                          : 'border-zinc-800 bg-[#111114] text-zinc-500 hover:text-white'
                      }`}
                      title="Notas privadas"
                    >
                      <StickyNote className="h-3.5 w-3.5" />
                    </button>

                    <button
                      onClick={() => handleDelete(entry)}
                      aria-label="Eliminar de mi lista"
                      className="rounded-[3px] border border-zinc-800 bg-[#111114] p-1.5 text-zinc-500 transition-colors hover:border-red-500/60 hover:text-red-400"
                      title="Eliminar (RN-026)"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>

                {editingNoteId === entry.id && (
                  <div className="mt-3 flex flex-col gap-2 pl-13.5">
                    <textarea
                      aria-label="Nota personal"
                      value={noteDraft}
                      onChange={(e) => setNoteDraft(e.target.value)}
                      maxLength={500}
                      rows={2}
                      placeholder="Nota personal (solo visible según tu configuración RN-025)..."
                      className="w-full rounded-[3px] border border-zinc-800 bg-[#111114] p-2.5 text-xs text-white"
                    />
                    <div className="flex justify-end gap-2">
                      <button
                        onClick={() => setEditingNoteId(null)}
                        className="px-2.5 py-1 font-mono text-[11px] uppercase text-zinc-500 hover:text-white"
                      >
                        Cancelar
                      </button>
                      <button
                        onClick={async () => {
                          await runAction(() => api.updateEntry(entry.anime.id, { notes: noteDraft || null }));
                          setEditingNoteId(null);
                        }}
                        className="rounded-[3px] bg-[#E11D48] px-3 py-1 font-mono text-[11px] font-semibold uppercase text-white hover:bg-rose-500"
                      >
                        Guardar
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
