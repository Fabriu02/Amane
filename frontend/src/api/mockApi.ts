/**
 * Stateful in-memory Mockup API implementing Amane's full OpenAPI v1 contract and RN-001..043 rules
 * so the user can test every flow interactively without needing external services running.
 */
import type {
  AnimeDetail,
  AnimeEntryPage,
  AnimeEntryResponse,
  AnimeFormat,
  AnimeSearchPage,
  BlockedUserResponse,
  CatalogFeedResponse,
  CatalogGenresResponse,
  CatalogSuggestResponse,
  CommunityTopResponse,
  CurrentUserProfile,
  DiscoveryResponse,
  FriendshipFilter,
  FriendshipPage,
  FriendshipResponse,
  NotificationItem,
  NotificationPage,
  NotificationPreferences,
  ProgressMode,
  PublicUserProfile,
  RecommendationDirection,
  RecommendationPage,
  RecommendationResponse,
  RecommendationStatus,
  SeasonalFeedResponse,
  SequelAlertPage,
  UserDataExport,
  UserTrackerStats,
  Visibility,
  WatchStatus,
} from './types';
import { CANONICAL_GENRES, normalizeSearchText, scoreFlexibleAnimeMatch } from '../utils/animeSearch';

export class ApiError extends Error {
  status: number;
  errorCode: string;
  retryAfter?: number;

  constructor(status: number, errorCode: string, message: string, retryAfter?: number) {
    super(message);
    this.status = status;
    this.errorCode = errorCode;
    this.retryAfter = retryAfter;
  }
}

const nowIso = () => new Date().toISOString();

const MOCK_ANIMES: AnimeDetail[] = [
  {
    id: '01940000-0000-7000-8000-000000000001',
    canonicalTitle: 'Sousou no Frieren',
    englishTitle: "Frieren: Beyond Journey's End",
    format: 'TV',
    totalEpisodes: 28,
    durationMinutes: 24,
    airingStatus: 'FINISHED',
    season: 'FALL',
    seasonYear: 2023,
    startDate: '2023-09-29',
    coverImageUrl: 'https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx154587-qQTzQnEJJ3oB.jpg',
    globalScore: 9.1,
    amaneScore: 9.35,
    amaneScoreCount: 38,
    genres: ['Adventure', 'Drama', 'Fantasy'],
    studios: ['Madhouse'],
    externalIds: { anilistId: '154587', malId: '52991' },
    rewatchMetric: { rewatchIndex: 28.4, completedCount: 42, confidenceLabel: 'REPRESENTATIVE_SAMPLE' },
    amaneMetric: { amaneScore: 9.35, voteCount: 38, confidenceLabel: 'REPRESENTATIVE_SAMPLE' },
    sequels: [
      {
        id: '01940000-0000-7000-8000-000000000008',
        canonicalTitle: 'Sousou no Frieren 2nd Season',
        format: 'TV',
        totalEpisodes: null,
        durationMinutes: 24,
        airingStatus: 'NOT_YET_AIRED',
        season: 'WINTER',
        seasonYear: 2026,
        coverImageUrl: 'https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx182255-butzrqd4I0aC.jpg',
        globalScore: null,
        genres: ['Adventure', 'Drama', 'Fantasy'],
      },
    ],
  },
  {
    id: '01940000-0000-7000-8000-000000000002',
    canonicalTitle: 'Steins;Gate',
    englishTitle: 'Steins;Gate',
    format: 'TV',
    totalEpisodes: 24,
    durationMinutes: 24,
    airingStatus: 'FINISHED',
    season: 'SPRING',
    seasonYear: 2011,
    startDate: '2011-04-06',
    coverImageUrl: 'https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx9253-tIUXF2gfU8Sg.jpg',
    globalScore: 9.0,
    amaneScore: 9.2,
    amaneScoreCount: 29,
    genres: ['Sci-Fi', 'Thriller', 'Drama'],
    studios: ['White Fox'],
    externalIds: { anilistId: '9253', malId: '9253' },
    rewatchMetric: { rewatchIndex: 41.2, completedCount: 31, confidenceLabel: 'REPRESENTATIVE_SAMPLE' },
    amaneMetric: { amaneScore: 9.2, voteCount: 29, confidenceLabel: 'REPRESENTATIVE_SAMPLE' },
    sequels: [],
  },
  {
    id: '01940000-0000-7000-8000-000000000003',
    canonicalTitle: 'One Piece',
    format: 'TV',
    totalEpisodes: null,
    durationMinutes: 24,
    airingStatus: 'AIRING',
    season: 'FALL',
    seasonYear: 1999,
    startDate: '1999-10-20',
    coverImageUrl: 'https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx21-ELSYx3yMPcKM.jpg',
    globalScore: 8.8,
    genres: ['Action', 'Adventure', 'Fantasy'],
    studios: ['Toei Animation'],
    externalIds: { anilistId: '21', malId: '21' },
    rewatchMetric: { rewatchIndex: null, completedCount: 0, confidenceLabel: null },
    sequels: [],
  },
  {
    id: '01940000-0000-7000-8000-000000000004',
    canonicalTitle: 'Kimetsu no Yaiba: Mugen Ressha-hen',
    englishTitle: 'Demon Slayer: Mugen Train',
    format: 'MOVIE',
    totalEpisodes: 1,
    durationMinutes: 117,
    airingStatus: 'FINISHED',
    season: 'FALL',
    seasonYear: 2020,
    startDate: '2020-10-16',
    coverImageUrl: 'https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx112151-1qlQwPB1RrJe.png',
    globalScore: 8.5,
    amaneScore: 8.45,
    amaneScoreCount: 7,
    genres: ['Action', 'Fantasy', 'Drama'],
    studios: ['ufotable'],
    externalIds: { anilistId: '112151', malId: '40456' },
    rewatchMetric: { rewatchIndex: 19.6, completedCount: 11, confidenceLabel: 'IN_CALIBRATION' },
    amaneMetric: { amaneScore: 8.45, voteCount: 7, confidenceLabel: 'IN_CALIBRATION' },
    sequels: [],
  },
  {
    id: '01940000-0000-7000-8000-000000000005',
    canonicalTitle: 'Ergo Proxy',
    format: 'TV',
    totalEpisodes: 23,
    durationMinutes: 25,
    airingStatus: 'FINISHED',
    season: 'WINTER',
    seasonYear: 2006,
    startDate: '2006-02-25',
    coverImageUrl: 'https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx790-YTUCvBKX8ZWK.jpg',
    globalScore: 7.9,
    genres: ['Sci-Fi', 'Thriller', 'Mystery'],
    studios: ['Manglobe'],
    externalIds: { anilistId: '790', malId: '790' },
    rewatchMetric: { rewatchIndex: 22.1, completedCount: 9, confidenceLabel: 'IN_CALIBRATION' },
    sequels: [],
  },
  {
    id: '01940000-0000-7000-8000-000000000006',
    canonicalTitle: 'Dandadan',
    format: 'TV',
    totalEpisodes: 12,
    durationMinutes: 24,
    airingStatus: 'FINISHED',
    season: 'FALL',
    seasonYear: 2024,
    startDate: '2024-10-04',
    coverImageUrl: 'https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx171018-60q1B6GK2Ghb.jpg',
    globalScore: 8.6,
    genres: ['Action', 'Comedy', 'Sci-Fi'],
    studios: ['Science SARU'],
    externalIds: { anilistId: '171018', malId: '57334' },
    rewatchMetric: { rewatchIndex: 24.0, completedCount: 19, confidenceLabel: 'REPRESENTATIVE_SAMPLE' },
    sequels: [],
  },
  {
    id: '01940000-0000-7000-8000-000000000007',
    canonicalTitle: 'Cyberpunk: Edgerunners',
    format: 'ONA',
    totalEpisodes: 10,
    durationMinutes: 25,
    airingStatus: 'FINISHED',
    season: 'FALL',
    seasonYear: 2022,
    startDate: '2022-09-13',
    coverImageUrl: 'https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx120377-ayZPoxiWt4Li.jpg',
    globalScore: 8.6,
    genres: ['Action', 'Sci-Fi', 'Drama'],
    studios: ['Studio Trigger'],
    externalIds: { anilistId: '120377', malId: '42310' },
    rewatchMetric: { rewatchIndex: 33.8, completedCount: 25, confidenceLabel: 'REPRESENTATIVE_SAMPLE' },
    sequels: [],
  },
  {
    id: '01940000-0000-7000-8000-000000000008',
    canonicalTitle: 'Sousou no Frieren 2nd Season',
    format: 'TV',
    totalEpisodes: null,
    durationMinutes: 24,
    airingStatus: 'NOT_YET_AIRED',
    season: 'WINTER',
    seasonYear: 2026,
    startDate: null,
    coverImageUrl: 'https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx182255-butzrqd4I0aC.jpg',
    globalScore: null,
    genres: ['Adventure', 'Drama', 'Fantasy'],
    studios: ['Madhouse'],
    externalIds: { anilistId: '182255', malId: '59978' },
    rewatchMetric: { rewatchIndex: null, completedCount: 0, confidenceLabel: null },
    sequels: [],
  },
];

