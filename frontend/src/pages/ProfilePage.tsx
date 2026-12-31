import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ArrowLeft,
  ArrowRight,
  Check,
  Heart,
  Lock,
  Pencil,
  Plus,
  Search,
  Send,
  Star,
  UserCheck,
  UserPlus,
  X,
} from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api/client';
import { ApiError } from '../api/mockApi';
import type { AnimeSummary, Visibility, WatchStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { CoverImage } from '../components/CoverImage';
import { ProfileAnalyticsSection } from '../components/ProfileAnalyticsSection';
import { ListRowSkeleton } from '../components/Skeletons';
import {
  Breadcrumb,
  Button,
  Tabs,
  TextInput,
  WatchStatusBadge,
  useToast,
  type TabOption,
} from '../components/ui';
import { formatMessage, useI18n, type UiDictionary } from '../i18n/I18nContext';
import { formatGenreLabel, scoreFlexibleAnimeMatch } from '../utils/animeSearch';

type ProfileMainView = 'LIST' | 'STATS';

function profileChipClass(active: boolean): string {
  return `min-h-8 rounded-[4px] px-3 py-1 font-mono text-xs uppercase tracking-wider transition-all active:scale-[0.98] ${
    active
      ? 'bg-[#E11D48] font-semibold text-white'
      : 'border border-zinc-800 bg-[#111114] text-zinc-300 hover:border-zinc-600 hover:text-white'
  }`;
}

function formatWatchTime(totalMinutes: number, t: UiDictionary): string {
  const totalHours = Math.floor(Math.max(0, totalMinutes) / 60);
  const days = Math.floor(totalHours / 24);
  const hours = totalHours % 24;
  if (days > 0) {
    return formatMessage(t.profileDurationDaysHours, { days, hours });
  }
  return formatMessage(t.profileDurationHours, { hours: totalHours });
}

export function ProfilePage() {
  const { username: routeUsername } = useParams<{ username?: string }>();
  const { user } = useAuth();
  const { formatTitle, lang, t } = useI18n();
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const [mainView, setMainView] = useState<ProfileMainView>('LIST');
  const [tab, setTab] = useState<'ALL' | WatchStatus>('ALL');
  const [profileQuery, setProfileQuery] = useState('');
  const [profileGenre, setProfileGenre] = useState('');

  const [socialBusy, setSocialBusy] = useState(false);

  const [editingFavorites, setEditingFavorites] = useState(false);
  const [draftFavorites, setDraftFavorites] = useState<AnimeSummary[]>([]);
  const [favSearchQuery, setFavSearchQuery] = useState('');
  const [savingFavorites, setSavingFavorites] = useState(false);

  const filterTabs: Array<TabOption<'ALL' | WatchStatus>> = [
    { value: 'ALL', label: t.statusTabAll },
    { value: 'WATCHING', label: t.statusTabWatching },
    { value: 'COMPLETED', label: t.statusTabCompleted },
    { value: 'PLANNING', label: t.statusTabPlanning },
    { value: 'ON_HOLD', label: t.statusTabOnHold },
    { value: 'DROPPED', label: t.statusTabDropped },
  ];

  const mainViewTabs: Array<TabOption<ProfileMainView>> = [
    { value: 'LIST', label: t.profileTabList },
    { value: 'STATS', label: t.profileTabStats },
  ];

  const visibilityLabel: Record<Visibility, string> = {
    PUBLIC: t.visibilityListPublic,
    FRIENDS_ONLY: t.visibilityListFriendsOnly,
    PRIVATE: t.visibilityListPrivate,
  };

  const dateLocale = lang === 'en' ? 'en-US' : 'es-AR';
  const targetUsername = routeUsername ?? user?.username ?? '';

  useEffect(() => {
    setProfileQuery('');
    setProfileGenre('');
    setMainView('LIST');
    setEditingFavorites(false);
    setFavSearchQuery('');
  }, [targetUsername]);

  const isOwnProfile =
    Boolean(user?.username) && targetUsername.toLowerCase() === (user?.username ?? '').toLowerCase();
  const statusFilter = tab === 'ALL' ? undefined : tab;

  const {
    data: profile,
    isLoading: loadingProfile,
    error: profileError,
  } = useQuery({
    queryKey: ['user-profile', targetUsername],
    queryFn: () => api.getUserProfile(targetUsername),
    enabled: Boolean(targetUsername),
    retry: false,
  });

  const {
    data: listData,
    isLoading: loadingList,
    error: listError,
  } = useQuery({
    queryKey: ['user-list', targetUsername, tab],
    queryFn: () => api.getUserList(targetUsername, statusFilter),
    enabled: Boolean(profile) && profile?.canViewContent !== false,
    retry: false,
  });

  const trimmedFavSearch = favSearchQuery.trim();
  const { data: favSuggestions } = useQuery({
    queryKey: ['favorite-anime-suggest', trimmedFavSearch],
    queryFn: () => api.suggestAnimes({ q: trimmedFavSearch, limit: 6 }),
    enabled: editingFavorites && trimmedFavSearch.length > 0,
  });

  if (loadingProfile) {
    return <ListRowSkeleton count={4} />;
  }

  if (profileError || !profile) {
    return (
      <div className="space-y-3 py-16 text-center">
        <p className="text-base font-semibold text-white">
          {formatMessage(t.profileNotFound, { username: targetUsername })}
        </p>
        <p className="text-sm text-zinc-400">{t.profileNotFoundHint}</p>
        <Link to="/" className="mt-2 inline-block text-sm font-medium text-[#E11D48] hover:underline">
          {t.backToExplore}
        </Link>
      </div>
    );
  }

  const isListPrivate =
    listError instanceof ApiError && (listError.status === 403 || listError.errorCode === 'LIST_PRIVATE');
  const canViewProfileContent = profile.canViewContent !== false && !isListPrivate;

  const listEntries = listData?.content ?? [];
  const listGenres = Array.from(new Set(listEntries.flatMap((entry) => entry.anime.genres ?? []))).sort((a, b) =>
    a.localeCompare(b),
  );
  const trimmedProfileQuery = profileQuery.trim();
  const visibleEntries = listEntries.filter((entry) => {
    if (
      profileGenre &&
      !(entry.anime.genres ?? []).some((genre) => genre.toLowerCase() === profileGenre.toLowerCase())
    ) {
      return false;
    }
    if (trimmedProfileQuery && scoreFlexibleAnimeMatch(entry.anime, trimmedProfileQuery, lang) <= 0) {
      return false;
    }
    return true;
  });
  const hasProfileFilters = profileGenre !== '' || trimmedProfileQuery !== '';

  function clearProfileFilters() {
    setProfileQuery('');
    setProfileGenre('');
  }

  async function handleSendFriendRequest() {
    if (!profile || socialBusy) return;
    setSocialBusy(true);
    try {
      await api.sendFriendRequest(profile.username);
      await queryClient.invalidateQueries({ queryKey: ['user-profile', targetUsername] });
      await queryClient.invalidateQueries({ queryKey: ['friendships'] });
      notify(formatMessage(t.friendRequestSentToast, { username: profile.username }), 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : t.friendRequestError, 'error');
    } finally {
      setSocialBusy(false);
    }
  }

  async function handleCancelFriendRequest(friendshipId: string) {
    if (!profile || socialBusy) return;
    setSocialBusy(true);
    try {
      await api.dissolveFriendship(friendshipId);
      await queryClient.invalidateQueries({ queryKey: ['user-profile', targetUsername] });
      await queryClient.invalidateQueries({ queryKey: ['friendships'] });
      notify(formatMessage(t.requestCancelledToast, { username: profile.username }), 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : t.requestCancelError, 'error');
    } finally {
      setSocialBusy(false);
    }
  }

  async function handleAcceptFriendRequest(friendshipId: string) {
    if (!profile || socialBusy) return;
    setSocialBusy(true);
    try {
      await api.acceptFriendship(friendshipId);
      await queryClient.invalidateQueries({ queryKey: ['user-profile', targetUsername] });
      await queryClient.invalidateQueries({ queryKey: ['friendships'] });
      notify(formatMessage(t.friendAcceptedToast, { username: profile.username }), 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : t.friendAcceptError, 'error');
    } finally {
      setSocialBusy(false);
    }
  }

  function openFavoritesEditor() {
    setDraftFavorites(profile?.favorites ? [...profile.favorites] : []);
    setFavSearchQuery('');
    setEditingFavorites(true);
  }

  function handleAddDraftFavorite(anime: AnimeSummary) {
    if (draftFavorites.some((item) => item.id === anime.id)) {
      notify(t.profileFavoritesDuplicateToast, 'info');
      return;
    }
    if (draftFavorites.length >= 5) {
      notify(t.favoriteLimitToast, 'error');
      return;
    }
    setDraftFavorites((prev) => [...prev, anime]);
  }

  function handleRemoveDraftFavorite(animeId: string) {
    setDraftFavorites((prev) => prev.filter((item) => item.id !== animeId));
  }

  function handleMoveDraftFavorite(index: number, delta: -1 | 1) {
    const target = index + delta;
    if (target < 0 || target >= draftFavorites.length) return;
    setDraftFavorites((prev) => {
      const next = [...prev];
      const current = next[index];
      next[index] = next[target];
      next[target] = current;
      return next;
    });
  }

  async function handleSaveFavorites() {
    setSavingFavorites(true);
    try {
      await api.updateMyFavoriteAnimes(draftFavorites.map((item) => item.id));
      await queryClient.invalidateQueries({ queryKey: ['user-profile'] });
      await queryClient.invalidateQueries({ queryKey: ['my-favorites'] });
      setEditingFavorites(false);
      notify(t.profileFavoritesSavedToast, 'success');
    } catch (err: unknown) {
      if (err instanceof ApiError && err.errorCode === 'FAVORITES_LIMIT_EXCEEDED') {
        notify(t.favoriteLimitToast, 'error');
      } else {
        notify(err instanceof Error ? err.message : t.favoriteError, 'error');
      }
    } finally {
      setSavingFavorites(false);
    }
  }

  const favorites = profile.favorites ?? [];
  const social = profile.socialContext;
  const isActiveViewer = user?.accountStatus === 'ACTIVE';

  const quickListCandidates = listEntries
    .map((entry) => entry.anime)
    .filter((anime) => !draftFavorites.some((fav) => fav.id === anime.id))
    .slice(0, 6);

  const searchCandidates = (favSuggestions?.items ?? []).filter(
    (anime) => !draftFavorites.some((fav) => fav.id === anime.id),
  );

  return (
    <div className="space-y-8">
      {!isOwnProfile && (
        <Breadcrumb
          items={[
            { label: t.communityNav, to: '/inbox' },
            { label: t.friends, to: '/friends' },
            { label: `@${profile.username}` },
          ]}
        />
      )}

      <header className="space-y-6">
        <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
          <div className="space-y-2">
            <div className="flex flex-wrap items-center gap-2 font-mono text-xs text-zinc-400">
              <span className="font-semibold text-[#E11D48]">{visibilityLabel[profile.listVisibility]}</span>
              <span>·</span>
              <span>
                {formatMessage(t.memberSince, {
                  date: new Date(profile.createdAt).toLocaleDateString(dateLocale),
                })}
              </span>
            </div>
            <h1 className="font-display text-3xl font-bold text-white">@{profile.username}</h1>
            {profile.bio && <p className="max-w-2xl text-sm leading-relaxed text-zinc-300">{profile.bio}</p>}
          </div>

          {isOwnProfile ? (
            <div className="flex flex-wrap items-center gap-2">
              <Link
                to="/list"
                className="inline-flex min-h-10 items-center rounded-[4px] bg-[#E11D48] px-4 py-2 text-sm font-semibold text-white transition-colors hover:bg-rose-500"
              >
                {t.manageMyList}
              </Link>
              <Link
                to="/settings"
                className="inline-flex min-h-10 items-center rounded-[4px] border border-zinc-700 px-4 py-2 text-sm font-medium text-zinc-200 transition-colors hover:border-zinc-500 hover:bg-zinc-900"
              >
                {t.settingsAndPrivacy}
              </Link>
            </div>
          ) : (
            isActiveViewer &&
            social && (
              <div className="flex flex-wrap items-center gap-2">
                {social.relationship === 'NONE' && (
                  <Button
                    variant="primary"
                    loading={socialBusy}
                    loadingText={t.sending}
                    leftIcon={<UserPlus className="h-4 w-4" />}
                    onClick={() => void handleSendFriendRequest()}
                  >
                    {t.profileAddFriend}
                  </Button>
                )}

                {social.relationship === 'PENDING_OUTGOING' && (
                  <>
                    <span className="inline-flex min-h-10 items-center rounded-[4px] border border-zinc-700 bg-[#111114] px-3.5 py-2 font-mono text-xs text-zinc-300">
                      {t.profileRequestSentBadge}
                    </span>
                    {social.friendshipId && (
                      <Button
                        variant="secondary"
                        size="sm"
                        loading={socialBusy}
                        onClick={() => void handleCancelFriendRequest(social.friendshipId!)}
                      >
                        {t.profileCancelFriendRequest}
                      </Button>
                    )}
                  </>
                )}

                {social.relationship === 'PENDING_INCOMING' && social.friendshipId && (
                  <Button
                    variant="primary"
                    loading={socialBusy}
                    loadingText={t.processing}
                    leftIcon={<Check className="h-4 w-4" />}
                    onClick={() => void handleAcceptFriendRequest(social.friendshipId!)}
                  >
                    {t.profileAcceptFriendRequest}
                  </Button>
                )}

                {social.relationship === 'FRIENDS' && (
                  <>
                    <span className="inline-flex min-h-10 items-center gap-1.5 rounded-[4px] border border-emerald-500/40 bg-emerald-950/40 px-3.5 py-2 font-mono text-xs font-semibold text-emerald-200">
                      <UserCheck className="h-4 w-4 text-emerald-400" aria-hidden="true" />
                      <span>{t.profileFriendsBadge}</span>
                    </span>
                    <Link
                      to="/inbox"
                      className="inline-flex min-h-10 items-center gap-1.5 rounded-[4px] border border-zinc-700 px-3.5 py-2 text-sm font-medium text-zinc-200 transition-colors hover:border-zinc-500 hover:bg-zinc-900"
                    >
                      <Send className="h-3.5 w-3.5 text-[#E11D48]" aria-hidden="true" />
                      <span>{t.inbox}</span>
                    </Link>
                  </>
                )}
              </div>
            )
          )}
        </div>

        {/* Compatibility Card (RN-047, only when content is visible) */}
        {canViewProfileContent && !isOwnProfile && social?.compatibilityPercent != null && (
          <div className="flex flex-col gap-3 rounded-[6px] border border-zinc-800 bg-[#111114] p-4 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-center gap-3">
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-[4px] border border-[#E11D48]/40 bg-[#E11D48]/15">
                <Heart className="h-4 w-4 text-[#E11D48]" aria-hidden="true" />
              </div>
              <div>
                <p className="font-mono text-[11px] uppercase tracking-[0.15em] text-zinc-400">
                  {t.profileCompatibilityLabel}
                </p>
                <p className="text-sm text-zinc-200">
                  <span className="font-mono text-lg font-bold text-white">
                    {social.compatibilityPercent}%
                  </span>{' '}
                  <span className="font-mono text-xs text-zinc-400">
                    · {formatMessage(t.profileSharedAnimes, { count: social.sharedAnimesCount })}
                  </span>
                </p>
              </div>
            </div>

            <div className="w-full sm:w-56">
              <div className="h-2 w-full overflow-hidden rounded-full bg-[#09090B]">
                <div
                  style={{ width: `${social.compatibilityPercent}%` }}
                  className="h-full rounded-full bg-[#E11D48]"
                />
              </div>
            </div>
          </div>
        )}

        {/* Enriched KPI Strip (only when content is visible per RN-024) */}
        {canViewProfileContent && (
          <div className="grid grid-cols-2 gap-y-6 border-y border-zinc-800/90 py-5 sm:grid-cols-3 lg:grid-cols-6 lg:divide-x lg:divide-zinc-800/90">
            <div className="lg:pr-5">
              <p className="font-mono text-[11px] uppercase tracking-[0.15em] text-zinc-400">{t.metricWatchTime}</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">
                {formatWatchTime(profile.stats.totalMinutesWatched ?? 0, t)}
              </p>
              <p className="mt-0.5 font-mono text-[11px] text-zinc-400">
                {profile.stats.totalEpisodesWatched.toLocaleString(dateLocale)} {t.epsShort}
              </p>
            </div>
            <div className="lg:px-5">
              <p className="font-mono text-[11px] uppercase tracking-[0.15em] text-zinc-400">{t.metricWorks}</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">{profile.stats.totalEntries}</p>
            </div>
            <div className="lg:px-5">
              <p className="font-mono text-[11px] uppercase tracking-[0.15em] text-zinc-400">{t.metricCompleted}</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">{profile.stats.completedCount}</p>
              {profile.stats.completionRatePercent != null && (
                <p className="mt-0.5 font-mono text-[11px] text-zinc-400">
                  {formatMessage(t.profileCompletionRate, {
                    percent: Math.round(profile.stats.completionRatePercent),
                  })}
                </p>
              )}
            </div>
            <div className="lg:px-5">
              <p className="font-mono text-[11px] uppercase tracking-[0.15em] text-zinc-400">{t.metricWatching}</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">{profile.stats.watchingCount}</p>
            </div>
            <div className="lg:px-5">
              <p className="font-mono text-[11px] uppercase tracking-[0.15em] text-zinc-400">{t.metricRewatches}</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-white">{profile.stats.totalRewatches}</p>
            </div>
            <div className="lg:pl-5">
              <p className="font-mono text-[11px] uppercase tracking-[0.15em] text-zinc-400">{t.metricMeanScore}</p>
              <p className="mt-1 font-mono text-2xl font-semibold text-[#E11D48]">
                {profile.stats.meanScore != null ? Number(profile.stats.meanScore).toFixed(2) : '—'}
              </p>
            </div>
          </div>
        )}
      </header>

      {/* Favorites Showcase (F-PRF-002, RN-046, hidden when !canViewProfileContent) */}
      {canViewProfileContent && (isOwnProfile || favorites.length > 0) && (
        <section className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-baseline gap-2.5">
              <h2 className="flex items-center gap-2 font-display text-base font-bold uppercase tracking-wider text-white">
                <Star className="h-4 w-4 fill-amber-400 text-amber-400" aria-hidden="true" />
                <span>{t.profileFavoritesTitle}</span>
              </h2>
              <span className="font-mono text-xs text-zinc-400">{t.profileFavoritesSubtitle}</span>
            </div>

            {isOwnProfile && !editingFavorites && (
              <Button
                variant="secondary"
                size="sm"
                leftIcon={<Pencil className="h-3.5 w-3.5" />}
                onClick={openFavoritesEditor}
              >
                {t.profileEditFavorites}
              </Button>
            )}
          </div>

          {editingFavorites && isOwnProfile ? (
            <div className="space-y-5 rounded-[6px] border border-zinc-800 bg-[#111114] p-5">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-zinc-800/80 pb-3">
                <div>
                  <h3 className="font-display text-base font-bold text-white">
                    {t.profileFavoritesEditorTitle}
                  </h3>
                  <p className="font-mono text-xs text-zinc-400">
                    {formatMessage(t.favoritesCounter, { count: draftFavorites.length })}
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  <Button
                    variant="secondary"
                    size="sm"
                    disabled={savingFavorites}
                    onClick={() => setEditingFavorites(false)}
                  >
                    {t.cancel}
                  </Button>
                  <Button
                    variant="primary"
                    size="sm"
                    loading={savingFavorites}
                    loadingText={t.saving}
                    onClick={() => void handleSaveFavorites()}
                  >
                    {t.profileFavoritesSave}
                  </Button>
                </div>
              </div>

              {draftFavorites.length > 0 && (
                <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-5">
                  {draftFavorites.map((fav, idx) => {
                    const shownTitle = formatTitle(fav);
                    return (
                      <div
                        key={fav.id}
                        className="flex flex-col rounded-[4px] border border-zinc-800 bg-[#09090B] p-2"
                      >
                        <div className="relative aspect-[2/3] w-full overflow-hidden rounded-[3px] bg-[#111114]">
                          <CoverImage src={fav.coverImageUrl} title={shownTitle} />
                          <span className="absolute left-1.5 top-1.5 rounded-[2px] bg-[#09090B]/90 px-1.5 py-0.5 font-mono text-[10px] font-bold text-white ring-1 ring-white/15">
                            #{idx + 1}
                          </span>
                        </div>
                        <p className="mt-2 line-clamp-1 text-xs font-semibold text-white" title={shownTitle}>
                          {shownTitle}
                        </p>
                        <div className="mt-2 flex items-center justify-between gap-1">
                          <div className="flex items-center gap-1">
                            <button
                              type="button"
                              aria-label={t.profileFavoritesMoveLeft}
                              disabled={idx === 0}
                              onClick={() => handleMoveDraftFavorite(idx, -1)}
                              className="inline-flex h-7 w-7 items-center justify-center rounded border border-zinc-800 text-zinc-300 hover:border-zinc-600 hover:text-white disabled:cursor-not-allowed disabled:opacity-40"
                            >
                              <ArrowLeft className="h-3.5 w-3.5" />
                            </button>
                            <button
                              type="button"
                              aria-label={t.profileFavoritesMoveRight}
                              disabled={idx === draftFavorites.length - 1}
                              onClick={() => handleMoveDraftFavorite(idx, 1)}
                              className="inline-flex h-7 w-7 items-center justify-center rounded border border-zinc-800 text-zinc-300 hover:border-zinc-600 hover:text-white disabled:cursor-not-allowed disabled:opacity-40"
                            >
                              <ArrowRight className="h-3.5 w-3.5" />
                            </button>
                          </div>
                          <button
                            type="button"
                            aria-label={t.profileFavoritesRemove}
                            onClick={() => handleRemoveDraftFavorite(fav.id)}
                            className="inline-flex h-7 w-7 items-center justify-center rounded border border-zinc-800 text-zinc-400 hover:border-rose-500/60 hover:text-rose-300"
                          >
                            <X className="h-3.5 w-3.5" />
                          </button>
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}

              <div className="space-y-3 border-t border-zinc-800/80 pt-4">
                <div className="max-w-md">
                  <TextInput
                    label={t.profileFavoritesSearchLabel}
                    value={favSearchQuery}
                    onChange={(e) => setFavSearchQuery(e.target.value)}
                    placeholder={t.profileFavoritesSearchPlaceholder}
                    leftIcon={<Search className="h-4 w-4" />}
                    rightSlot={
                      favSearchQuery ? (
                        <button
                          type="button"
                          aria-label={t.clearSearch}
                          onClick={() => setFavSearchQuery('')}
                          className="inline-flex h-7 w-7 items-center justify-center rounded text-zinc-400 hover:bg-zinc-800 hover:text-white"
                        >
                          <X className="h-3.5 w-3.5" />
                        </button>
                      ) : null
                    }
                  />
                </div>

                {trimmedFavSearch ? (
                  searchCandidates.length === 0 ? (
                    <p className="text-xs text-zinc-400">{t.noMatchesYet}</p>
                  ) : (
                    <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
                      {searchCandidates.map((candidate) => (
                        <div
                          key={candidate.id}
                          className="flex items-center justify-between gap-2 rounded-[4px] border border-zinc-800 bg-[#09090B] p-2"
                        >
                          <div className="flex min-w-0 items-center gap-2.5">
                            <div className="h-10 w-7 shrink-0 overflow-hidden rounded-[2px] bg-[#111114]">
                              <CoverImage src={candidate.coverImageUrl} title={formatTitle(candidate)} compact />
                            </div>
                            <span className="truncate text-xs font-medium text-white">
                              {formatTitle(candidate)}
                            </span>
                          </div>
                          <Button
                            variant="secondary"
                            size="sm"
                            disabled={draftFavorites.length >= 5}
                            leftIcon={<Plus className="h-3.5 w-3.5" />}
                            onClick={() => handleAddDraftFavorite(candidate)}
                          >
                            {t.profileFavoritesAdd}
                          </Button>
                        </div>
                      ))}
                    </div>
                  )
                ) : (
                  quickListCandidates.length > 0 && (
                    <div className="space-y-2">
                      <p className="font-mono text-[11px] uppercase tracking-wider text-zinc-400">
                        {t.profileFavoritesFromListHint}
                      </p>
                      <div className="flex flex-wrap gap-2">
                        {quickListCandidates.map((candidate) => (
                          <button
                            key={candidate.id}
                            type="button"
                            disabled={draftFavorites.length >= 5}
                            onClick={() => handleAddDraftFavorite(candidate)}
                            className="inline-flex items-center gap-1.5 rounded-[4px] border border-zinc-800 bg-[#09090B] px-2.5 py-1.5 text-xs text-zinc-200 transition-colors hover:border-[#E11D48] hover:text-white disabled:cursor-not-allowed disabled:opacity-45"
                          >
                            <Plus className="h-3 w-3 text-[#E11D48]" aria-hidden="true" />
                            <span>{formatTitle(candidate)}</span>
                          </button>
                        ))}
                      </div>
                    </div>
                  )
                )}
              </div>
            </div>
          ) : favorites.length === 0 ? (
            <div className="flex flex-wrap items-center justify-between gap-3 rounded-[6px] border border-zinc-800 bg-[#111114] p-4">
              <p className="text-sm text-zinc-400">{t.profileFavoritesEmptyOwn}</p>
              <Button variant="secondary" size="sm" onClick={openFavoritesEditor}>
                {t.profileFavoritesChooseBtn}
              </Button>
            </div>
          ) : (
            <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-5">
              {favorites.slice(0, 5).map((fav, index) => {
                const shownTitle = formatTitle(fav);
                return (
                  <Link
                    key={fav.id}
                    to={`/anime/${fav.id}`}
                    className="group flex flex-col"
                  >
                    <div className="relative aspect-[2/3] w-full overflow-hidden rounded-[4px] bg-[#111114] ring-1 ring-white/10 transition-all group-hover:ring-[#E11D48]">
                      <CoverImage src={fav.coverImageUrl} title={shownTitle} />
                      <span className="absolute left-2 top-2 rounded-[3px] bg-[#09090B]/95 px-2 py-0.5 font-mono text-[11px] font-bold text-white ring-1 ring-white/15">
                        #{index + 1}
                      </span>
                    </div>
                    <p
                      className="mt-2 line-clamp-1 text-xs font-semibold text-zinc-100 transition-colors group-hover:text-[#E11D48]"
                      title={shownTitle}
                    >
                      {shownTitle}
                    </p>
                  </Link>
                );
              })}
            </div>
          )}
        </section>
      )}

      {/* Main Content Area: Private Notice OR Main Switcher (Anime List vs Stats & Activity) */}
      {!canViewProfileContent ? (
        <div className="flex items-center gap-3 rounded-[4px] border border-zinc-800 bg-[#111114] px-4 py-6 text-zinc-300">
          <Lock className="h-4 w-4 shrink-0 text-zinc-400" aria-hidden="true" />
          <p className="text-sm">
            {formatMessage(t.profilePrivateMessage, {
              username: profile.username,
              visibility: visibilityLabel[profile.listVisibility].toLowerCase(),
            })}
          </p>
        </div>
      ) : (
        <section className="space-y-6">
          <Tabs
            label={t.profileMainViewsAria}
            value={mainView}
            options={mainViewTabs}
            onChange={setMainView}
          />

          {mainView === 'STATS' ? (
            <ProfileAnalyticsSection
              stats={profile.stats}
              recentActivity={profile.recentActivity ?? []}
            />
          ) : (
            <div className="space-y-4">
              <Tabs label={t.filterProfileListAria} value={tab} options={filterTabs} onChange={setTab} />

              <div className="space-y-3 border-b border-zinc-800/80 pb-5">
                <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
                  <div className="w-full sm:max-w-sm">
                    <TextInput
                      label={t.listSearchLabel}
                      value={profileQuery}
                      onChange={(e) => setProfileQuery(e.target.value)}
                      placeholder={t.listSearchPlaceholder}
                      leftIcon={<Search className="h-4 w-4" />}
                      rightSlot={
                        profileQuery ? (
                          <button
                            type="button"
                            aria-label={t.clearSearch}
                            onClick={() => setProfileQuery('')}
                            className="inline-flex h-7 w-7 items-center justify-center rounded text-zinc-400 hover:bg-zinc-800 hover:text-white"
                          >
                            <X className="h-3.5 w-3.5" />
                          </button>
                        ) : null
                      }
                    />
                  </div>
                  {hasProfileFilters && (
                    <Button variant="secondary" size="sm" onClick={clearProfileFilters}>
                      {t.clearFilters}
                    </Button>
                  )}
                </div>

                {listGenres.length > 0 && (
                  <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label={t.genreLabel}>
                    <button
                      type="button"
                      aria-pressed={profileGenre === ''}
                      onClick={() => setProfileGenre('')}
                      className={profileChipClass(profileGenre === '')}
                    >
                      {t.allGenresLabel}
                    </button>
                    {listGenres.map((genre) => {
                      const active = profileGenre.toLowerCase() === genre.toLowerCase();
                      return (
                        <button
                          key={genre}
                          type="button"
                          aria-pressed={active}
                          onClick={() => setProfileGenre(genre)}
                          className={profileChipClass(active)}
                        >
                          {formatGenreLabel(genre, lang)}
                        </button>
                      );
                    })}
                  </div>
                )}
              </div>

              {loadingList ? (
                <ListRowSkeleton count={3} />
              ) : visibleEntries.length === 0 ? (
                <div className="space-y-3 py-12 text-center">
                  <p className="text-sm text-zinc-400">
                    {hasProfileFilters ? t.listFilteredEmptyTitle : t.profileCategoryEmpty}
                  </p>
                  {hasProfileFilters && (
                    <Button variant="secondary" size="sm" onClick={clearProfileFilters}>
                      {t.clearFilters}
                    </Button>
                  )}
                </div>
              ) : (
                <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
                  {visibleEntries.map((entry) => {
                    const total = entry.anime.totalEpisodes;
                    const shownTitle = formatTitle(entry.anime);
                    return (
                      <div key={entry.id} className="flex flex-wrap items-center justify-between gap-4 py-3.5">
                        <div className="flex min-w-0 items-center gap-4">
                          <Link
                            to={`/anime/${entry.anime.id}`}
                            className="h-16 w-11 shrink-0 overflow-hidden rounded-[4px] bg-[#111114] ring-1 ring-white/10"
                          >
                            <CoverImage src={entry.anime.coverImageUrl} title={shownTitle} compact />
                          </Link>
                          <div className="min-w-0">
                            <Link
                              to={`/anime/${entry.anime.id}`}
                              className="block truncate text-base font-semibold text-white transition-colors hover:text-[#E11D48]"
                            >
                              {shownTitle}
                            </Link>
                            {entry.notes && (
                              <p className="mt-0.5 line-clamp-1 text-sm text-zinc-300">“{entry.notes}”</p>
                            )}
                          </div>
                        </div>

                        <div className="flex shrink-0 items-center gap-4 font-mono text-xs">
                          <WatchStatusBadge status={entry.status} />
                          <span className="text-zinc-200">
                            {entry.episodesWatched}/{total ?? '∞'}
                          </span>
                          <span className="w-10 text-right font-semibold text-white">
                            {entry.score !== null ? `★ ${entry.score}` : '—'}
                          </span>
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          )}
        </section>
      )}
    </div>
  );
}
