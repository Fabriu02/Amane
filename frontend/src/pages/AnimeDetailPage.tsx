import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, Plus, Send, Star } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api/client';
import { ApiError } from '../api/mockApi';
import type { AiringStatus, WatchStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { AnimeCard } from '../components/AnimeCard';
import { AnimeEpisodesSection } from '../components/AnimeEpisodesSection';
import { CoverImage } from '../components/CoverImage';
import { DetailSkeleton } from '../components/Skeletons';
import {
  Breadcrumb,
  Button,
  SelectField,
  TextArea,
  TextInput,
  WatchStatusBadge,
  useToast,
} from '../components/ui';
import { formatMessage, translateSeason, useI18n } from '../i18n/I18nContext';
import { formatGenreLabel } from '../utils/animeSearch';

export function AnimeDetailPage() {
  const { animeId = '' } = useParams();
  const { user } = useAuth();
  const { formatTitle, lang, t } = useI18n();
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const airingLabels: Record<AiringStatus, string> = {
    FINISHED: t.airingFinished,
    AIRING: t.airingBadge,
    NOT_YET_AIRED: t.upcoming,
  };

  const [selectedStatus, setSelectedStatus] = useState<WatchStatus>('PLANNING');
  const [adding, setAdding] = useState(false);
  const [togglingFavorite, setTogglingFavorite] = useState(false);
  const [showRecPanel, setShowRecPanel] = useState(false);
  const [recFriend, setRecFriend] = useState('');
  const [recReason, setRecReason] = useState('');
  const [sendingRec, setSendingRec] = useState(false);
  const [recError, setRecError] = useState<string | null>(null);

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

  const { data: myFavorites } = useQuery({
    queryKey: ['my-favorites'],
    queryFn: () => api.getMyFavoriteAnimes(),
    enabled: user?.accountStatus === 'ACTIVE',
  });

  const existingEntry = myList?.content.find((e) => e.anime.id === animeId);
  const favoriteIds = myFavorites?.items.map((item) => item.id) ?? [];
  const isFavorite = Boolean(anime && favoriteIds.includes(anime.id));
  const canComplete = anime?.airingStatus === 'FINISHED' && anime?.totalEpisodes !== null;

  // Validación en tiempo real (DdS Componentes de Entrada pág. 16)
  const trimmedReason = recReason.trim();
  const reasonInlineError =
    trimmedReason.length > 0 && trimmedReason.length < 10
      ? formatMessage(t.recReasonMinCharsError, { remaining: 10 - trimmedReason.length })
      : null;

  async function handleAdd() {
    if (!anime) return;
    setAdding(true);
    try {
      await api.addAnime(anime.id, selectedStatus);
      await queryClient.invalidateQueries({ queryKey: ['my-list'] });
      await queryClient.invalidateQueries({ queryKey: ['user-profile'] });
      notify(formatMessage(t.addedToListToast, { title: formatTitle(anime) }), 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : t.addToListError, 'error');
    } finally {
      setAdding(false);
    }
  }

  async function handleToggleFavorite() {
    if (!anime || togglingFavorite) return;
    if (!isFavorite && favoriteIds.length >= 5) {
      notify(t.favoriteLimitToast, 'error');
      return;
    }
    const nextIds = isFavorite
      ? favoriteIds.filter((id) => id !== anime.id)
      : [...favoriteIds, anime.id];
    setTogglingFavorite(true);
    try {
      await api.updateMyFavoriteAnimes(nextIds);
      await queryClient.invalidateQueries({ queryKey: ['my-favorites'] });
      await queryClient.invalidateQueries({ queryKey: ['user-profile'] });
      notify(
        formatMessage(isFavorite ? t.favoriteRemovedToast : t.favoriteAddedToast, {
          title: formatTitle(anime),
        }),
        'success',
      );
    } catch (err: unknown) {
      if (err instanceof ApiError && err.errorCode === 'FAVORITES_LIMIT_EXCEEDED') {
        notify(t.favoriteLimitToast, 'error');
      } else {
        notify(err instanceof Error ? err.message : t.favoriteError, 'error');
      }
    } finally {
      setTogglingFavorite(false);
    }
  }

  async function handleSendRecommendation(e: FormEvent) {
    e.preventDefault();
    if (!anime || reasonInlineError) return;
    setRecError(null);
    setSendingRec(true);
    const targetUsername = recFriend.trim();
    try {
      await api.sendRecommendation(targetUsername, anime.id, trimmedReason);
      setShowRecPanel(false);
      setRecFriend('');
      setRecReason('');
      notify(formatMessage(t.recSentToast, { username: targetUsername }), 'success');
    } catch (err: unknown) {
      setRecError(err instanceof Error ? err.message : t.recSendError);
    } finally {
      setSendingRec(false);
    }
  }

  const shownTitle = anime ? formatTitle(anime) : '—';

  return (
    <div className="space-y-8">
      <Breadcrumb items={[{ label: t.explore, to: '/' }, { label: shownTitle }]} />

      {isLoading ? (
        <DetailSkeleton />
      ) : !anime ? (
        <div className="space-y-4 py-16 text-center">
          <p className="text-base font-semibold text-white">{t.animeNotFoundTitle}</p>
          <Link to="/" className="inline-block text-sm font-medium text-[#E11D48] hover:underline">
            {t.backToExplore}
          </Link>
        </div>
      ) : (
        <>
          <div className="grid gap-8 md:grid-cols-[240px_1fr] md:gap-10">
            <div className="aspect-[2/3] w-48 overflow-hidden rounded-[4px] bg-[#111114] ring-1 ring-white/15 md:w-full">
              <CoverImage src={anime.coverImageUrl} title={shownTitle} />
            </div>

            <div className="space-y-6">
              <div>
                <p className="font-mono text-xs uppercase tracking-[0.14em] text-zinc-400">
                  <span className="font-semibold text-[#E11D48]">{anime.format}</span>
                  {' · '}
                  {airingLabels[anime.airingStatus]}
                  {' · '}
                  {anime.totalEpisodes
                    ? formatMessage(t.episodesCount, { count: anime.totalEpisodes })
                    : t.openEndedEpisodes}
                  {anime.durationMinutes ? ` · ${anime.durationMinutes} min` : ''}
                  {anime.seasonYear
                    ? ` · ${anime.season ? `${translateSeason(anime.season, t)} ` : ''}${anime.seasonYear}`
                    : ''}
                </p>
                <h1 className="mt-2 font-display text-3xl font-bold leading-tight text-white sm:text-4xl">
                  {shownTitle}
                </h1>
              </div>

              <div className="grid grid-cols-2 gap-6 border-y border-zinc-800/90 py-4 sm:grid-cols-3">
                <div>
                  <p className="font-mono text-[11px] uppercase tracking-[0.15em] text-zinc-400">
                    {t.globalScoreLabel}
                  </p>
                  <p className="mt-1 font-mono text-2xl font-semibold text-white">
                    {anime.globalScore !== null ? anime.globalScore.toFixed(2) : '—'}
                  </p>
                </div>

                <div className="sm:border-l sm:border-zinc-800/90 sm:pl-6">
                  <p className="font-mono text-[11px] uppercase tracking-[0.15em] text-zinc-400">
                    {t.amaneScoreLabel}
                  </p>
                  {anime.amaneMetric?.amaneScore != null ? (
                    <div className="mt-1 flex items-baseline gap-2">
                      <p className="font-mono text-2xl font-semibold text-white">
                        {anime.amaneMetric.amaneScore.toFixed(2)}
                      </p>
                      <span className="font-mono text-xs text-zinc-400">
                        {formatMessage(t.votesCount, { count: anime.amaneMetric.voteCount })}
                      </span>
                    </div>
                  ) : (
                    <p className="mt-1 text-sm text-zinc-400">{t.calibrating}</p>
                  )}
                </div>

                <div className="col-span-2 border-t border-zinc-800/90 pt-3 sm:col-span-1 sm:border-l sm:border-t-0 sm:pl-6 sm:pt-0">
                  <p className="font-mono text-[11px] uppercase tracking-[0.15em] text-zinc-400">
                    {t.rewatchIndexLabel}
                  </p>
                  {anime.rewatchMetric.rewatchIndex !== null ? (
                    <div className="mt-1 flex items-baseline gap-2">
                      <p className="font-mono text-2xl font-semibold text-white">
                        {anime.rewatchMetric.rewatchIndex.toFixed(1)}%
                      </p>
                      <span className="font-mono text-[11px] uppercase text-zinc-400">
                        {anime.rewatchMetric.confidenceLabel === 'REPRESENTATIVE_SAMPLE'
                          ? t.representative
                          : t.calibrating}
                      </span>
                    </div>
                  ) : (
                    <p className="mt-1 text-sm text-zinc-400">{t.noRewatchesYet}</p>
                  )}
                </div>
              </div>

              <div className="flex flex-wrap items-center gap-2 text-xs text-zinc-300">
                {anime.studios.length > 0 && (
                  <span className="mr-2 font-mono text-xs text-zinc-200">
                    {t.studioLabel}: {anime.studios.join(', ')}
                  </span>
                )}
                {anime.genres.map((g) => (
                  <Link
                    key={g}
                    to={`/?genre=${encodeURIComponent(g)}`}
                    className="rounded-[3px] border border-zinc-800 bg-[#111114] px-2.5 py-1 text-xs text-zinc-300 transition-colors hover:border-[#E11D48] hover:text-white"
                  >
                    {formatGenreLabel(g, lang)}
                  </Link>
                ))}
              </div>

              {user?.accountStatus === 'ACTIVE' && (
                <div className="space-y-3 pt-1">
                  <div className="flex flex-wrap items-end gap-3">
                    {existingEntry ? (
                      <div className="flex flex-wrap items-center gap-3 rounded-[4px] border border-zinc-800 bg-[#111114] px-4 py-2.5">
                        <Check className="h-4 w-4 text-emerald-400" aria-hidden="true" />
                        <span className="text-sm text-zinc-200">{t.inYourList}</span>
                        <WatchStatusBadge status={existingEntry.status} />
                        <span className="font-mono text-xs text-zinc-300">
                          {existingEntry.episodesWatched}/{anime.totalEpisodes ?? '∞'} {t.epsShort}
                        </span>
                        <Link to="/list" className="ml-1 text-sm font-semibold text-[#E11D48] hover:underline">
                          {t.editInMyList}
                        </Link>
                      </div>
                    ) : (
                      <>
                        <div className="w-48">
                          <SelectField
                            label={t.statusInYourList}
                            value={selectedStatus}
                            onChange={(e) => setSelectedStatus(e.target.value as WatchStatus)}
                          >
                            <option value="PLANNING">{t.watchStatusPlanning}</option>
                            <option value="WATCHING">{t.watchStatusWatching}</option>
                            <option value="COMPLETED" disabled={!canComplete}>
                              {t.watchStatusCompleted} {!canComplete ? t.notFinishedSuffix : ''}
                            </option>
                            <option value="ON_HOLD">{t.watchStatusOnHold}</option>
                            <option value="DROPPED">{t.watchStatusDropped}</option>
                          </SelectField>
                        </div>
                        <Button
                          variant="primary"
                          loading={adding}
                          loadingText={t.saving}
                          leftIcon={<Plus className="h-4 w-4" />}
                          onClick={() => void handleAdd()}
                        >
                          {t.saveToMyList}
                        </Button>
                      </>
                    )}

                    <Button
                      variant={isFavorite ? 'primary' : 'secondary'}
                      loading={togglingFavorite}
                      loadingText={t.saving}
                      aria-pressed={isFavorite}
                      aria-label={formatMessage(t.favoriteButtonAria, { title: shownTitle })}
                      leftIcon={
                        <Star
                          className={`h-4 w-4 ${isFavorite ? 'fill-white text-white' : 'text-amber-400'}`}
                          aria-hidden="true"
                        />
                      }
                      onClick={() => void handleToggleFavorite()}
                    >
                      {isFavorite ? t.favoriteButtonActive : t.favoriteButtonAdd}
                    </Button>

                    <Button
                      variant="secondary"
                      leftIcon={<Send className="h-4 w-4" />}
                      onClick={() => {
                        setShowRecPanel((v) => !v);
                        setRecError(null);
                      }}
                    >
                      {t.recommendToFriend}
                    </Button>
                  </div>

                  {!existingEntry && !canComplete && <p className="text-xs text-zinc-400">{t.notFinishedNote}</p>}
                </div>
              )}

              {showRecPanel && (
                <form
                  onSubmit={handleSendRecommendation}
                  className="space-y-4 rounded-[6px] border border-zinc-800 bg-[#111114] p-5"
                >
                  <div>
                    <h2 className="font-display text-base font-bold text-white">{t.sendDirectRecTitle}</h2>
                    <p className="mt-0.5 text-sm text-zinc-400">{t.sendDirectRecSubtitle}</p>
                  </div>

                  <TextInput
                    label={t.friendUsernameLabel}
                    required
                    autoComplete="off"
                    value={recFriend}
                    onChange={(e) => setRecFriend(e.target.value)}
                    placeholder={t.friendUsernamePlaceholder}
                  />

                  <TextArea
                    label={t.recReasonLabel}
                    required
                    minLength={10}
                    maxLength={280}
                    rows={3}
                    value={recReason}
                    onChange={(e) => setRecReason(e.target.value)}
                    placeholder={t.recReasonPlaceholder}
                    hint={t.recReasonHint}
                    error={reasonInlineError}
                  />

                  {recError && (
                    <p role="alert" className="border-l-2 border-rose-500 pl-3 text-sm text-rose-300">
                      {recError}
                    </p>
                  )}

                  <div className="flex items-center justify-end gap-2 pt-1">
                    <Button variant="secondary" onClick={() => setShowRecPanel(false)} disabled={sendingRec}>
                      {t.cancel}
                    </Button>
                    <Button
                      type="submit"
                      variant="primary"
                      loading={sendingRec}
                      loadingText={t.sending}
                      disabled={!recFriend.trim() || trimmedReason.length < 10}
                      disabledReason={t.sendRecDisabledReason}
                    >
                      {t.sendRecommendation}
                    </Button>
                  </div>
                </form>
              )}
            </div>
          </div>

          <AnimeEpisodesSection anime={anime} />

          {anime.sequels.length > 0 && (
            <section className="space-y-6 pt-4">
              <div className="flex items-baseline gap-3 border-b border-zinc-800/90 pb-3">
                <span className="font-mono text-xs text-[#E11D48]">REL</span>
                <h2 className="font-display text-lg font-bold uppercase tracking-wider text-white">
                  {t.sequelsAndRelated}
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