let mockProfile: CurrentUserProfile = {
  id: '01940000-0000-7000-8000-aaaaaaaaaaaa',
  username: 'Sakura01',
  email: 'sakura@amane.dev',
  accountStatus: 'ACTIVE',
  bio: 'Amante del Sci-Fi, fantasía melancólica y buenos openings.',
  listVisibility: 'PUBLIC',
  notesVisibility: 'PRIVATE',
  createdAt: '2026-10-01T14:00:00Z',
  lastLoginAt: nowIso(),
  scheduledDeletionAt: null,
};

let mockPrefs: NotificationPreferences = {
  emailRecommendations: false,
  emailFriendRequests: false,
  emailSequels: false,
};

let mockCatalogDegraded = false;

let mockEntries: AnimeEntryResponse[] = [
  {
    id: 'entry-1',
    anime: MOCK_ANIMES[0],
    status: 'COMPLETED',
    episodesWatched: 28,
    rewatchCount: 1,
    rewatchActive: false,
    score: 10,
    notes: 'Obra maestra absoluta. La banda sonora de Evan Call es increíble.',
    updatedAt: '2026-12-20T18:30:00Z',
  },
  {
    id: 'entry-2',
    anime: MOCK_ANIMES[1],
    status: 'COMPLETED',
    episodesWatched: 24,
    rewatchCount: 2,
    rewatchActive: false,
    score: 10,
    notes: 'El Psy Kongroo.',
    updatedAt: '2026-12-18T21:00:00Z',
  },
  {
    id: 'entry-3',
    anime: MOCK_ANIMES[2],
    status: 'WATCHING',
    episodesWatched: 1122,
    rewatchCount: 0,
    rewatchActive: false,
    score: 9,
    notes: 'Arco de Egghead increíble.',
    updatedAt: '2026-12-26T15:00:00Z',
  },
  {
    id: 'entry-4',
    anime: MOCK_ANIMES[6],
    status: 'COMPLETED',
    episodesWatched: 10,
    rewatchCount: 0,
    rewatchActive: false,
    score: 9,
    notes: 'No volveré a escuchar I Really Want to Stay at Your House igual.',
    updatedAt: '2026-12-12T10:00:00Z',
  },
];

