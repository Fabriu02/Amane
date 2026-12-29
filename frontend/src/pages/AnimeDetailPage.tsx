import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Check, Plus } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api/client';
import type { WatchStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { AnimeCard } from '../components/AnimeCard';
import { CoverImage } from '../components/CoverImage';
import { DetailSkeleton } from '../components/Skeletons';
import { useI18n } from '../i18n/I18nContext';

export function AnimeDetailPage() {
  const { animeId = '' } = useParams();
  const { user } = useAuth();
  const { formatTitle, t } = useI18n();
  const queryClient = useQueryClient();

  const [selectedStatus, setSelectedStatus] = useState<WatchStatus>('PLANNING');
  const [feedback, setFeedback] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [showRecModal, setShowRecModal] = useState(false);
  const [recFriend, setRecFriend] = useState('');
  const [recReason, setRecReason] = useState('');

  const { data: anime, isLoading } = useQuery({
    queryKey: ['anime-detail', animeId],
    queryFn: () => api.getAnimeById(animeId),
    enabled: Boolean(animeId),
  });

  const { data: myList } = useQuery({
    queryKey: ['my-list'],
    queryFn: () => api.getMyList(),
    enabled: user?.accountStatus === 'ACTIVE',
  });

  const existingEntry = myList?.content.find((e) => e.anime.id === animeId);
  const canComplete = anime?.airingStatus === 'FINISHED' && anime?.totalEpisodes !== null;

  async function handleAdd() {
    if (!anime) return;
    setError(null);
    setFeedback(null);
    try {
      await api.addAnime(anime.id, selectedStatus);
      await queryClient.invalidateQueries({ queryKey: ['my-list'] });
      await queryClient.invalidateQueries({ queryKey: ['user-profile'] });
      setFeedback('Agregado a tu lista.');
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'No se pudo agregar.');
    }
  }

  async function handleSendRecommendation(e: FormEvent) {
    e.preventDefault();
    if (!anime) return;
    setError(null);
    setFeedback(null);
    try {
      await api.sendRecommendation(recFriend.trim(), anime.id, recReason.trim());
      setShowRecModal(false);
      setRecFriend('');
      setRecReason('');
      setFeedback('Recomendación enviada.');
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'No se pudo enviar la recomendación.');
    }
  }

  return (
    <div className="space-y-10">
      <Link
        to="/"
        className="inline-flex items-center gap-1.5 font-mono text-xs uppercase tracking-wider text-zinc-500 transition-colors hover:text-white"
      >
        <ArrowLeft className="h-3.5 w-3.5" />
        Catálogo
      </Link>

      {isLoading ? (
        <DetailSkeleton />
      ) : !anime ? (
        <p className="py-12 font-mono text-xs uppercase tracking-widest text-zinc-500">Anime no encontrado.</p>
      ) : (
        <>
          <div className="grid gap-10 md:grid-cols-[220px_1fr]">
            <div className="aspect-[2/3] w-48 overflow-hidden rounded-[4px] bg-[#111114] ring-1 ring-white/15 md:w-full">
              <CoverImage src={anime.coverImageUrl} title={formatTitle(anime)} />
            </div>

            <div className="space-y-6">
              <div>
                <p className="font-mono text-xs uppercase tracking-[0.15em] text-zinc-400">
                  <span className="text-[#E11D48]">{anime.format}</span>
                  {' · '}
                  {anime.airingStatus}
                  {' · '}
                  {anime.totalEpisodes ? `${anime.totalEpisodes} EPS` : 'EMISIÓN ABIERTA'}
                  {anime.durationMinutes ? ` · ${anime.durationMinutes} MIN` : ''}
                  {anime.seasonYear ? ` · ${anime.season ?? ''} ${anime.seasonYear}` : ''}
                </p>
                <h1 className="mt-2 font-display text-3xl font-bold leading-tight text-white sm:text-4xl">
                  {formatTitle(anime)}
                </h1>
              </div>

              {/* Architectural Metric Strip */}
              <div className="grid grid-cols-2 gap-6 border-y border-zinc-800/90 py-4 sm:grid-cols-3">
                <div>
                  <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-500">Nota Catálogo</p>
                  <p className="mt-1 font-mono text-2xl font-semibold text-white">
                    {anime.globalScore !== null ? anime.globalScore.toFixed(2) : '—'}
                  </p>
                </div>

                <div className="sm:border-l sm:border-zinc-800/90 sm:pl-6">
                  <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-500">
                    {t.amaneScoreLabel}
                  </p>
                  {anime.amaneMetric?.amaneScore != null ? (
                    <div className="mt-1 flex items-baseline gap-2">
                      <p className="font-mono text-2xl font-semibold text-white">
                        {anime.amaneMetric.amaneScore.toFixed(2)}
                      </p>
                      <span className="font-mono text-[10px] text-zinc-500">({anime.amaneMetric.voteCount} votos)</span>
                    </div>
                  ) : (
                    <p className="mt-1 font-mono text-sm text-zinc-600">En calibración</p>
                  )}
                </div>

                <div className="col-span-2 border-t border-zinc-800/90 pt-3 sm:col-span-1 sm:border-l sm:border-t-0 sm:pl-6 sm:pt-0">
                  <p className="font-mono text-[10px] uppercase tracking-[0.15em] text-zinc-500">
                    Índice Rewatch (RN-012)
                  </p>
                  {anime.rewatchMetric.rewatchIndex !== null ? (
                    <div className="mt-1 flex items-baseline gap-2">
                      <p className="font-mono text-2xl font-semibold text-white">
                        {anime.rewatchMetric.rewatchIndex.toFixed(1)}%
                      </p>
                      <span className="font-mono text-[10px] uppercase text-zinc-500">
                        {anime.rewatchMetric.confidenceLabel === 'REPRESENTATIVE_SAMPLE'
                          ? 'representativo'
                          : 'calibrando'}
                      </span>
                    </div>
                  ) : (
                    <p className="mt-1 font-mono text-sm text-zinc-600">Sin muestra</p>
                  )}
                </div>
              </div>

              {/* Metadata Tags (Genres & Studios) */}
              <div className="flex flex-wrap items-center gap-x-4 gap-y-2 text-xs text-zinc-400">
                {anime.studios.length > 0 && (
                  <span className="font-mono text-xs text-zinc-200">
                    ESTUDIO: {anime.studios.join(', ')}
                  </span>
                )}
                {anime.genres.map((g) => (
                  <span key={g} className="rounded-[3px] border border-zinc-800 bg-[#111114] px-2 py-0.5 text-[11px] text-zinc-300">
                    {g}
                  </span>
                ))}
              </div>

              {user?.accountStatus === 'ACTIVE' && (
                <div className="flex flex-wrap items-center gap-3 pt-1">
                  {existingEntry ? (
                    <Link
                      to="/list"
                      className="inline-flex items-center gap-2 rounded-[4px] border border-zinc-700 bg-[#111114] px-4 py-2 text-xs font-semibold text-white transition-colors hover:border-[#E11D48]"
                    >
                      <Check className="h-3.5 w-3.5 text-[#E11D48]" />
                      En tu lista ({existingEntry.status} · {existingEntry.episodesWatched} eps) — Gestionar
                    </Link>
                  ) : (
                    <div className="flex flex-wrap items-center gap-2">
                      <select
                        aria-label="Estado inicial"
                        value={selectedStatus}
                        onChange={(e) => setSelectedStatus(e.target.value as WatchStatus)}
                        className="rounded-[4px] border border-zinc-800 bg-[#111114] px-3 py-2 text-xs text-white"
                      >
                        <option value="PLANNING">Planificado</option>
                        <option value="WATCHING">Viendo</option>
                        <option value="COMPLETED" disabled={!canComplete}>
                          Completado {canComplete ? '' : '(en emisión)'}
                        </option>
                        <option value="ON_HOLD">Pausado</option>
                        <option value="DROPPED">Abandonado</option>
                      </select>
                      <button
                        onClick={() => void handleAdd()}
                        className="inline-flex items-center gap-1.5 rounded-[4px] bg-[#E11D48] px-4 py-2 text-xs font-semibold text-white transition-colors hover:bg-rose-500"
                      >
                        <Plus className="h-3.5 w-3.5" />
                        Guardar en mi lista
                      </button>
                    </div>
                  )}

                  <button
                    onClick={() => setShowRecModal((v) => !v)}
                    className="rounded-[4px] border border-zinc-800 bg-transparent px-4 py-2 text-xs font-medium text-zinc-300 transition-colors hover:border-zinc-600 hover:text-white"
                  >
                    Recomendar a un amigo
                  </button>
                </div>
              )}

              {feedback && <p className="border-l-2 border-emerald-500 pl-3 text-xs text-emerald-300">{feedback}</p>}
              {error && <p className="border-l-2 border-[#E11D48] pl-3 text-xs text-rose-300">{error}</p>}

              {showRecModal && (
                <form
                  onSubmit={handleSendRecommendation}
                  className="space-y-3 rounded-[4px] border border-zinc-800 bg-[#111114] p-4"
                >
                  <p className="font-mono text-xs uppercase tracking-wider text-zinc-300">
                    Enviar recomendación directa (RN-005..008)
                  </p>
                  <input
                    type="text"
                    required
                    aria-label="Username de tu amigo"
                    value={recFriend}
                    onChange={(e) => setRecFriend(e.target.value)}
                    placeholder="Username (ej. Ren01)"
                    className="w-full rounded-[4px] border border-zinc-800 bg-[#09090B] px-3 py-2 text-xs text-white placeholder-zinc-600"
                  />
                  <textarea
                    required
                    minLength={10}
                    maxLength={280}
                    aria-label="Motivo de la recomendación"
                    value={recReason}
                    onChange={(e) => setRecReason(e.target.value)}
                    placeholder="Motivo (10 a 280 caracteres)"
                    rows={2}
                    className="w-full rounded-[4px] border border-zinc-800 bg-[#09090B] p-3 text-xs text-white placeholder-zinc-600"
                  />
                  <div className="flex justify-end gap-2">
                    <button
                      type="button"
                      onClick={() => setShowRecModal(false)}
                      className="px-3 py-1.5 text-xs text-zinc-400 hover:text-white"
                    >
                      Cancelar
                    </button>
                    <button
                      type="submit"
                      className="rounded-[4px] bg-[#E11D48] px-4 py-1.5 text-xs font-semibold text-white hover:bg-rose-500"
                    >
                      Enviar
                    </button>
                  </div>
                </form>
              )}
            </div>
          </div>

          {anime.sequels.length > 0 && (
            <section className="space-y-5 pt-4">
              <div className="flex items-baseline gap-3 border-b border-zinc-800/90 pb-2.5">
                <span className="font-mono text-xs text-[#E11D48]">REL</span>
                <h2 className="font-display text-base font-bold uppercase tracking-wider text-white">
                  Continuidad de franquicia (RN-043)
                </h2>
              </div>
              <div className="grid grid-cols-2 gap-x-4 gap-y-8 sm:grid-cols-4 md:grid-cols-6">
                {anime.sequels.map((seq) => (
                  <AnimeCard key={seq.id} anime={seq} />
                ))}
              </div>
            </section>
          )}
        </>
      )}
    </div>
  );
}
