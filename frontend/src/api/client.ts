import { getCurrentUiLang } from '../i18n/I18nContext';
import { ApiError, mockApi } from './mockApi';
import type {
  AnimeDetail,
  AnimeEntryPage,
  AnimeEntryResponse,
  AnimeEpisodeItem,
  AnimeEpisodesOverviewResponse,
  AnimeFormat,
  AnimeSearchPage,
  BlockedUserResponse,
  CatalogFeedResponse,
  CatalogGenresResponse,
  CatalogSuggestResponse,
  CommunityTopResponse,
  CurrentUserProfile,
  DiscordLinkStatusResponse,
  DiscordLinkTokenResponse,
  DiscoveryResponse,
  ExportedMalListFile,
  FavoriteAnimesResponse,
  FriendshipFilter,
  FriendshipPage,
  FriendshipResponse,
  ImportConflictPolicy,
  MalExportFormat,
  MalImportReport,
  NotificationPage,
  NotificationPreferences,
  ProblemDetail,
  ProgressMode,
  PublicUserProfile,
  RecommendationDirection,
  RecommendationPage,
  RecommendationResponse,
  RecommendationStatus,
  SeasonalFeedResponse,
  SequelAlertPage,
  UserDataExport,
  Visibility,
  WatchStatus,
} from './types';

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api/v1';
const MOCK_MODE_KEY = 'amane.mockMode';
const ACCESS_TOKEN_KEY = 'amane.accessToken';

export function isDemoAllowed(): boolean {
  return import.meta.env.VITE_ENABLE_DEMO === 'true';
}

export function isMockMode(): boolean {
  if (!isDemoAllowed()) {
    return false;
  }
  const stored = localStorage.getItem(MOCK_MODE_KEY);
  if (stored !== null) return stored === 'true';
  return import.meta.env.VITE_MOCK_MODE === 'true';
}

export function setMockMode(enabled: boolean): void {
  if (!isDemoAllowed() && enabled) {
    return;
  }
  localStorage.setItem(MOCK_MODE_KEY, enabled ? 'true' : 'false');
}

export function getAccessToken(): string | null {
  return sessionStorage.getItem(ACCESS_TOKEN_KEY);
}

export function setAccessToken(token: string | null): void {
  if (token) sessionStorage.setItem(ACCESS_TOKEN_KEY, token);
  else sessionStorage.removeItem(ACCESS_TOKEN_KEY);
}

async function buildApiError(res: Response): Promise<ApiError> {
  let problem: ProblemDetail | null = null;
  try {
    problem = (await res.json()) as ProblemDetail;
  } catch {
    // non-JSON error
  }
  const retryAfterHeader = res.headers.get('Retry-After');
  const retryAfter = retryAfterHeader ? Number(retryAfterHeader) : undefined;
  return new ApiError(
    res.status,
    problem?.errorCode || 'HTTP_ERROR',
    problem?.detail || `Error HTTP ${res.status}`,
    retryAfter,
  );
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = getAccessToken();
  const headers = new Headers(init.headers);
  if (init.body && !(init.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  if (!headers.has('Accept-Language')) {
    headers.set('Accept-Language', getCurrentUiLang());
  }
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const res = await fetch(`${API_BASE}${path}`, { ...init, headers });
  if (res.status === 204) {
    return undefined as T;
  }

  if (!res.ok) {
    throw await buildApiError(res);
  }

  return (await res.json()) as T;
}

function extractFilenameFromDisposition(header: string | null): string | null {
  if (!header) return null;
  const match = /filename\*?=(?:UTF-8'')?"?([^";]+)"?/i.exec(header);
  if (!match) return null;
  const raw = decodeURIComponent(match[1]).trim();
  return raw.length > 0 ? raw : null;
}