let mockFriendships: Array<FriendshipResponse & { direction?: 'INCOMING' | 'OUTGOING' }> = [
  {
    id: 'fr-1',
    friendUserId: '01940000-0000-7000-8000-bbbbbbbbbbbb',
    friendUsername: 'Ren01',
    status: 'ACCEPTED',
    createdAt: '2026-11-15T12:00:00Z',
  },
  {
    id: 'fr-2',
    friendUserId: '01940000-0000-7000-8000-cccccccccccc',
    friendUsername: 'Kaito99',
    status: 'PENDING',
    direction: 'INCOMING',
    createdAt: '2026-12-25T19:00:00Z',
  },
];

let mockBlocks: BlockedUserResponse[] = [];

const MOCK_OTHER_USERS: Array<{
  username: string;
  bio: string | null;
  listVisibility: Visibility;
  notesVisibility: Visibility;
  createdAt: string;
  entries: AnimeEntryResponse[];
}> = [
  {
    username: 'Ren01',
    bio: 'Fanático del Sci-Fi psicológico, cyberpunk y thrillers de viajes en el tiempo.',
    listVisibility: 'PUBLIC',
    notesVisibility: 'FRIENDS_ONLY',
    createdAt: '2026-10-12T10:00:00Z',
    entries: [
      {
        id: 'ren-entry-1',
        anime: MOCK_ANIMES[4],
        status: 'COMPLETED',
        episodesWatched: 23,
        rewatchCount: 2,
        rewatchActive: false,
        score: 10,
        notes: 'Atmósfera cyberpunk filosófica inigualable.',
        updatedAt: '2026-12-22T20:00:00Z',
      },
      {
        id: 'ren-entry-2',
        anime: MOCK_ANIMES[1],
        status: 'COMPLETED',
        episodesWatched: 24,
        rewatchCount: 3,
        rewatchActive: false,
        score: 10,
        notes: 'Cada rewatch revela detalles nuevos desde el episodio 1.',
        updatedAt: '2026-12-15T19:00:00Z',
      },
      {
        id: 'ren-entry-3',
        anime: MOCK_ANIMES[5],
        status: 'WATCHING',
        episodesWatched: 8,
        rewatchCount: 0,
        rewatchActive: false,
        score: 9,
        notes: 'Science SARU en su mejor momento.',
        updatedAt: '2026-12-26T17:00:00Z',
      },
    ],
  },
  {
    username: 'Kaito99',
    bio: 'Coleccionista de clásicos de acción y películas de animación.',
    listVisibility: 'FRIENDS_ONLY',
    notesVisibility: 'PRIVATE',
    createdAt: '2026-11-20T16:00:00Z',
    entries: [
      {
        id: 'kaito-entry-1',
        anime: MOCK_ANIMES[6],
        status: 'COMPLETED',
        episodesWatched: 10,
        rewatchCount: 1,
        rewatchActive: false,
        score: 9,
        notes: 'Nota privada de Kaito.',
        updatedAt: '2026-12-19T21:00:00Z',
      },
      {
        id: 'kaito-entry-2',
        anime: MOCK_ANIMES[2],
        status: 'WATCHING',
        episodesWatched: 1095,
        rewatchCount: 0,
        rewatchActive: false,
        score: 9,
        notes: null,
        updatedAt: '2026-12-24T12:00:00Z',
      },
    ],
  },
];

function emptyMockStats(): UserTrackerStats {
  return {
    totalEntries: 0,
    watchingCount: 0,
    completedCount: 0,
    planningCount: 0,
    totalEpisodesWatched: 0,
    totalRewatches: 0,
    meanScore: null,
  };
}

function computeMockStats(entries: AnimeEntryResponse[]): UserTrackerStats {
  let watchingCount = 0;
  let completedCount = 0;
  let planningCount = 0;
  let totalEpisodesWatched = 0;
  let totalRewatches = 0;
  let scoreSum = 0;
  let scoredCount = 0;

  for (const entry of entries) {
    if (entry.status === 'WATCHING') watchingCount++;
    else if (entry.status === 'COMPLETED') completedCount++;
    else if (entry.status === 'PLANNING') planningCount++;
    totalEpisodesWatched += entry.episodesWatched;
    totalRewatches += entry.rewatchCount;
    if (entry.score !== null) {
      scoreSum += entry.score;
      scoredCount++;
    }
  }

  return {
    totalEntries: entries.length,
    watchingCount,
    completedCount,
    planningCount,
    totalEpisodesWatched,
    totalRewatches,
    meanScore: scoredCount === 0 ? null : Number((scoreSum / scoredCount).toFixed(2)),
  };
}

