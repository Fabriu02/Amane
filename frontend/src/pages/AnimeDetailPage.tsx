import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Award, Check, Plus, RefreshCw, Send, Star } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api/client';
import type { WatchStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { AnimeCard } from '../components/AnimeCard';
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
      setFeedback('¡Agregado a tu lista!');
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
      setFeedback('Recomendación enviada al buzón de tu amigo.');
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'No se pudo enviar la recomendación.');
    }
  }

  if (isLoading) return <p className="text-sm text-zinc-400">Cargando ficha del anime...</p>;
  if (!anime) return <p className="text-sm text-rose-400">Anime no encontrado.</p>;

  return (
    <div className="space-y-8">
      <Link to="/" className="inline-flex items-center gap-1.5 text-xs text-zinc-400 hover:text-white">
        <ArrowLeft className="h-3.5 w-3.5" />
        Volver a explorar
      </Link>

      <div className="grid gap-8 md:grid-cols-[240px_1fr]">
        <div className="overflow-hidden rounded-2xl border border-zinc-800 bg-zinc-900">
          {anime.coverImageUrl ? (
            <img src={anime.coverImageUrl} alt={anime.canonicalTitle} className="h-full w-full object-cover" />
          ) : (
            <div className="flex aspect-[3/4] items-center justify-center text-sm text-zinc-600">Sin portada</div>
          )}
        </div>

        <div className="space-y-5">
          <div>
            <div className="flex flex-wrap items-center gap-2 text-xs">
              <span className="rounded bg-indigo-500/20 px-2 py-0.5 font-semibold text-indigo-300">{anime.format}</span>
              <span className="rounded bg-zinc-800 px-2 py-0.5 text-zinc-300">{anime.airingStatus}</span>
              {anime.durationMinutes && <span className="text-zinc-400">{anime.durationMinutes} min</span>}
              <span className="text-zinc-400">
                {anime.totalEpisodes ? `${anime.totalEpisodes} episodios` : 'Emisión abierta (episodios por confirmar)'}
              </span>
            </div>
            <h1 className="mt-2 font-display text-3xl font-bold text-white">{formatTitle(anime)}</h1>
          </div>

          <div className="flex flex-wrap gap-3">
            {anime.amaneMetric?.amaneScore != null && (
              <div className="flex items-center gap-2 rounded-xl border border-indigo-500/30 bg-indigo-500/10 px-4 py-2.5">
                <Award className="h-5 w-5 text-indigo-300" />
                <div>
                  <p className="text-xs text-indigo-200">{t.amaneScoreLabel}</p>
                  <div className="flex items-center gap-2">
                    <p className="text-base font-bold text-white">{anime.amaneMetric.amaneScore.toFixed(2)} / 10</p>
                    <span className="rounded-full bg-indigo-500/20 px-2 py-0.5 text-[10px] font-medium text-indigo-200">
                      {anime.amaneMetric.confidenceLabel === 'REPRESENTATIVE_SAMPLE'
                        ? t.representative
                        : t.calibrating}{' '}
                      ({anime.amaneMetric.voteCount})
                    </span>
                  </div>
                </div>
              </div>
            )}
            {anime.globalScore !== null && (
              <div className="flex items-center gap-2 rounded-xl border border-zinc-800 bg-zinc-900/70 px-4 py-2.5">
                <Star className="h-5 w-5 fill-amber-400 text-amber-400" />
                <div>
                  <p className="text-xs text-zinc-400">Nota global</p>
                  <p className="text-base font-bold text-white">{anime.globalScore.toFixed(2)} / 10</p>
                </div>
              </div>
            )}

            <div className="flex items-center gap-2 rounded-xl border border-zinc-800 bg-zinc-900/70 px-4 py-2.5">
              <RefreshCw className="h-5 w-5 text-indigo-400" />
              <div>
                <p className="text-xs text-zinc-400">Índice de Rewatch (Bayesiano · RN-012)</p>
                {anime.rewatchMetric.rewatchIndex !== null ? (
                  <div className="flex items-center gap-2">
                    <p className="text-base font-bold text-white">{anime.rewatchMetric.rewatchIndex.toFixed(1)}%</p>
                    <span
                      className={`rounded-full px-2 py-0.5 text-[10px] font-medium ${
                        anime.rewatchMetric.confidenceLabel === 'REPRESENTATIVE_SAMPLE'
                          ? 'bg-emerald-500/15 text-emerald-300'
                          : 'bg-amber-500/15 text-amber-300'
                      }`}
                    >
                      {anime.rewatchMetric.confidenceLabel === 'REPRESENTATIVE_SAMPLE'
                        ? 'Muestra representativa'
                        : 'En calibración'}
                    </span>
                  </div>
                ) : (
                  <p className="text-xs text-zinc-500">Sin datos aún</p>
                )}
              </div>
            </div>
          </div>

          <div className="flex flex-wrap gap-2">
            {anime.genres.map((g) => (
              <span key={g} className="rounded-full border border-zinc-800 bg-zinc-900 px-3 py-1 text-xs text-zinc-300">
                {g}
              </span>
            ))}
            {anime.studios.map((s) => (
              <span key={s} className="rounded-full border border-indigo-500/30 bg-indigo-500/10 px-3 py-1 text-xs text-indigo-300">
                Estudio: {s}
              </span>
            ))}
          </div>

          {user?.accountStatus === 'ACTIVE' && (
            <div className="flex flex-wrap items-center gap-3 pt-2">
              {existingEntry ? (
                <Link
                  to="/list"
                  className="inline-flex items-center gap-2 rounded-xl border border-emerald-500/40 bg-emerald-500/10 px-4 py-2.5 text-sm font-medium text-emerald-300"
                >
                  <Check className="h-4 w-4" />
                  En tu lista ({existingEntry.status} · {existingEntry.episodesWatched} eps) — Editar
                </Link>
              ) : (
                <div className="flex items-center gap-2">
                  <select
                    value={selectedStatus}
                    onChange={(e) => setSelectedStatus(e.target.value as WatchStatus)}
                    className="rounded-xl border border-zinc-700 bg-zinc-900 px-3 py-2.5 text-sm text-white"
                  >
                    <option value="PLANNING">Planificado (PLANNING)</option>
                    <option value="WATCHING">Viendo (WATCHING)</option>
                    <option value="COMPLETED" disabled={!canComplete}>
                      Completado {canComplete ? '' : '(no disponible en emisión)'}
                    </option>
                    <option value="ON_HOLD">Pausado (ON_HOLD)</option>
                    <option value="DROPPED">Abandonado (DROPPED)</option>
                  </select>
                  <button
                    onClick={() => void handleAdd()}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white hover:bg-indigo-500"
                  >
                    <Plus className="h-4 w-4" />
                    Guardar en mi lista
                  </button>
                </div>
              )}

              <button
                onClick={() => setShowRecModal((v) => !v)}
                className="inline-flex items-center gap-1.5 rounded-xl border border-zinc-700 bg-zinc-900 px-4 py-2.5 text-sm font-medium text-zinc-200 hover:border-indigo-500"
              >
                <Send className="h-4 w-4" />
                Recomendar a un amigo
              </button>
            </div>
          )}

          {feedback && <p className="rounded-lg bg-emerald-500/10 px-3 py-2 text-sm text-emerald-300">{feedback}</p>}
          {error && <p className="rounded-lg bg-rose-500/10 px-3 py-2 text-sm text-rose-300">{error}</p>}

          {showRecModal && (
            <form onSubmit={handleSendRecommendation} className="space-y-3 rounded-xl border border-zinc-800 bg-zinc-900 p-4">
              <p className="text-sm font-semibold text-white">Enviar recomendación directa (RN-005..008)</p>
              <input
                type="text"
                required
                value={recFriend}
                onChange={(e) => setRecFriend(e.target.value)}
                placeholder="Username de tu amigo (ej. Ren01)"
                className="w-full rounded-lg border border-zinc-700 bg-zinc-950 px-3 py-2 text-sm text-white"
              />
              <textarea
                required
                minLength={10}
                maxLength={280}
                value={recReason}
                onChange={(e) => setRecReason(e.target.value)}
                placeholder="¿Por qué se lo recomendás? (10 a 280 caracteres)"
                rows={2}
                className="w-full rounded-lg border border-zinc-700 bg-zinc-950 p-3 text-sm text-white"
              />
              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setShowRecModal(false)}
                  className="rounded-lg px-3 py-1.5 text-xs text-zinc-400 hover:text-white"
                >
                  Cancelar
                </button>
                <button
                  type="submit"
                  className="rounded-lg bg-indigo-600 px-4 py-1.5 text-xs font-semibold text-white hover:bg-indigo-500"
                >
                  Enviar al buzón
                </button>
              </div>
            </form>
          )}
        </div>
      </div>

      {anime.sequels.length > 0 && (
        <section className="space-y-3">
          <h2 className="font-display text-lg font-semibold text-white">Secuelas y continuidad de franquicia (RN-043)</h2>
          <div className="grid grid-cols-2 gap-4 sm:grid-cols-4 md:grid-cols-5">
            {anime.sequels.map((seq) => (
              <AnimeCard key={seq.id} anime={seq} />
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