export const api = {
  getMe: () => (isMockMode() ? mockApi.getMe() : request<CurrentUserProfile>('/me')),

  completeOnboarding: (username: string, emailPreferences?: NotificationPreferences) =>
    isMockMode()
      ? mockApi.completeOnboarding(username, emailPreferences)
      : request<CurrentUserProfile>('/me/onboarding', {
          method: 'POST',
          body: JSON.stringify({ username, emailPreferences }),
        }),

  updateMe: (payload: { bio?: string | null; listVisibility?: Visibility; notesVisibility?: Visibility }) =>
    isMockMode()
      ? mockApi.updateMe(payload)
      : request<CurrentUserProfile>('/me', { method: 'PATCH', body: JSON.stringify(payload) }),

  logout: () =>
    isMockMode() ? Promise.resolve() : request<void>('/auth/logout', { method: 'POST' }),

  requestDeletion: (confirmUsername: string) =>
    isMockMode()
      ? mockApi.requestDeletion(confirmUsername)
      : request<{ accountStatus: 'PENDING_DELETION'; scheduledDeletionAt: string }>('/me/deletion-request', {
          method: 'POST',
          body: JSON.stringify({ confirmUsername }),
        }),

  reactivateAccount: () =>
    isMockMode()
      ? mockApi.reactivateAccount()
      : request<CurrentUserProfile>('/me/reactivate', { method: 'POST' }),

  exportUserData: () =>
    isMockMode() ? mockApi.exportUserData() : request<UserDataExport>('/me/export'),

  searchAnimes: (params: { q?: string; format?: AnimeFormat; genre?: string; page?: number; size?: number }) => {
    if (isMockMode()) return mockApi.searchAnimes(params);
    const qs = new URLSearchParams();
    if (params.q) qs.set('q', params.q);
    if (params.format) qs.set('format', params.format);
    if (params.genre) qs.set('genre', params.genre);
    if (params.page !== undefined) qs.set('page', String(params.page));
    if (params.size !== undefined) qs.set('size', String(params.size));
    return request<AnimeSearchPage>(`/animes?${qs.toString()}`);
  },

  suggestAnimes: (params: { q: string; format?: AnimeFormat; genre?: string; limit?: number }) => {
    if (isMockMode()) return mockApi.suggestAnimes(params);
    const qs = new URLSearchParams({ q: params.q });
    if (params.format) qs.set('format', params.format);
    if (params.genre) qs.set('genre', params.genre);
    if (params.limit !== undefined) qs.set('limit', String(params.limit));
    return request<CatalogSuggestResponse>(`/catalog/suggest?${qs.toString()}`);
  },

  getCatalogGenres: () =>
    isMockMode() ? mockApi.getCatalogGenres() : request<CatalogGenresResponse>('/catalog/genres'),

  getAnimeById: (animeId: string) =>
    isMockMode() ? mockApi.getAnimeById(animeId) : request<AnimeDetail>(`/animes/${animeId}`),

  getAnimeEpisodes: (animeId: string, page = 0, size = 25) =>
    isMockMode()
      ? mockApi.getAnimeEpisodes(animeId, page, size)
      : request<AnimeEpisodesOverviewResponse>(
          `/animes/${encodeURIComponent(animeId)}/episodes?page=${page}&size=${size}`,
        ),

  rateAnimeEpisode: (animeId: string, episodeNumber: number, score: number) =>
    isMockMode()
      ? mockApi.rateAnimeEpisode(animeId, episodeNumber, score)
      : request<AnimeEpisodeItem>(
          `/animes/${encodeURIComponent(animeId)}/episodes/${episodeNumber}/rating`,
          { method: 'PUT', body: JSON.stringify({ score }) },
        ),

  deleteAnimeEpisodeRating: (animeId: string, episodeNumber: number) =>
    isMockMode()
      ? mockApi.deleteAnimeEpisodeRating(animeId, episodeNumber)
      : request<AnimeEpisodeItem>(
          `/animes/${encodeURIComponent(animeId)}/episodes/${episodeNumber}/rating`,
          { method: 'DELETE' },
        ),

  getMyFavoriteAnimes: () =>
    isMockMode()
      ? mockApi.getMyFavoriteAnimes()
      : request<FavoriteAnimesResponse>('/me/favorites'),

  updateMyFavoriteAnimes: (animeIds: string[]) =>
    isMockMode()
      ? mockApi.updateMyFavoriteAnimes(animeIds)
      : request<FavoriteAnimesResponse>('/me/favorites', {
          method: 'PUT',
          body: JSON.stringify({ animeIds }),
        }),

  getTrending: () =>
    isMockMode() ? mockApi.getTrending() : request<CatalogFeedResponse>('/catalog/trending'),

  getSeasonal: (sort: 'POPULARITY' | 'SCORE' = 'POPULARITY') =>
    isMockMode() ? mockApi.getSeasonal(sort) : request<SeasonalFeedResponse>(`/catalog/seasonal?sort=${sort}`),

  getCommunityTop: (format?: AnimeFormat, limit = 20) => {
    if (isMockMode()) return mockApi.getCommunityTop(format);
    const qs = new URLSearchParams({ limit: String(limit) });
    if (format) qs.set('format', format);
    return request<CommunityTopResponse>(`/catalog/top?${qs.toString()}`);
  },

  getMyList: (status?: WatchStatus, filters?: { genre?: string; q?: string }) => {
    if (isMockMode()) return mockApi.getMyList(status, filters);
    const qs = new URLSearchParams();
    if (status) qs.set('status', status);
    if (filters?.genre) qs.set('genre', filters.genre);
    if (filters?.q) qs.set('q', filters.q);
    qs.set('size', '50');
    return request<AnimeEntryPage>(`/me/list?${qs.toString()}`);
  },

  addAnime: (animeId: string, status: WatchStatus, score: number | null = null, notes: string | null = null) =>
    isMockMode()
      ? mockApi.addAnime(animeId, status, score, notes)
      : request<AnimeEntryResponse>('/me/list', {
          method: 'POST',
          body: JSON.stringify({ animeId, status, score, notes }),
        }),

  updateEntry: (animeId: string, payload: { status?: WatchStatus; score?: number | null; notes?: string | null }) =>
    isMockMode()
      ? mockApi.updateEntry(animeId, payload)
      : request<AnimeEntryResponse>(`/me/list/${animeId}`, { method: 'PATCH', body: JSON.stringify(payload) }),

  updateProgress: (animeId: string, mode: ProgressMode, episodesWatched?: number) =>
    isMockMode()
      ? mockApi.updateProgress(animeId, mode, episodesWatched)
      : request<AnimeEntryResponse>(`/me/list/${animeId}/progress`, {
          method: 'PATCH',
          body: JSON.stringify({ mode, episodesWatched }),
        }),

  startRewatch: (animeId: string) =>
    isMockMode()
      ? mockApi.startRewatch(animeId)
      : request<AnimeEntryResponse>(`/me/list/${animeId}/rewatch`, { method: 'POST' }),

  cancelRewatch: (animeId: string) =>
    isMockMode()
      ? mockApi.cancelRewatch(animeId)
      : request<AnimeEntryResponse>(`/me/list/${animeId}/rewatch`, { method: 'DELETE' }),

  deleteEntry: (animeId: string) =>
    isMockMode()
      ? mockApi.deleteEntry(animeId)
      : request<void>(`/me/list/${animeId}`, { method: 'DELETE' }),

  getUserProfile: (username: string) =>
    isMockMode()
      ? mockApi.getUserProfile(username)
      : request<PublicUserProfile>(`/users/${encodeURIComponent(username)}`),

  getUserList: (username: string, status?: WatchStatus, filters?: { genre?: string; q?: string }) => {
    if (isMockMode()) return mockApi.getUserList(username, status, filters);
    const qs = new URLSearchParams();
    if (status) qs.set('status', status);
    if (filters?.genre) qs.set('genre', filters.genre);
    if (filters?.q) qs.set('q', filters.q);
    qs.set('size', '50');
    return request<AnimeEntryPage>(`/users/${encodeURIComponent(username)}/list?${qs.toString()}`);
  },

  getFriendships: (filter: FriendshipFilter) =>
    isMockMode()
      ? mockApi.getFriendships(filter)
      : request<FriendshipPage>(`/friendships?status=${filter}&size=50`),

  sendFriendRequest: (targetUsername: string) =>
    isMockMode()
      ? mockApi.sendFriendRequest(targetUsername)
      : request<FriendshipResponse>('/friendships', {
          method: 'POST',
          body: JSON.stringify({ targetUsername }),
        }),

  acceptFriendship: (id: string) =>
    isMockMode()
      ? mockApi.acceptFriendship(id)
      : request<FriendshipResponse>(`/friendships/${id}/accept`, { method: 'POST' }),

  rejectFriendship: (id: string) =>
    isMockMode()
      ? mockApi.rejectFriendship(id)
      : request<void>(`/friendships/${id}/reject`, { method: 'POST' }),

  dissolveFriendship: (id: string) =>
    isMockMode()
      ? mockApi.dissolveFriendship(id)
      : request<void>(`/friendships/${id}`, { method: 'DELETE' }),

  listBlocks: () => (isMockMode() ? mockApi.listBlocks() : request<BlockedUserResponse[]>('/blocks')),

  blockUser: (targetUsername: string) =>
    isMockMode()
      ? mockApi.blockUser(targetUsername)
      : request<void>('/blocks', { method: 'POST', body: JSON.stringify({ targetUsername }) }),

  unblockUser: (blockedUserId: string) =>
    isMockMode()
      ? mockApi.unblockUser(blockedUserId)
      : request<void>(`/blocks/${blockedUserId}`, { method: 'DELETE' }),

  getRecommendations: (direction: RecommendationDirection, status?: RecommendationStatus) => {
    if (isMockMode()) return mockApi.getRecommendations(direction, status);
    const qs = new URLSearchParams({ direction, size: '50' });
    if (status) qs.set('status', status);
    return request<RecommendationPage>(`/recommendations?${qs.toString()}`);
  },

  sendRecommendation: (recipientUsername: string, animeId: string, reason: string, confirmIfDropped = false) =>
    isMockMode()
      ? mockApi.sendRecommendation(recipientUsername, animeId, reason)
      : request<RecommendationResponse>('/recommendations', {
          method: 'POST',
          body: JSON.stringify({ recipientUsername, animeId, reason, confirmIfDropped }),
        }),

  acceptRecommendation: (id: string, targetStatus: 'PLANNING' | 'WATCHING' = 'PLANNING') =>
    isMockMode()
      ? mockApi.acceptRecommendation(id, targetStatus)
      : request<RecommendationResponse>(`/recommendations/${id}/accept`, {
          method: 'POST',
          body: JSON.stringify({ targetStatus }),
        }),

  dismissRecommendation: (id: string) =>
    isMockMode()
      ? mockApi.dismissRecommendation(id)
      : request<void>(`/recommendations/${id}/dismiss`, { method: 'POST' }),

  getDiscovery: (limit = 15) =>
    isMockMode()
      ? mockApi.getDiscovery(getCurrentUiLang())
      : request<DiscoveryResponse>(`/me/discovery?limit=${limit}`),

  getSequelAlerts: () =>
    isMockMode() ? mockApi.getSequelAlerts() : request<SequelAlertPage>('/me/news/sequels?size=50'),

  getNotifications: (unreadOnly = false) =>
    isMockMode()
      ? mockApi.getNotifications(unreadOnly)
      : request<NotificationPage>(`/me/notifications?unreadOnly=${unreadOnly}&size=50`),

  markNotificationRead: (id: string) =>
    isMockMode()
      ? mockApi.markNotificationRead(id)
      : request<void>(`/me/notifications/${id}/read`, { method: 'PATCH' }),

  getNotificationPreferences: () =>
    isMockMode()
      ? mockApi.getNotificationPreferences()
      : request<NotificationPreferences>('/me/notification-preferences'),

  updateNotificationPreferences: (prefs: NotificationPreferences) =>
    isMockMode()
      ? mockApi.updateNotificationPreferences(prefs)
      : request<NotificationPreferences>('/me/notification-preferences', {
          method: 'PUT',
          body: JSON.stringify(prefs),
        }),

  getDiscordLinkStatus: () =>
    isMockMode()
      ? mockApi.getDiscordLinkStatus()
      : request<DiscordLinkStatusResponse>('/me/discord-link'),

  generateDiscordLinkToken: () =>
    isMockMode()
      ? mockApi.generateDiscordLinkToken()
      : request<DiscordLinkTokenResponse>('/me/discord-link/token', { method: 'POST' }),

  unlinkDiscordAccount: () =>
    isMockMode()
      ? mockApi.unlinkDiscordAccount()
      : request<void>('/me/discord-link', { method: 'DELETE' }),

  importMalAnimeList: (file: File | Blob, onConflict: ImportConflictPolicy = 'SKIP') => {
    if (isMockMode()) return mockApi.importMalAnimeList(file, onConflict);
    const formData = new FormData();
    formData.append('file', file);
    formData.append('onConflict', onConflict);
    return request<MalImportReport>('/me/list/import/mal', { method: 'POST', body: formData });
  },

  exportMyAnimeList: async (format: MalExportFormat = 'mal-xml'): Promise<ExportedMalListFile> => {
    if (isMockMode()) return mockApi.exportMyAnimeList(format);
    const headers = new Headers();
    headers.set('Accept-Language', getCurrentUiLang());
    const token = getAccessToken();
    if (token) headers.set('Authorization', `Bearer ${token}`);
    const res = await fetch(`${API_BASE}/me/list/export?format=${encodeURIComponent(format)}`, { headers });
    if (!res.ok) {
      throw await buildApiError(res);
    }
    const content = await res.text();
    const fallbackFilename = format === 'mal-xml' ? 'amane-animelist.xml' : 'amane-animelist.json';
    const fallbackContentType = format === 'mal-xml' ? 'application/xml' : 'application/json';
    const filename = extractFilenameFromDisposition(res.headers.get('Content-Disposition')) ?? fallbackFilename;
    const contentType = res.headers.get('Content-Type') || fallbackContentType;
    return { filename, contentType, content };
  },
};