let mockRecommendations: RecommendationResponse[] = [
  {
    id: 'rec-1',
    senderUsername: 'Ren01',
    recipientUsername: 'Sakura01',
    anime: MOCK_ANIMES[4],
    reason: 'Si amaste Steins;Gate por el suspenso psicológico y Sci-Fi oscuro, Ergo Proxy te va a atrapar desde el cap 1.',
    status: 'PENDING',
    sentAt: '2026-12-26T18:00:00Z',
  },
  {
    id: 'rec-2',
    senderUsername: 'Ren01',
    recipientUsername: 'Sakura01',
    anime: MOCK_ANIMES[3],
    reason: 'Película imperdible con animación nivel ufotable, se ve de una sentada.',
    status: 'PENDING',
    sentAt: '2026-12-26T20:30:00Z',
  },
];

let mockNotifications: NotificationItem[] = [
  {
    id: 'notif-1',
    type: 'RECOMMENDATION_RECEIVED',
    title: 'Nueva recomendación de anime',
    message: 'Ren01 te recomendó Ergo Proxy',
    actionUrl: '/inbox',
    read: false,
    createdAt: '2026-12-26T18:00:00Z',
  },
  {
    id: 'notif-2',
    type: 'FRIEND_REQUEST_RECEIVED',
    title: 'Nueva solicitud de amistad',
    message: 'Kaito99 quiere agregarte como amigo en Amane.',
    actionUrl: '/friends',
    read: false,
    createdAt: '2026-12-25T19:00:00Z',
  },
  {
    id: 'notif-3',
    type: 'SEQUEL_AIRING_ALERT',
    title: 'Nueva secuela anunciada',
    message: 'Sousou no Frieren 2nd Season (continuación de Sousou no Frieren) confirmada.',
    actionUrl: '/news',
    read: true,
    createdAt: '2026-12-22T11:00:00Z',
  },
];

export const mockStateControls = {
  setAccountStatus(status: CurrentUserProfile['accountStatus']) {
    mockProfile = {
      ...mockProfile,
      accountStatus: status,
      username: status === 'PENDING_ONBOARDING' ? null : mockProfile.username || 'Sakura01',
      scheduledDeletionAt:
        status === 'PENDING_DELETION'
          ? new Date(Date.now() + 30 * 24 * 3600 * 1000).toISOString()
          : null,
    };
  },
  setCatalogDegraded(degraded: boolean) {
    mockCatalogDegraded = degraded;
  },
  getCatalogDegraded() {
    return mockCatalogDegraded;
  },
};

function applyEntryFilters(
  entries: AnimeEntryResponse[],
  filters?: { genre?: string; q?: string },
): AnimeEntryResponse[] {
  let list = [...entries];
  const genreFilter = filters?.genre?.trim().toLowerCase();
  if (genreFilter) {
    list = list.filter((entry) =>
      (entry.anime.genres ?? []).some((genre) => genre.toLowerCase() === genreFilter),
    );
  }
  const query = filters?.q?.trim();
  if (query) {
    list = list.filter((entry) => scoreFlexibleAnimeMatch(entry.anime, query) > 0);
  }
  return list;
}

export const mockApi = {
  async getMe(): Promise<CurrentUserProfile> {
    return { ...mockProfile };
  },

  async completeOnboarding(username: string, emailPreferences?: NotificationPreferences): Promise<CurrentUserProfile> {
    if (!/^[a-zA-Z0-9]{3,20}$/.test(username)) {
      throw new ApiError(400, 'VALIDATION_ERROR', 'El username debe tener entre 3 y 20 caracteres alfanuméricos.');
    }
    if (username.toLowerCase() === 'ren01') {
      throw new ApiError(409, 'USERNAME_ALREADY_TAKEN', `El username '${username}' ya está en uso.`);
    }
    mockProfile = { ...mockProfile, username, accountStatus: 'ACTIVE' };
    if (emailPreferences) {
      mockPrefs = { ...emailPreferences };
    }
    return { ...mockProfile };
  },

  async updateMe(payload: { bio?: string | null; listVisibility?: Visibility; notesVisibility?: Visibility }): Promise<CurrentUserProfile> {
    mockProfile = {
      ...mockProfile,
      bio: payload.bio !== undefined ? payload.bio : mockProfile.bio,
      listVisibility: payload.listVisibility ?? mockProfile.listVisibility,
      notesVisibility: payload.notesVisibility ?? mockProfile.notesVisibility,
    };
    return { ...mockProfile };
  },

  async requestDeletion(confirmUsername: string): Promise<{ accountStatus: 'PENDING_DELETION'; scheduledDeletionAt: string }> {
    if (confirmUsername !== mockProfile.username) {
      throw new ApiError(422, 'USERNAME_CONFIRMATION_MISMATCH', 'El username ingresado no coincide exactamente con tu cuenta.');
    }
    const scheduledDeletionAt = new Date(Date.now() + 30 * 24 * 3600 * 1000).toISOString();
    mockProfile = { ...mockProfile, accountStatus: 'PENDING_DELETION', scheduledDeletionAt };
    return { accountStatus: 'PENDING_DELETION', scheduledDeletionAt };
  },

  async reactivateAccount(): Promise<CurrentUserProfile> {
    mockProfile = { ...mockProfile, accountStatus: 'ACTIVE', scheduledDeletionAt: null };
    return { ...mockProfile };
  },

  async exportUserData(): Promise<UserDataExport> {
    return {
      exportedAt: nowIso(),
      profile: { ...mockProfile },
      notificationPreferences: { ...mockPrefs },
      list: mockEntries.map((e) => {
        const detail = MOCK_ANIMES.find((a) => a.id === e.anime.id);
        return {
          animeId: e.anime.id,
          canonicalTitle: e.anime.canonicalTitle,
          externalIds: detail?.externalIds ?? { anilistId: null, malId: null },
          status: e.status,
          episodesWatched: e.episodesWatched,
          rewatchCount: e.rewatchCount,
          score: e.score,
          notes: e.notes,
          updatedAt: e.updatedAt,
        };
      }),
    };
  },

  async searchAnimes(params: { q?: string; format?: AnimeFormat; genre?: string }): Promise<AnimeSearchPage> {
    let list = [...MOCK_ANIMES];
    if (params.genre && params.genre.trim().length > 0) {
      const targetGenre = params.genre.trim().toLowerCase();
      list = list.filter((a) => a.genres.some((g) => g.toLowerCase() === targetGenre));
    }
    if (params.format) {
      list = list.filter((a) => a.format === params.format);
    }
    if (params.q && params.q.trim().length > 0) {
      const trimmed = params.q.trim();
      const normalizedStudio = normalizeSearchText(trimmed);
      list = list
        .map((anime) => {
          let score = scoreFlexibleAnimeMatch(anime, trimmed);
          if (
            score === 0 &&
            normalizedStudio &&
            anime.studios.some((studio) => normalizeSearchText(studio).includes(normalizedStudio))
          ) {
            score = 40;
          }
          return { anime, score };
        })
        .filter((scored) => scored.score > 0)
        .sort((a, b) => b.score - a.score)
        .map((scored) => scored.anime);
    }
    return {
      content: list,
      page: 0,
      size: 20,
      totalElements: list.length,
      totalPages: list.length === 0 ? 0 : 1,
      catalogDegraded: mockCatalogDegraded,
    };
  },

  async suggestAnimes(params: {
    q: string;
    format?: AnimeFormat;
    genre?: string;
    limit?: number;
  }): Promise<CatalogSuggestResponse> {
    const trimmed = params.q.trim();
    if (!trimmed) return { items: [] };
    let list = [...MOCK_ANIMES];
    if (params.format) {
      list = list.filter((a) => a.format === params.format);
    }
    if (params.genre && params.genre.trim().length > 0) {
      const targetGenre = params.genre.trim().toLowerCase();
      list = list.filter((a) => a.genres.some((g) => g.toLowerCase() === targetGenre));
    }
    const items = list
      .map((anime) => ({ anime, score: scoreFlexibleAnimeMatch(anime, trimmed) }))
      .filter((scored) => scored.score > 0)
      .sort((a, b) => b.score - a.score)
      .slice(0, params.limit ?? 8)
      .map((scored) => scored.anime);
    return { items };
  },

  async getCatalogGenres(): Promise<CatalogGenresResponse> {
    const genres = new Set<string>(CANONICAL_GENRES);
    for (const anime of MOCK_ANIMES) {
      for (const genre of anime.genres) genres.add(genre);
    }
    return { items: Array.from(genres).sort((a, b) => a.localeCompare(b)) };
  },

  async getAnimeById(animeId: string): Promise<AnimeDetail> {
    const found = MOCK_ANIMES.find((a) => a.id === animeId);
    if (!found) throw new ApiError(404, 'ANIME_NOT_FOUND', 'Anime no encontrado.');
    return found;
  },

  async getTrending(): Promise<CatalogFeedResponse> {
    return { items: MOCK_ANIMES.slice(0, 6), catalogDegraded: mockCatalogDegraded };
  },

  async getSeasonal(sort: 'POPULARITY' | 'SCORE' = 'POPULARITY'): Promise<SeasonalFeedResponse> {
    const sorted = [...MOCK_ANIMES].sort((a, b) =>
      sort === 'SCORE' ? (b.globalScore ?? 0) - (a.globalScore ?? 0) : 0,
    );
    return {
      season: 'FALL',
      seasonYear: 2026,
      items: sorted.slice(0, 6),
      catalogDegraded: mockCatalogDegraded,
    };
  },

  async getCommunityTop(format?: AnimeFormat): Promise<CommunityTopResponse> {
    const ranked = MOCK_ANIMES.filter((a) => a.amaneScore != null && (!format || a.format === format)).sort(
      (a, b) => (b.amaneScore ?? 0) - (a.amaneScore ?? 0),
    );
    return { items: ranked };
  },

  async getMyList(
    status?: WatchStatus,
    filters?: { genre?: string; q?: string },
  ): Promise<AnimeEntryPage> {
    const byStatus = status ? mockEntries.filter((e) => e.status === status) : [...mockEntries];
    const filtered = applyEntryFilters(byStatus, filters);
    return { content: filtered, page: 0, size: 50, totalElements: filtered.length, totalPages: 1 };
  },

  async getUserProfile(username: string): Promise<PublicUserProfile> {
    if (mockBlocks.some((b) => b.username.toLowerCase() === username.toLowerCase())) {
      throw new ApiError(404, 'USER_NOT_FOUND', 'Usuario no encontrado.');
    }
    if (mockProfile.username && username.toLowerCase() === mockProfile.username.toLowerCase()) {
      return {
        username: mockProfile.username,
        bio: mockProfile.bio,
        listVisibility: mockProfile.listVisibility,
        createdAt: mockProfile.createdAt,
        stats: computeMockStats(mockEntries),
      };
    }
    const target = MOCK_OTHER_USERS.find((u) => u.username.toLowerCase() === username.toLowerCase());
    if (!target) {
      throw new ApiError(404, 'USER_NOT_FOUND', 'Usuario no encontrado.');
    }
    const areFriends = mockFriendships.some(
      (f) => f.status === 'ACCEPTED' && f.friendUsername.toLowerCase() === target.username.toLowerCase(),
    );
    const canViewStats =
      target.listVisibility === 'PUBLIC' || (target.listVisibility === 'FRIENDS_ONLY' && areFriends);
    return {
      username: target.username,
      bio: target.bio,
      listVisibility: target.listVisibility,
      createdAt: target.createdAt,
      stats: canViewStats ? computeMockStats(target.entries) : emptyMockStats(),
    };
  },

  async getUserList(
    username: string,
    status?: WatchStatus,
    filters?: { genre?: string; q?: string },
  ): Promise<AnimeEntryPage> {
    if (mockBlocks.some((b) => b.username.toLowerCase() === username.toLowerCase())) {
      throw new ApiError(404, 'USER_NOT_FOUND', 'Usuario no encontrado.');
    }
    if (mockProfile.username && username.toLowerCase() === mockProfile.username.toLowerCase()) {
      return mockApi.getMyList(status, filters);
    }
    const target = MOCK_OTHER_USERS.find((u) => u.username.toLowerCase() === username.toLowerCase());
    if (!target) {
      throw new ApiError(404, 'USER_NOT_FOUND', 'Usuario no encontrado.');
    }
    const areFriends = mockFriendships.some(
      (f) => f.status === 'ACCEPTED' && f.friendUsername.toLowerCase() === target.username.toLowerCase(),
    );
    const canAccessList =
      target.listVisibility === 'PUBLIC' || (target.listVisibility === 'FRIENDS_ONLY' && areFriends);
    if (!canAccessList) {
      throw new ApiError(403, 'LIST_PRIVATE', 'La lista de este usuario no es accesible según su privacidad (RN-024).');
    }
    const includeNotes =
      target.notesVisibility === 'PUBLIC' || (target.notesVisibility === 'FRIENDS_ONLY' && areFriends);
    const byStatus = status ? target.entries.filter((e) => e.status === status) : target.entries;
    const filtered = applyEntryFilters(byStatus, filters).map((e) => ({
      ...e,
      notes: includeNotes ? e.notes : null,
    }));
    return { content: filtered, page: 0, size: 50, totalElements: filtered.length, totalPages: 1 };
  },

  async addAnime(animeId: string, status: WatchStatus, score: number | null, notes: string | null): Promise<AnimeEntryResponse> {
    const anime = await mockApi.getAnimeById(animeId);
    if (mockEntries.some((e) => e.anime.id === animeId)) {
      throw new ApiError(409, 'DUPLICATE_ANIME_ENTRY', 'Este anime ya está en tu lista.');
    }
    if (status === 'COMPLETED' && (anime.airingStatus !== 'FINISHED' || anime.totalEpisodes === null)) {
      throw new ApiError(422, 'COMPLETION_NOT_ALLOWED_WHILE_AIRING', 'No podés marcar COMPLETED una obra en emisión o sin episodios confirmados (RN-040).');
    }
    const created: AnimeEntryResponse = {
      id: `entry-${Date.now()}`,
      anime,
      status,
      episodesWatched: status === 'COMPLETED' && anime.totalEpisodes ? anime.totalEpisodes : 0,
      rewatchCount: 0,
      rewatchActive: false,
      score,
      notes,
      updatedAt: nowIso(),
    };
    mockEntries = [created, ...mockEntries];
    return created;
  },

  async updateEntry(animeId: string, payload: { status?: WatchStatus; score?: number | null; notes?: string | null }): Promise<AnimeEntryResponse> {
    const idx = mockEntries.findIndex((e) => e.anime.id === animeId);
    if (idx < 0) throw new ApiError(404, 'ANIME_ENTRY_NOT_FOUND', 'Entrada no encontrada.');
    const current = mockEntries[idx];
    const nextStatus = payload.status ?? current.status;
    if (nextStatus === 'COMPLETED' && (current.anime.airingStatus !== 'FINISHED' || current.anime.totalEpisodes === null)) {
      throw new ApiError(422, 'COMPLETION_NOT_ALLOWED_WHILE_AIRING', 'No podés completar un anime en emisión abierta (RN-040).');
    }
    const updated: AnimeEntryResponse = {
      ...current,
      status: nextStatus,
      episodesWatched:
        nextStatus === 'COMPLETED' && current.anime.totalEpisodes ? current.anime.totalEpisodes : current.episodesWatched,
      rewatchActive: nextStatus === 'COMPLETED' ? false : current.rewatchActive,
      rewatchCount: nextStatus === 'COMPLETED' && current.rewatchActive ? current.rewatchCount + 1 : current.rewatchCount,
      score: payload.score !== undefined ? payload.score : current.score,
      notes: payload.notes !== undefined ? payload.notes : current.notes,
      updatedAt: nowIso(),
    };
    mockEntries[idx] = updated;
    return updated;
  },

  async updateProgress(animeId: string, mode: ProgressMode, episodesWatched?: number): Promise<AnimeEntryResponse> {
    const idx = mockEntries.findIndex((e) => e.anime.id === animeId);
    if (idx < 0) throw new ApiError(404, 'ANIME_ENTRY_NOT_FOUND', 'Entrada no encontrada.');
    const cur = mockEntries[idx];
    const target = mode === 'INCREMENT' ? cur.episodesWatched + 1 : mode === 'DECREMENT' ? cur.episodesWatched - 1 : (episodesWatched ?? 0);
    if (target < 0) throw new ApiError(422, 'INVALID_EPISODE_COUNT', 'Los episodios vistos no pueden ser negativos.');
    if (cur.anime.totalEpisodes !== null && target > cur.anime.totalEpisodes) {
      throw new ApiError(422, 'EPISODE_LIMIT_EXCEEDED', 'No podés superar el total de episodios.');
    }
    let nextStatus = cur.status;
    let nextRewatchActive = cur.rewatchActive;
    let nextRewatchCount = cur.rewatchCount;

    if (cur.anime.airingStatus === 'FINISHED' && cur.anime.totalEpisodes !== null && target === cur.anime.totalEpisodes) {
      nextStatus = 'COMPLETED';
      if (nextRewatchActive) {
        nextRewatchActive = false;
        nextRewatchCount += 1;
      }
    } else if (cur.status === 'COMPLETED' && cur.anime.totalEpisodes !== null && target < cur.anime.totalEpisodes) {
      nextStatus = 'WATCHING'; // RN-027
    } else if (cur.status === 'PLANNING' && target > 0) {
      nextStatus = 'WATCHING';
    }

    const updated: AnimeEntryResponse = {
      ...cur,
      episodesWatched: target,
      status: nextStatus,
      rewatchActive: nextRewatchActive,
      rewatchCount: nextRewatchCount,
      updatedAt: nowIso(),
    };
    mockEntries[idx] = updated;
    return updated;
  },

  async startRewatch(animeId: string): Promise<AnimeEntryResponse> {
    const idx = mockEntries.findIndex((e) => e.anime.id === animeId);
    if (idx < 0) throw new ApiError(404, 'ANIME_ENTRY_NOT_FOUND', 'Entrada no encontrada.');
    const cur = mockEntries[idx];
    if (cur.anime.totalEpisodes === null || cur.anime.airingStatus !== 'FINISHED') {
      throw new ApiError(422, 'REWATCH_NOT_ALLOWED', 'El rewatch está deshabilitado en obras sin final definido (RN-035).');
    }
    if (cur.status !== 'COMPLETED') {
      throw new ApiError(422, 'REWATCH_REQUIRES_COMPLETED', 'Solo podés iniciar rewatch en obras COMPLETED (RN-011).');
    }
    const updated: AnimeEntryResponse = {
      ...cur,
      status: 'WATCHING',
      episodesWatched: 0,
      rewatchActive: true,
      updatedAt: nowIso(),
    };
    mockEntries[idx] = updated;
    return updated;
  },

  async cancelRewatch(animeId: string): Promise<AnimeEntryResponse> {
    const idx = mockEntries.findIndex((e) => e.anime.id === animeId);
    if (idx < 0) throw new ApiError(404, 'ANIME_ENTRY_NOT_FOUND', 'Entrada no encontrada.');
    const cur = mockEntries[idx];
    if (!cur.rewatchActive) throw new ApiError(422, 'NO_ACTIVE_REWATCH', 'No hay un rewatch activo.');
    const updated: AnimeEntryResponse = {
      ...cur,
      status: 'COMPLETED',
      episodesWatched: cur.anime.totalEpisodes ?? cur.episodesWatched,
      rewatchActive: false,
      updatedAt: nowIso(),
    };
    mockEntries[idx] = updated;
    return updated;
  },

  async deleteEntry(animeId: string): Promise<void> {
    mockEntries = mockEntries.filter((e) => e.anime.id !== animeId);
  },

  async getFriendships(filter: FriendshipFilter): Promise<FriendshipPage> {
    const list = mockFriendships.filter((f) => {
      if (filter === 'ACCEPTED') return f.status === 'ACCEPTED';
      if (filter === 'PENDING_INCOMING') return f.status === 'PENDING' && f.direction === 'INCOMING';
      return f.status === 'PENDING' && f.direction === 'OUTGOING';
    });
    return { content: list, page: 0, size: 20, totalElements: list.length, totalPages: 1 };
  },

  async sendFriendRequest(targetUsername: string): Promise<FriendshipResponse> {
    if (targetUsername.toLowerCase() === (mockProfile.username ?? '').toLowerCase()) {
      throw new ApiError(422, 'SELF_FRIENDSHIP_NOT_ALLOWED', 'No podés enviarte una solicitud a vos mismo.');
    }
    const created: FriendshipResponse & { direction?: 'OUTGOING' } = {
      id: `fr-${Date.now()}`,
      friendUserId: `user-${Date.now()}`,
      friendUsername: targetUsername,
      status: 'PENDING',
      direction: 'OUTGOING',
      createdAt: nowIso(),
    };
    mockFriendships = [created, ...mockFriendships];
    return created;
  },

  async acceptFriendship(id: string): Promise<FriendshipResponse> {
    const idx = mockFriendships.findIndex((f) => f.id === id);
    if (idx < 0) throw new ApiError(404, 'FRIENDSHIP_NOT_FOUND', 'Solicitud no encontrada.');
    mockFriendships[idx] = { ...mockFriendships[idx], status: 'ACCEPTED', direction: undefined };
    return mockFriendships[idx];
  },

  async rejectFriendship(id: string): Promise<void> {
    mockFriendships = mockFriendships.filter((f) => f.id !== id);
  },

  async dissolveFriendship(id: string): Promise<void> {
    mockFriendships = mockFriendships.filter((f) => f.id !== id);
  },

  async listBlocks(): Promise<BlockedUserResponse[]> {
    return [...mockBlocks];
  },

  async blockUser(targetUsername: string): Promise<void> {
    if (!mockBlocks.some((b) => b.username.toLowerCase() === targetUsername.toLowerCase())) {
      mockBlocks = [{ userId: `blk-${Date.now()}`, username: targetUsername, blockedAt: nowIso() }, ...mockBlocks];
    }
    mockFriendships = mockFriendships.filter((f) => f.friendUsername.toLowerCase() !== targetUsername.toLowerCase());
    mockRecommendations = mockRecommendations.filter(
      (r) => !(r.status === 'PENDING' && r.senderUsername?.toLowerCase() === targetUsername.toLowerCase()),
    );
  },

  async unblockUser(blockedUserId: string): Promise<void> {
    mockBlocks = mockBlocks.filter((b) => b.userId !== blockedUserId);
  },

  async getRecommendations(direction: RecommendationDirection, status?: RecommendationStatus): Promise<RecommendationPage> {
    let list = mockRecommendations.filter((r) =>
      direction === 'RECEIVED' ? r.recipientUsername === mockProfile.username : r.senderUsername === mockProfile.username,
    );
    if (status) list = list.filter((r) => r.status === status);
    return { content: list, page: 0, size: 20, totalElements: list.length, totalPages: 1 };
  },

  async sendRecommendation(recipientUsername: string, animeId: string, reason: string): Promise<RecommendationResponse> {
    const anime = await mockApi.getAnimeById(animeId);
    const created: RecommendationResponse = {
      id: `rec-${Date.now()}`,
      senderUsername: mockProfile.username,
      recipientUsername,
      anime,
      reason,
      status: 'PENDING',
      sentAt: nowIso(),
    };
    mockRecommendations = [created, ...mockRecommendations];
    return created;
  },

  async acceptRecommendation(id: string, targetStatus: 'PLANNING' | 'WATCHING' = 'PLANNING'): Promise<RecommendationResponse> {
    const idx = mockRecommendations.findIndex((r) => r.id === id);
    if (idx < 0) throw new ApiError(404, 'RECOMMENDATION_NOT_FOUND', 'Recomendación no encontrada.');
    const rec = { ...mockRecommendations[idx], status: 'ACCEPTED' as const };
    mockRecommendations[idx] = rec;
    if (!mockEntries.some((e) => e.anime.id === rec.anime.id)) {
      mockEntries = [
        {
          id: `entry-${Date.now()}`,
          anime: rec.anime,
          status: targetStatus,
          episodesWatched: 0,
          rewatchCount: 0,
          rewatchActive: false,
          score: null,
          notes: null,
          updatedAt: nowIso(),
        },
        ...mockEntries,
      ];
    }
    return rec;
  },

  async dismissRecommendation(id: string): Promise<void> {
    const idx = mockRecommendations.findIndex((r) => r.id === id);
    if (idx >= 0) mockRecommendations[idx] = { ...mockRecommendations[idx], status: 'DISMISSED' };
  },

  async getDiscovery(lang: 'es' | 'en' = 'es'): Promise<DiscoveryResponse> {
    const trackedIds = new Set(mockEntries.map((e) => e.anime.id));
    const ratedPositive = mockEntries.filter((e) => (e.score ?? 0) >= 7).length;
    if (ratedPositive < 3) {
      return {
        coldStart: true,
        items: MOCK_ANIMES.filter((a) => !trackedIds.has(a.id))
          .slice(0, 4)
          .map((anime) => ({
            anime,
            explanation:
              lang === 'en'
                ? 'Featured seasonal trend to help calibrate your personal preferences'
                : 'Tendencia destacada de la temporada para ayudarte a calibrar tus preferencias',
          })),
      };
    }
    const candidates = MOCK_ANIMES.filter((a) => !trackedIds.has(a.id));
    return {
      coldStart: false,
      items: candidates.map((anime) => ({
        anime,
        explanation: anime.genres.includes('Sci-Fi')
          ? lang === 'en'
            ? 'Suggested based on your high ratings in Sci-Fi and Drama'
            : 'Sugerido por tus altas valoraciones en Sci-Fi y Drama'
          : lang === 'en'
            ? `Suggested because of your affinity for studio ${anime.studios[0] ?? 'featured'}`
            : `Sugerido por tu preferencia hacia el estudio ${anime.studios[0] ?? 'destacado'}`,
      })),
    };
  },

  async getSequelAlerts(): Promise<SequelAlertPage> {
    return {
      content: [
        {
          followedAnime: MOCK_ANIMES[0],
          sequelAnime: MOCK_ANIMES[7],
          relationType: 'SEQUEL',
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    };
  },

  async getNotifications(unreadOnly = false): Promise<NotificationPage> {
    const filtered = unreadOnly ? mockNotifications.filter((n) => !n.read) : [...mockNotifications];
    const unreadCount = mockNotifications.filter((n) => !n.read).length;
    return { content: filtered, unreadCount, page: 0, size: 20, totalElements: filtered.length, totalPages: 1 };
  },

  async markNotificationRead(id: string): Promise<void> {
    mockNotifications = mockNotifications.map((n) => (n.id === id ? { ...n, read: true } : n));
  },

  async getNotificationPreferences(): Promise<NotificationPreferences> {
    return { ...mockPrefs };
  },

  async updateNotificationPreferences(prefs: NotificationPreferences): Promise<NotificationPreferences> {
    mockPrefs = { ...prefs };
    return { ...mockPrefs };
  },
};
