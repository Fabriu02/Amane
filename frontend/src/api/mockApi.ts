/**
 * Stateful in-memory Mockup API implementing Amane's full OpenAPI v1 contract and RN-001..043 rules
 * so the user can test every flow interactively without needing external services running.
 */
import type {
  AnimeDetail,
  AnimeEntryPage,
  AnimeEntryResponse,
  AnimeEpisodeHeatmapCell,
  AnimeEpisodeItem,
  AnimeEpisodePage,
  AnimeEpisodesOverviewResponse,
  AnimeEpisodesSummary,
  AnimeFormat,
  AnimeSearchPage,
  AnimeSummary,
  BlockedUserResponse,
  CatalogFeedResponse,
  CatalogGenresResponse,
  CatalogSuggestResponse,
  CommunityTopResponse,
  CurrentUserProfile,
  DiscordLinkStatusResponse,
  DiscordLinkTokenResponse,
  DiscoveryResponse,
  EpisodeConfidenceLabel,
  ExportedMalListFile,
  ExternalIds,
  FavoriteAnimesResponse,
  FormatStatItem,
  FriendshipFilter,
  FriendshipPage,
  FriendshipResponse,
  GenreStatItem,
  ImportConflictPolicy,
  MalExportFormat,
  MalImportAdjustment,
  MalImportReport,
  MalImportRowError,
  NotificationItem,
  NotificationPage,
  NotificationPreferences,
  PortableAnimeListItem,
  PortableAnimeListExport,
  ProfileRecentActivityItem,
  ProfileSocialContext,
  ProfileSocialRelationship,
  ProgressMode,
  PublicUserProfile,
  RecommendationDirection,
  RecommendationPage,
  RecommendationResponse,
  RecommendationStatus,
  ReleaseDecadeStatItem,
  ScoreBucketItem,
  SeasonalFeedResponse,
  SequelAlertPage,
  StudioStatItem,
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

const MAX_IMPORT_FILE_BYTES = 5 * 1024 * 1024;
const MAX_IMPORT_DECOMPRESSED_BYTES = 15 * 1024 * 1024;
const MAX_IMPORT_ENTRIES = 2500;

let mockCatalogStubs: AnimeDetail[] = [];
let mockStubSequence = 1;
let mockImportEntrySequence = 1;

let discordLinkState: DiscordLinkStatusResponse = {
  linked: false,
  discordUserId: null,
  linkedAt: null,
};
let discordActiveToken: { code: string; expiresAtMs: number } | null = null;
let discordOnlyIdentity = false;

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
  {
    username: 'Hana02',
    bio: 'Perfil reservado. Fantasía, clásicos y dramas íntimos.',
    listVisibility: 'PRIVATE',
    notesVisibility: 'PRIVATE',
    createdAt: '2026-11-02T09:00:00Z',
    entries: [
      {
        id: 'hana-entry-1',
        anime: MOCK_ANIMES[0],
        status: 'COMPLETED',
        episodesWatched: 28,
        rewatchCount: 0,
        rewatchActive: false,
        score: 9,
        notes: 'Nota privada de Hana.',
        updatedAt: '2026-12-20T10:00:00Z',
      },
      {
        id: 'hana-entry-2',
        anime: MOCK_ANIMES[5],
        status: 'WATCHING',
        episodesWatched: 5,
        rewatchCount: 0,
        rewatchActive: false,
        score: 8,
        notes: null,
        updatedAt: '2026-12-23T18:00:00Z',
      },
    ],
  },
];

const SELF_FAVORITES_KEY = '__self__';

let mockFavorites: Record<string, string[]> = {
  [SELF_FAVORITES_KEY]: [MOCK_ANIMES[0].id, MOCK_ANIMES[1].id, MOCK_ANIMES[6].id],
  'other:ren01': [MOCK_ANIMES[4].id, MOCK_ANIMES[1].id, MOCK_ANIMES[5].id, MOCK_ANIMES[0].id],
  'other:kaito99': [MOCK_ANIMES[2].id, MOCK_ANIMES[6].id],
  'other:hana02': [MOCK_ANIMES[0].id, MOCK_ANIMES[5].id],
};

const FORMAT_ORDER: AnimeFormat[] = ['TV', 'MOVIE', 'OVA', 'ONA', 'SPECIAL'];

function roundHundredths(value: number): number {
  return Math.round((value + Number.EPSILON) * 100) / 100;
}

function resolveEntryAnime(entry: AnimeEntryResponse): AnimeDetail {
  const detail = findMockAnimeById(entry.anime.id);
  if (detail) return detail;
  const summary = entry.anime;
  return {
    ...summary,
    startDate: null,
    genres: summary.genres ?? [],
    studios: [],
    externalIds: { anilistId: null, malId: null },
    rewatchMetric: { rewatchIndex: null, completedCount: 0, confidenceLabel: null },
    sequels: [],
  };
}

function estimateEntryMinutes(entry: AnimeEntryResponse, anime: AnimeDetail): number {
  const totalEpisodes = anime.totalEpisodes ?? 0;
  const effectiveEpisodes = entry.episodesWatched + entry.rewatchCount * totalEpisodes;
  const referenceDuration =
    anime.durationMinutes != null && anime.durationMinutes > 0
      ? anime.durationMinutes
      : anime.format === 'MOVIE'
        ? 90
        : 24;
  return Math.max(0, effectiveEpisodes * referenceDuration);
}

function meanScoreOrNull(scoreSum: number, scoredCount: number): number | null {
  return scoredCount === 0 ? null : roundHundredths(scoreSum / scoredCount);
}

function compareNullableMeanDesc(a: number | null, b: number | null): number {
  if (a == null && b == null) return 0;
  if (a == null) return 1;
  if (b == null) return -1;
  return b - a;
}

function emptyMockStats(): UserTrackerStats {
  return {
    totalEntries: 0,
    watchingCount: 0,
    completedCount: 0,
    planningCount: 0,
    onHoldCount: 0,
    droppedCount: 0,
    scoredEntriesCount: 0,
    totalEpisodesWatched: 0,
    totalMinutesWatched: 0,
    totalRewatches: 0,
    meanScore: null,
    completionRatePercent: null,
    scoreDistribution: [],
    topGenres: [],
    topStudios: [],
    formatBreakdown: [],
    releaseYearBreakdown: [],
  };
}

function selectConsideredEntries(entries: AnimeEntryResponse[]): AnimeEntryResponse[] {
  const hasStarted = entries.some((entry) => entry.status !== 'PLANNING');
  if (!hasStarted) return entries;
  return entries.filter((entry) => entry.status !== 'PLANNING');
}

function decadeLabel(year: number): string {
  if (year < 1990) return 'Classic';
  return `${Math.floor(year / 10) * 10}s`;
}

function decadeRank(label: string): number {
  if (label === 'Classic') return Number.MIN_SAFE_INTEGER;
  const numeric = Number.parseInt(label.replace(/s$/, ''), 10);
  return Number.isNaN(numeric) ? Number.MIN_SAFE_INTEGER : numeric;
}

function computeMockStats(entries: AnimeEntryResponse[]): UserTrackerStats {
  let watchingCount = 0;
  let completedCount = 0;
  let planningCount = 0;
  let onHoldCount = 0;
  let droppedCount = 0;
  let totalEpisodesWatched = 0;
  let totalRewatches = 0;
  let totalMinutesWatched = 0;
  let scoreSum = 0;
  let scoredEntriesCount = 0;
  const buckets = new Array<number>(11).fill(0);

  for (const entry of entries) {
    if (entry.status === 'WATCHING') watchingCount++;
    else if (entry.status === 'COMPLETED') completedCount++;
    else if (entry.status === 'PLANNING') planningCount++;
    else if (entry.status === 'ON_HOLD') onHoldCount++;
    else if (entry.status === 'DROPPED') droppedCount++;
    totalEpisodesWatched += entry.episodesWatched;
    totalRewatches += entry.rewatchCount;
    totalMinutesWatched += estimateEntryMinutes(entry, resolveEntryAnime(entry));
    if (entry.score !== null && entry.score >= 1 && entry.score <= 10) {
      scoreSum += entry.score;
      scoredEntriesCount++;
      buckets[entry.score]++;
    }
  }

  const started = watchingCount + completedCount + onHoldCount + droppedCount;
  const completionRatePercent =
    started === 0 ? null : roundHundredths((completedCount * 100) / started);

  const scoreDistribution: ScoreBucketItem[] = [];
  for (let score = 1; score <= 10; score++) {
    scoreDistribution.push({ score, count: buckets[score] });
  }

  const considered = selectConsideredEntries(entries);

  const genreAcc = new Map<
    string,
    { genre: string; count: number; minutesWatched: number; scoreSum: number; scoredCount: number }
  >();
  for (const entry of considered) {
    const anime = resolveEntryAnime(entry);
    const minutes = estimateEntryMinutes(entry, anime);
    for (const genre of new Set(anime.genres.filter((value) => value && value.trim().length > 0))) {
      let acc = genreAcc.get(genre);
      if (!acc) {
        acc = { genre, count: 0, minutesWatched: 0, scoreSum: 0, scoredCount: 0 };
        genreAcc.set(genre, acc);
      }
      acc.count++;
      acc.minutesWatched += minutes;
      if (entry.score !== null) {
        acc.scoreSum += entry.score;
        acc.scoredCount++;
      }
    }
  }
  const topGenres: GenreStatItem[] = Array.from(genreAcc.values())
    .sort((a, b) => {
      if (b.count !== a.count) return b.count - a.count;
      if (b.minutesWatched !== a.minutesWatched) return b.minutesWatched - a.minutesWatched;
      const meanCmp = compareNullableMeanDesc(
        meanScoreOrNull(a.scoreSum, a.scoredCount),
        meanScoreOrNull(b.scoreSum, b.scoredCount),
      );
      if (meanCmp !== 0) return meanCmp;
      return a.genre.localeCompare(b.genre);
    })
    .slice(0, 8)
    .map((acc) => ({
      genre: acc.genre,
      count: acc.count,
      minutesWatched: acc.minutesWatched,
      meanScore: meanScoreOrNull(acc.scoreSum, acc.scoredCount),
    }));

  const studioAcc = new Map<
    string,
    { studio: string; count: number; scoreSum: number; scoredCount: number }
  >();
  for (const entry of considered) {
    const anime = resolveEntryAnime(entry);
    for (const studio of new Set(anime.studios.filter((value) => value && value.trim().length > 0))) {
      let acc = studioAcc.get(studio);
      if (!acc) {
        acc = { studio, count: 0, scoreSum: 0, scoredCount: 0 };
        studioAcc.set(studio, acc);
      }
      acc.count++;
      if (entry.score !== null) {
        acc.scoreSum += entry.score;
        acc.scoredCount++;
      }
    }
  }
  const topStudios: StudioStatItem[] = Array.from(studioAcc.values())
    .sort((a, b) => {
      if (b.count !== a.count) return b.count - a.count;
      const meanCmp = compareNullableMeanDesc(
        meanScoreOrNull(a.scoreSum, a.scoredCount),
        meanScoreOrNull(b.scoreSum, b.scoredCount),
      );
      if (meanCmp !== 0) return meanCmp;
      return a.studio.localeCompare(b.studio);
    })
    .slice(0, 5)
    .map((acc) => ({
      studio: acc.studio,
      count: acc.count,
      meanScore: meanScoreOrNull(acc.scoreSum, acc.scoredCount),
    }));

  const formatAcc = new Map<AnimeFormat, FormatStatItem>();
  for (const entry of entries) {
    const anime = resolveEntryAnime(entry);
    const existing = formatAcc.get(anime.format);
    const minutes = estimateEntryMinutes(entry, anime);
    if (existing) {
      existing.count++;
      existing.minutesWatched += minutes;
    } else {
      formatAcc.set(anime.format, { format: anime.format, count: 1, minutesWatched: minutes });
    }
  }
  const formatBreakdown = Array.from(formatAcc.values()).sort((a, b) => {
    if (b.count !== a.count) return b.count - a.count;
    return FORMAT_ORDER.indexOf(a.format) - FORMAT_ORDER.indexOf(b.format);
  });

  const decadeAcc = new Map<string, { decade: string; count: number; scoreSum: number; scoredCount: number }>();
  for (const entry of entries) {
    const anime = resolveEntryAnime(entry);
    const year =
      anime.seasonYear != null
        ? anime.seasonYear
        : anime.startDate
          ? Number.parseInt(anime.startDate.slice(0, 4), 10)
          : null;
    if (year == null || Number.isNaN(year)) continue;
    const label = decadeLabel(year);
    let acc = decadeAcc.get(label);
    if (!acc) {
      acc = { decade: label, count: 0, scoreSum: 0, scoredCount: 0 };
      decadeAcc.set(label, acc);
    }
    acc.count++;
    if (entry.score !== null) {
      acc.scoreSum += entry.score;
      acc.scoredCount++;
    }
  }
  const releaseYearBreakdown: ReleaseDecadeStatItem[] = Array.from(decadeAcc.values())
    .sort((a, b) => decadeRank(b.decade) - decadeRank(a.decade))
    .map((acc) => ({
      decade: acc.decade,
      count: acc.count,
      meanScore: meanScoreOrNull(acc.scoreSum, acc.scoredCount),
    }));

  return {
    totalEntries: entries.length,
    watchingCount,
    completedCount,
    planningCount,
    onHoldCount,
    droppedCount,
    scoredEntriesCount,
    totalEpisodesWatched,
    totalMinutesWatched,
    totalRewatches,
    meanScore: meanScoreOrNull(scoreSum, scoredEntriesCount),
    completionRatePercent,
    scoreDistribution,
    topGenres,
    topStudios,
    formatBreakdown,
    releaseYearBreakdown,
  };
}

function entryGenreWeight(entry: AnimeEntryResponse): number {
  if (entry.status === 'DROPPED') return 0.3;
  const score = entry.score;
  if (score == null || entry.status === 'PLANNING') return 1.0;
  if (score >= 9) return 2.0;
  if (score >= 7) return 1.5;
  if (score <= 4) return 0.3;
  return 1.0;
}

function buildGenreVector(entries: AnimeEntryResponse[]): Map<string, number> {
  const vector = new Map<string, number>();
  for (const entry of entries) {
    const weight = entryGenreWeight(entry);
    const anime = resolveEntryAnime(entry);
    for (const genre of new Set((anime.genres ?? []).filter((value) => value && value.trim().length > 0))) {
      vector.set(genre, (vector.get(genre) ?? 0) + weight);
    }
  }
  return vector;
}

function cosineSimilarity(a: Map<string, number>, b: Map<string, number>): number {
  let dot = 0;
  let normA = 0;
  let normB = 0;
  for (const [key, valueA] of a.entries()) {
    normA += valueA * valueA;
    const valueB = b.get(key);
    if (valueB != null) dot += valueA * valueB;
  }
  for (const valueB of b.values()) {
    normB += valueB * valueB;
  }
  if (normA === 0 || normB === 0) return 0;
  const cosine = dot / (Math.sqrt(normA) * Math.sqrt(normB));
  if (cosine < 0) return 0;
  return Math.min(1, cosine);
}

function computeMockCompatibility(
  viewerEntries: AnimeEntryResponse[],
  ownerEntries: AnimeEntryResponse[],
): { compatibilityPercent: number | null; sharedAnimesCount: number } {
  const viewer = selectConsideredEntries(viewerEntries);
  const owner = selectConsideredEntries(ownerEntries);
  const viewerIds = new Set(viewer.map((entry) => entry.anime.id));
  const ownerIds = new Set(owner.map((entry) => entry.anime.id));
  let sharedAnimesCount = 0;
  for (const id of viewerIds) {
    if (ownerIds.has(id)) sharedAnimesCount++;
  }
  if (viewer.length === 0 || owner.length === 0) {
    return { compatibilityPercent: null, sharedAnimesCount: 0 };
  }
  const genreCosine = cosineSimilarity(buildGenreVector(viewer), buildGenreVector(owner));
  const union = new Set([...viewerIds, ...ownerIds]);
  const animeJaccard = union.size === 0 ? 0 : sharedAnimesCount / union.size;
  if (genreCosine === 0 && sharedAnimesCount === 0) {
    return { compatibilityPercent: null, sharedAnimesCount: 0 };
  }
  const tasteOverlap = 0.7 * genreCosine + 0.3 * animeJaccard;

  const ownerScores = new Map<string, number>();
  for (const entry of owner) {
    if (entry.score != null) ownerScores.set(entry.anime.id, entry.score);
  }
  let scoreSimilaritySum = 0;
  let bothScoredCount = 0;
  for (const entry of viewer) {
    if (entry.score == null) continue;
    const ownerScore = ownerScores.get(entry.anime.id);
    if (ownerScore == null) continue;
    scoreSimilaritySum += 1 - Math.abs(entry.score - ownerScore) / 9;
    bothScoredCount++;
  }
  const scoreSimilarity = bothScoredCount === 0 ? 0 : scoreSimilaritySum / bothScoredCount;
  const raw =
    bothScoredCount >= 2
      ? (0.7 * scoreSimilarity + 0.3 * tasteOverlap) * 100
      : tasteOverlap * 100;
  const compatibilityPercent = Math.max(0, Math.min(100, Math.round(raw)));
  return { compatibilityPercent, sharedAnimesCount };
}

// ============================================================================
// Phase 6 V2.1 — Episodes heatmap (ADR-012) & Favorites showcase (ADR-013)
// ============================================================================

interface MockEpisodeSeed {
  episodeNumber: number;
  title: string | null;
  romanjiTitle: string | null;
  airedDate: string | null;
  isFiller: boolean;
  isRecap: boolean;
  externalScore: number | null;
  seedVoteCount: number;
  seedVoteSum: number;
}

interface MockUserEpisodeRating {
  score: number;
  updatedAt: string;
}

const mockEpisodesByAnime = new Map<string, MockEpisodeSeed[]>();
const mockEpisodeRatings = new Map<string, Map<number, MockUserEpisodeRating>>();

const GENERIC_EPISODE_TITLES = [
  'The Awakening',
  'Crossroads',
  'Echoes of the Past',
  'Revelation',
  'The Aftermath',
  'Distant Signal',
  'Silent Pulse',
  'Fracture Point',
  'Beyond the Horizon',
  'Undertow',
  'A New Dawn',
  'The Long Road',
  'Shadow Play',
  'Last Stand',
  'Uncharted Waters',
  'Fading Light',
  'The Turning Point',
  'Quiet Resolve',
  'Broken Chains',
  'Final Bell',
];

function hashString(input: string): number {
  let hash = 0;
  for (let i = 0; i < input.length; i++) {
    hash = (hash * 31 + input.charCodeAt(i)) >>> 0;
  }
  return hash;
}

function addDaysIsoDate(startDate: string, days: number): string {
  const date = new Date(`${startDate}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

function todayUtcIsoDate(): string {
  return new Date().toISOString().slice(0, 10);
}

function resolveEpisodePrior(anime: AnimeDetail): number {
  if (
    anime.amaneMetric &&
    anime.amaneMetric.amaneScore != null &&
    anime.amaneMetric.voteCount >= 10
  ) {
    return anime.amaneMetric.amaneScore;
  }
  if (anime.globalScore != null) return anime.globalScore;
  return 7.0;
}

function buildSeedWithTarget(
  anime: AnimeDetail,
  plan: {
    episodeNumber: number;
    title: string | null;
    romanjiTitle: string | null;
    airedDate: string | null;
    isFiller: boolean;
    isRecap: boolean;
    externalScore: number | null;
    targetScore: number;
    voteCount: number;
  },
): MockEpisodeSeed {
  const prior = resolveEpisodePrior(anime);
  const votes = Math.max(0, plan.voteCount);
  let average = votes > 0 ? (plan.targetScore * (votes + 5) - 5 * prior) / votes : plan.targetScore;
  average = Math.max(1, Math.min(10, average));
  const seedVoteSum = Math.round(average * votes);
  return {
    episodeNumber: plan.episodeNumber,
    title: plan.title,
    romanjiTitle: plan.romanjiTitle,
    airedDate: plan.airedDate,
    isFiller: plan.isFiller,
    isRecap: plan.isRecap,
    externalScore: plan.externalScore,
    seedVoteCount: votes,
    seedVoteSum,
  };
}

interface ExplicitEpisodePlan {
  titles: string[];
  romanjiTitles?: Record<number, string>;
  targets: number[];
  votes: number[];
  fillers?: number[];
  recaps?: number[];
  startDate: string;
  intervalDays?: number;
}

function explicitEpisodePlanFor(anime: AnimeDetail): ExplicitEpisodePlan | null {
  const [frierenId, steinsGateId, onePieceId, kimetsuId] = MOCK_ANIMES.map((item) => item.id);
  if (anime.id === frierenId) {
    return {
      titles: [
        "The Journey's End",
        'The Blue Moon Weed',
        'Killing Magic',
        'The Land Where Souls Rest',
        'Phantoms of the Dead',
        'The Hero of the Village',
        'Like a Fairy Tale',
        'Frieren the Slayer',
        'Aura the Guillotine',
        'A Powerful Mage',
        'Winter in the Northern Lands',
        'A Real Hero',
        'Pride of the Village',
        'A Beautiful Memory',
        'The Immortal Apprentice',
        "The Hero's Sword",
        'The Little Hero',
        'The Northern Plateau',
        "The Demon's Banquet",
        'The Magic of the Ancients',
        'The Road to Äußerst',
        'The Exam Begins',
        'The First-Class Mage Exam',
        'The Second-Class Exam',
        'The Barrier of the Exam',
        "The Clone's Trial",
        "A Contender's Resolve",
        'The Journey Continues',
      ],
      romanjiTitles: {
        1: 'Owari no Tabi',
        10: 'Tsuyoi Mahoutsukai',
        28: 'Tabiji wa Tsuzuku',
      },
      targets: [
        8.5, 8.4, 8.6, 8.7, 8.6, 8.8, 8.5, 8.9, 9.1, 9.72, 8.6, 9.0, 8.7, 9.68, 9.0, 8.9, 9.1, 8.7,
        8.8, 9.2, 9.0, 9.2, 9.1, 9.3, 9.4, 9.71, 9.2, 9.78,
      ],
      votes: [
        45, 52, 60, 88, 66, 58, 62, 94, 128, 180, 90, 110, 78, 175, 100, 86, 72, 80, 92, 104, 76, 84, 88,
        96, 112, 190, 118, 210,
      ],
      startDate: '2023-09-29',
    };
  }
  if (anime.id === steinsGateId) {
    return {
      titles: [
        'Turning Point',
        'Time Travel Paranoia',
        'Parallel World Paranoia',
        'Interpreter Rendezvous',
        'Stardust Sky',
        'Butterfly Effect',
        'Divergence Singularity',
        'Chaos Theory Homeostasis',
        'Chaos Theory Homeostasis II',
        'Chaos Theory Homeostasis III',
        'Dogma in Event Horizon',
        'Dogma in Ergosphere',
        'Metaphysical Necrosis',
        'Physical Necrosis',
        'Missing Link Necrosis',
        'Sacrificial Necrosis',
        'Made in Complex',
        'Fractal Feminine',
        'End Trancer',
        'Steins Gate',
        'Ripple Mobility',
        'Worldline Convergence',
        'Open the Missing Link',
        'Universe Divergence',
      ],
      targets: [
        8.2, 8.1, 8.2, 8.3, 8.2, 8.4, 8.3, 8.5, 8.5, 8.6, 8.7, 8.9, 9.0, 9.1, 9.0, 9.2, 9.1, 9.2, 9.3,
        9.4, 9.3, 9.6, 9.7, 9.8,
      ],
      votes: [40, 44, 48, 52, 46, 58, 50, 62, 54, 66, 70, 88, 96, 110, 90, 105, 98, 112, 118, 126, 122, 150, 170, 195],
      startDate: '2011-04-06',
    };
  }
  if (anime.id === onePieceId) {
    return {
      titles: [
        'Romance Dawn',
        'The Great Swordsman Zoro',
        'Morgan vs. Luffy',
        'The Red-Haired Shanks',
        'Pirate Clown Buggy',
        'Beast Tamer Mohji',
        "Cabaji's Wild Trick",
        'Showdown Between True Powers',
        'Honorable Liar Usopp',
        'Hypnotist Jango',
        'Pirate Butler Kuro',
        'Black Cat Pirates Clash',
        'Meowban Brothers',
        'The Orange Town Farewell',
        'The Syrup Village Secret',
        "The Great Swordsman's Resolve",
        'The Man Who Would Be Pirate King',
        "The Village's Quiet Morning",
        'Gaimon and His Strange Friends',
        'The Battle at Baratie',
        "The Cook's Recollection",
        "Sanji's Debt to Zeff",
        'The Floating Restaurant',
        'The Unruly Guest',
        "Don Krieg's Assault",
        'The War at Baratie',
        "Mihawk's Black Blade",
        "Zoro's Defeat",
        'The Dream of the Greatest Swordsman',
        'The Journey to Arlong Park',
      ],
      targets: [
        8.3, 8.4, 8.2, 8.5, 8.4, 8.3, 8.2, 8.6, 8.7, 8.9, 8.5, 8.4, 8.2, 7.2, 8.5, 8.6, 8.7, 8.4, 7.1, 8.8,
        7.3, 8.6, 8.7, 8.5, 8.8, 8.9, 9.0, 9.1, 8.8, 9.2,
      ],
      votes: [
        36, 42, 38, 48, 40, 44, 39, 55, 60, 72, 50, 46, 41, 28, 52, 58, 66, 48, 26, 74, 30, 62, 68, 56, 78,
        84, 96, 112, 90, 124,
      ],
      fillers: [14, 19],
      recaps: [21, 29],
      startDate: '1999-10-20',
    };
  }
  if (anime.id === kimetsuId) {
    return {
      titles: ['Mugen Train'],
      romanjiTitles: { 1: 'Mugen Ressha-hen' },
      targets: [8.45],
      votes: [120],
      startDate: '2020-10-16',
    };
  }
  return null;
}

function buildEpisodesForAnime(anime: AnimeDetail): MockEpisodeSeed[] {
  if (anime.airingStatus === 'NOT_YET_AIRED') return [];

  const explicit = explicitEpisodePlanFor(anime);
  if (explicit) {
    const interval = explicit.intervalDays ?? 7;
    const fillerSet = new Set(explicit.fillers ?? []);
    const recapSet = new Set(explicit.recaps ?? []);
    const seeds: MockEpisodeSeed[] = [];
    for (let i = 0; i < explicit.targets.length; i++) {
      const episodeNumber = i + 1;
      const target = explicit.targets[i];
      const external =
        Math.max(1, Math.min(10, roundHundredths(target - 0.12 + ((episodeNumber % 5) * 0.07))));
      seeds.push(
        buildSeedWithTarget(anime, {
          episodeNumber,
          title: explicit.titles[i] ?? null,
          romanjiTitle: explicit.romanjiTitles?.[episodeNumber] ?? null,
          airedDate: addDaysIsoDate(explicit.startDate, interval * i),
          isFiller: fillerSet.has(episodeNumber),
          isRecap: recapSet.has(episodeNumber),
          externalScore: external,
          targetScore: target,
          voteCount: explicit.votes[i] ?? 40,
        }),
      );
    }
    return seeds;
  }

  const count =
    anime.totalEpisodes != null
      ? anime.totalEpisodes
      : anime.format === 'MOVIE'
        ? 1
        : 12;
  const prior = resolveEpisodePrior(anime);
  const baseStartDate =
    anime.startDate ?? (anime.seasonYear != null ? `${anime.seasonYear}-01-05` : null);
  const seeds: MockEpisodeSeed[] = [];
  for (let n = 1; n <= count; n++) {
    const hash = hashString(`${anime.id}:${n}`);
    const titleIndex = (hash + n) % GENERIC_EPISODE_TITLES.length;
    const target = Math.max(5.5, Math.min(9.5, roundHundredths(prior - 0.35 + ((hash % 18) / 10))));
    const voteCount = 12 + (hash % 60);
    const externalScore = roundHundredths(6.8 + ((hash + n * 7) % 27) / 10);
    seeds.push(
      buildSeedWithTarget(anime, {
        episodeNumber: n,
        title: GENERIC_EPISODE_TITLES[titleIndex],
        romanjiTitle: null,
        airedDate: baseStartDate ? addDaysIsoDate(baseStartDate, 7 * (n - 1)) : null,
        isFiller: false,
        isRecap: false,
        externalScore,
        targetScore: target,
        voteCount,
      }),
    );
  }
  return seeds;
}

function ensureMockEpisodes(anime: AnimeDetail): MockEpisodeSeed[] {
  const cached = mockEpisodesByAnime.get(anime.id);
  if (cached) return cached;
  const seeds = buildEpisodesForAnime(anime);
  mockEpisodesByAnime.set(anime.id, seeds);
  return seeds;
}

function getCurrentUserEpisodeRating(
  animeId: string,
  episodeNumber: number,
): MockUserEpisodeRating | undefined {
  return mockEpisodeRatings.get(animeId)?.get(episodeNumber);
}

function isMockEpisodeAired(anime: AnimeDetail, seed: MockEpisodeSeed): boolean {
  if (anime.airingStatus === 'NOT_YET_AIRED') return false;
  if (seed.airedDate != null && seed.airedDate > todayUtcIsoDate()) return false;
  return true;
}

function computeEpisodeCommunityScore(
  anime: AnimeDetail,
  seed: MockEpisodeSeed,
  userRating?: MockUserEpisodeRating,
): { communityScore: number | null; voteCount: number; confidenceLabel: EpisodeConfidenceLabel | null } {
  const voteCount = seed.seedVoteCount + (userRating ? 1 : 0);
  if (voteCount <= 0) {
    return { communityScore: null, voteCount: 0, confidenceLabel: null };
  }
  const sum = seed.seedVoteSum + (userRating ? userRating.score : 0);
  const prior = resolveEpisodePrior(anime);
  let raw = (sum + 5 * prior) / (voteCount + 5);
  raw = Math.max(1, Math.min(10, raw));
  const communityScore = roundHundredths(raw);
  const confidenceLabel: EpisodeConfidenceLabel =
    voteCount < 5 ? 'IN_CALIBRATION' : 'REPRESENTATIVE_SAMPLE';
  return { communityScore, voteCount, confidenceLabel };
}

function buildMockEpisodeItem(anime: AnimeDetail, seed: MockEpisodeSeed): AnimeEpisodeItem {
  const userRating = getCurrentUserEpisodeRating(anime.id, seed.episodeNumber);
  const agg = computeEpisodeCommunityScore(anime, seed, userRating);
  return {
    episodeNumber: seed.episodeNumber,
    title: seed.title,
    romanjiTitle: seed.romanjiTitle,
    airedDate: seed.airedDate,
    aired: isMockEpisodeAired(anime, seed),
    isFiller: seed.isFiller,
    isRecap: seed.isRecap,
    communityScore: agg.communityScore,
    voteCount: agg.voteCount,
    confidenceLabel: agg.confidenceLabel,
    externalScore: seed.externalScore,
    userScore: userRating ? userRating.score : null,
  };
}

function buildMockHeatmapCell(anime: AnimeDetail, seed: MockEpisodeSeed): AnimeEpisodeHeatmapCell {
  const item = buildMockEpisodeItem(anime, seed);
  return {
    episodeNumber: item.episodeNumber,
    title: item.title,
    aired: item.aired,
    isFiller: item.isFiller,
    isRecap: item.isRecap,
    communityScore: item.communityScore,
    voteCount: item.voteCount,
    confidenceLabel: item.confidenceLabel,
    externalScore: item.externalScore,
    userScore: item.userScore,
  };
}

function buildMockEpisodesOverview(
  anime: AnimeDetail,
  page: number,
  size: number,
): AnimeEpisodesOverviewResponse {
  const seeds = ensureMockEpisodes(anime);
  const items = seeds.map((seed) => buildMockEpisodeItem(anime, seed));
  const heatmap = seeds.map((seed) => buildMockHeatmapCell(anime, seed));

  let airedEpisodesCount = 0;
  let ratedEpisodesCount = 0;
  let highest: AnimeEpisodeItem | null = null;
  let lowest: AnimeEpisodeItem | null = null;

  for (const item of items) {
    if (item.aired) airedEpisodesCount++;
    if (item.voteCount > 0) ratedEpisodesCount++;
    if (item.communityScore == null) continue;
    if (
      highest == null ||
      item.communityScore > (highest.communityScore ?? 0) ||
      (item.communityScore === highest.communityScore && item.voteCount > highest.voteCount) ||
      (item.communityScore === highest.communityScore &&
        item.voteCount === highest.voteCount &&
        item.episodeNumber < highest.episodeNumber)
    ) {
      highest = item;
    }
    if (
      lowest == null ||
      item.communityScore < (lowest.communityScore ?? 0) ||
      (item.communityScore === lowest.communityScore && item.voteCount > lowest.voteCount) ||
      (item.communityScore === lowest.communityScore &&
        item.voteCount === lowest.voteCount &&
        item.episodeNumber < lowest.episodeNumber)
    ) {
      lowest = item;
    }
  }

  const summary: AnimeEpisodesSummary = {
    totalEpisodes: anime.totalEpisodes,
    knownEpisodesCount: items.length,
    airedEpisodesCount,
    ratedEpisodesCount,
    highestRatedEpisodeNumber: highest?.episodeNumber ?? null,
    highestRatedEpisodeScore: highest?.communityScore ?? null,
    lowestRatedEpisodeNumber: lowest?.episodeNumber ?? null,
    lowestRatedEpisodeScore: lowest?.communityScore ?? null,
    catalogDegraded: mockCatalogDegraded,
  };

  const safePage = Math.max(0, Math.floor(page));
  const safeSize = size <= 0 ? 25 : size;
  const totalElements = items.length;
  const totalPages = totalElements === 0 ? 0 : Math.ceil(totalElements / safeSize);
  const from = safePage * safeSize;
  const content = from >= totalElements ? [] : items.slice(from, from + safeSize);
  const pageResult: AnimeEpisodePage = {
    content,
    page: safePage,
    size: safeSize,
    totalElements,
    totalPages,
  };

  return { animeId: anime.id, summary, heatmap, page: pageResult };
}

function resolveFavoriteAnimeList(ids: string[]): AnimeSummary[] {
  const items: AnimeSummary[] = [];
  for (const id of ids) {
    const anime = findMockAnimeById(id);
    if (anime) items.push(anime);
  }
  return items;
}

function otherUserFavoriteKey(username: string): string {
  return `other:${username.toLowerCase()}`;
}

function profileRecentActivityFor(entries: AnimeEntryResponse[]): ProfileRecentActivityItem[] {
  return [...entries]
    .sort((a, b) => b.updatedAt.localeCompare(a.updatedAt))
    .slice(0, 5)
    .map((entry) => ({
      anime: entry.anime,
      status: entry.status,
      episodesWatched: entry.episodesWatched,
      rewatchCount: entry.rewatchCount,
      score: entry.score,
      updatedAt: entry.updatedAt,
    }));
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

const DISCORD_CODE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
const DISCORD_CODE_PATTERN = /^AMN-[A-Z0-9]{6,10}$/;
const DISCORD_SNOWFLAKE_PATTERN = /^[0-9]{17,20}$/;

function generateDiscordLinkCode(): string {
  let suffix = '';
  for (let i = 0; i < 6; i++) {
    suffix += DISCORD_CODE_ALPHABET[Math.floor(Math.random() * DISCORD_CODE_ALPHABET.length)];
  }
  return `AMN-${suffix}`;
}

export function setMockOnlyDiscordIdentity(onlyDiscord: boolean): void {
  discordOnlyIdentity = onlyDiscord;
}

export async function redeemMockDiscordLinkToken(
  code: string,
  discordUserId: string,
): Promise<{ userId: string; username: string; discordUserId: string; linkedAt: string }> {
  const normalizedCode = (code ?? '').trim().toUpperCase();
  if (!DISCORD_CODE_PATTERN.test(normalizedCode)) {
    throw new ApiError(422, 'INVALID_OR_EXPIRED_LINK_CODE', 'The Discord link code is invalid, expired, or already used.');
  }
  const normalizedDiscordId = (discordUserId ?? '').trim();
  if (!DISCORD_SNOWFLAKE_PATTERN.test(normalizedDiscordId)) {
    throw new ApiError(422, 'INVALID_DISCORD_USER_ID', 'Discord user ID must be a numeric snowflake between 17 and 20 digits.');
  }
  if (
    !discordActiveToken ||
    discordActiveToken.code !== normalizedCode ||
    discordActiveToken.expiresAtMs < Date.now()
  ) {
    throw new ApiError(422, 'INVALID_OR_EXPIRED_LINK_CODE', 'The Discord link code is invalid, expired, or already used.');
  }
  const linkedAt = nowIso();
  discordActiveToken = null;
  discordLinkState = { linked: true, discordUserId: normalizedDiscordId, linkedAt };
  return {
    userId: mockProfile.id,
    username: mockProfile.username ?? '',
    discordUserId: normalizedDiscordId,
    linkedAt,
  };
}

function allMockAnimeDetails(): AnimeDetail[] {
  return [...MOCK_ANIMES, ...mockCatalogStubs];
}

function findMockAnimeById(animeId: string): AnimeDetail | undefined {
  return allMockAnimeDetails().find((anime) => anime.id === animeId);
}

function findMockAnimeByMalId(malId: string): AnimeDetail | undefined {
  return allMockAnimeDetails().find((anime) => anime.externalIds.malId === malId);
}

function nextMockStubId(): string {
  const suffix = mockStubSequence.toString(16).padStart(12, '0');
  mockStubSequence++;
  return `01950000-0000-7000-8000-${suffix}`;
}

function normalizeMockMalId(raw?: string | null): string | null {
  if (raw == null) return null;
  const trimmed = raw.trim();
  if (!/^\d+$/.test(trimmed)) return null;
  return Number.parseInt(trimmed, 10) > 0 ? trimmed : null;
}

function parseMockInt(raw: string | null | undefined): number | null {
  if (raw == null) return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;
  if (!/^-?\d+$/.test(trimmed)) return null;
  const parsed = Number.parseInt(trimmed, 10);
  return Number.isNaN(parsed) ? null : parsed;
}

function stringOrNull(value: unknown): string | null {
  if (typeof value === 'string') {
    const trimmed = value.trim();
    return trimmed.length > 0 ? trimmed : null;
  }
  if (typeof value === 'number' && Number.isFinite(value)) {
    return String(value);
  }
  return null;
}

function numberOrNull(value: unknown): number | null {
  if (typeof value === 'number' && Number.isFinite(value)) return Math.trunc(value);
  if (typeof value === 'string') return parseMockInt(value);
  return null;
}

function firstNonEmptyValue(...values: Array<string | null>): string | null {
  for (const value of values) {
    if (value != null && value.length > 0) return value;
  }
  return null;
}

function decodeMockXmlEntities(value: string): string {
  return value
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&#x([0-9a-fA-F]+);/g, (_, hex: string) => String.fromCodePoint(Number.parseInt(hex, 16)))
    .replace(/&#(\d+);/g, (_, dec: string) => String.fromCodePoint(Number.parseInt(dec, 10)))
    .replace(/&amp;/g, '&');
}

function extractMockXmlTagText(block: string, tag: string): string | null {
  const regex = new RegExp(`<${tag}\\b[^>]*>([\\s\\S]*?)<\\/${tag}>`, 'i');
  const match = regex.exec(block);
  if (!match) return null;
  const raw = match[1];
  const cdataParts = Array.from(raw.matchAll(/<!\[CDATA\[([\s\S]*?)\]\]>/g)).map((item) => item[1]);
  const text = cdataParts.length > 0 ? cdataParts.join('') : decodeMockXmlEntities(raw.replace(/<[^>]+>/g, ''));
  const trimmed = text.trim();
  return trimmed.length > 0 ? trimmed : null;
}

interface RawMockMalImportRow {
  rowNumber: number;
  animeId?: string | null;
  malId?: string | null;
  anilistId?: string | null;
  title?: string | null;
  format?: string | null;
  totalEpisodes?: number | null;
  rawStatus?: string | null;
  watchedEpisodes?: number | null;
  score?: number | null;
  rewatchCount?: number | null;
  notes?: string | null;
  parseError?: string | null;
}

function parseMockMalXml(xml: string): RawMockMalImportRow[] {
  if (/<!(?:DOCTYPE|ENTITY)\b/i.test(xml)) {
    throw new ApiError(400, 'INVALID_IMPORT_FORMAT', 'Invalid or unsafe XML/JSON import file.');
  }
  if (!/<myanimelist\b[^>]*>/i.test(xml) || !/<\/myanimelist>/i.test(xml)) {
    throw new ApiError(400, 'INVALID_IMPORT_FORMAT', 'Expected <myanimelist> root element.');
  }
  const blocks = Array.from(xml.matchAll(/<anime\b[^>]*>([\s\S]*?)<\/anime>/gi)).map((match) => match[1]);
  if (blocks.length > MAX_IMPORT_ENTRIES) {
    throw new ApiError(422, 'IMPORT_LIMIT_EXCEEDED', 'Import payload exceeds the maximum of 2500 entries.');
  }
  return blocks.map((block, index) => ({
    rowNumber: index + 1,
    malId: extractMockXmlTagText(block, 'series_animedb_id'),
    title: extractMockXmlTagText(block, 'series_title'),
    format: extractMockXmlTagText(block, 'series_type'),
    totalEpisodes: parseMockInt(extractMockXmlTagText(block, 'series_episodes')),
    rawStatus: extractMockXmlTagText(block, 'my_status'),
    watchedEpisodes: parseMockInt(extractMockXmlTagText(block, 'my_watched_episodes')),
    score: parseMockInt(extractMockXmlTagText(block, 'my_score')),
    rewatchCount: parseMockInt(extractMockXmlTagText(block, 'my_times_watched')),
    notes: extractMockXmlTagText(block, 'my_comments'),
  }));
}

function parseMockMalJson(text: string): { rows: RawMockMalImportRow[]; errors: MalImportRowError[] } {
  let root: unknown;
  try {
    root = JSON.parse(text) as unknown;
  } catch {
    throw new ApiError(400, 'INVALID_IMPORT_FORMAT', 'Invalid or unsafe XML/JSON import file.');
  }
  let array: unknown[];
  if (Array.isArray(root)) {
    array = root;
  } else if (root !== null && typeof root === 'object') {
    const obj = root as Record<string, unknown>;
    if (Array.isArray(obj.items)) {
      array = obj.items;
    } else if (Array.isArray(obj.list)) {
      array = obj.list;
    } else {
      throw new ApiError(
        400,
        'INVALID_IMPORT_FORMAT',
        'Unsupported import file format. Expected MAL XML, XML.GZ, or portable JSON.',
      );
    }
  } else {
    throw new ApiError(
      400,
      'INVALID_IMPORT_FORMAT',
      'Unsupported import file format. Expected MAL XML, XML.GZ, or portable JSON.',
    );
  }
  if (array.length > MAX_IMPORT_ENTRIES) {
    throw new ApiError(422, 'IMPORT_LIMIT_EXCEEDED', 'Import payload exceeds the maximum of 2500 entries.');
  }

  const rows: RawMockMalImportRow[] = [];
  const errors: MalImportRowError[] = [];
  array.forEach((element, index) => {
    const rowNumber = index + 1;
    if (element === null || typeof element !== 'object' || Array.isArray(element)) {
      errors.push({ rowNumber, malId: null, title: null, reason: 'Import row must be a JSON object.' });
      return;
    }
    const obj = element as Record<string, unknown>;
    const externalIds =
      obj.externalIds !== null && typeof obj.externalIds === 'object'
        ? (obj.externalIds as Record<string, unknown>)
        : {};
    rows.push({
      rowNumber,
      animeId: stringOrNull(obj.animeId),
      malId: firstNonEmptyValue(stringOrNull(externalIds.malId), stringOrNull(obj.malId)),
      anilistId: firstNonEmptyValue(stringOrNull(externalIds.anilistId), stringOrNull(obj.anilistId)),
      title: firstNonEmptyValue(stringOrNull(obj.canonicalTitle), stringOrNull(obj.title)),
      format: stringOrNull(obj.format),
      totalEpisodes: numberOrNull(obj.totalEpisodes),
      rawStatus: stringOrNull(obj.status),
      watchedEpisodes: numberOrNull(obj.episodesWatched),
      score: numberOrNull(obj.score),
      rewatchCount: numberOrNull(obj.rewatchCount),
      notes: stringOrNull(obj.notes),
    });
  });
  return { rows, errors };
}

function mapMockWatchStatus(raw?: string | null): WatchStatus | null {
  if (raw == null || !raw.trim()) return null;
  const normalized = raw.trim().toLowerCase().replace(/_/g, '-').replace(/\s+/g, ' ');
  switch (normalized) {
    case 'watching':
    case '1':
      return 'WATCHING';
    case 'completed':
    case '2':
      return 'COMPLETED';
    case 'on-hold':
    case 'on hold':
    case '3':
      return 'ON_HOLD';
    case 'dropped':
    case '4':
      return 'DROPPED';
    case 'plan to watch':
    case 'planning':
    case '6':
      return 'PLANNING';
    default:
      return null;
  }
}

function parseMockAnimeFormat(raw?: string | null): AnimeFormat {
  if (raw == null || !raw.trim()) return 'TV';
  switch (raw.trim().toLowerCase()) {
    case 'movie':
    case 'film':
      return 'MOVIE';
    case 'ova':
      return 'OVA';
    case 'ona':
      return 'ONA';
    case 'special':
    case 'tv special':
      return 'SPECIAL';
    default:
      return 'TV';
  }
}

function formatToMal(format: AnimeFormat): string {
  switch (format) {
    case 'MOVIE':
      return 'Movie';
    case 'OVA':
      return 'OVA';
    case 'ONA':
      return 'ONA';
    case 'SPECIAL':
      return 'Special';
    default:
      return 'TV';
  }
}

function statusToMal(status: WatchStatus): string {
  switch (status) {
    case 'WATCHING':
      return 'Watching';
    case 'COMPLETED':
      return 'Completed';
    case 'ON_HOLD':
      return 'On-Hold';
    case 'DROPPED':
      return 'Dropped';
    default:
      return 'Plan to Watch';
  }
}

function escapeMockXmlText(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;');
}

function mockCdata(value: string): string {
  return `<![CDATA[${value.replace(/]]>/g, ']]]]><![CDATA[>')}]]>`;
}

function serializeMockMalXml(username: string, items: PortableAnimeListItem[]): string {
  let watching = 0;
  let completed = 0;
  let onHold = 0;
  let dropped = 0;
  let planning = 0;
  for (const item of items) {
    if (item.status === 'WATCHING') watching++;
    else if (item.status === 'COMPLETED') completed++;
    else if (item.status === 'ON_HOLD') onHold++;
    else if (item.status === 'DROPPED') dropped++;
    else if (item.status === 'PLANNING') planning++;
  }

  const lines: string[] = [];
  lines.push('<?xml version="1.0" encoding="UTF-8"?>');
  lines.push('<myanimelist>');
  lines.push('  <myinfo>');
  lines.push(`    <user_name>${escapeMockXmlText(username)}</user_name>`);
  lines.push('    <user_export_type>1</user_export_type>');
  lines.push(`    <user_total_anime>${items.length}</user_total_anime>`);
  lines.push(`    <user_total_watching>${watching}</user_total_watching>`);
  lines.push(`    <user_total_completed>${completed}</user_total_completed>`);
  lines.push(`    <user_total_onhold>${onHold}</user_total_onhold>`);
  lines.push(`    <user_total_dropped>${dropped}</user_total_dropped>`);
  lines.push(`    <user_total_plantowatch>${planning}</user_total_plantowatch>`);
  lines.push('  </myinfo>');

  for (const item of items) {
    const rawMalId = item.externalIds?.malId ?? null;
    const numericMalId = rawMalId && /^\d+$/.test(rawMalId) ? rawMalId : '0';
    lines.push('  <anime>');
    lines.push(`    <series_animedb_id>${numericMalId}</series_animedb_id>`);
    lines.push(`    <series_title>${mockCdata(item.canonicalTitle)}</series_title>`);
    lines.push(`    <series_type>${formatToMal(item.format)}</series_type>`);
    lines.push(`    <series_episodes>${item.totalEpisodes ?? 0}</series_episodes>`);
    lines.push(`    <my_watched_episodes>${item.episodesWatched}</my_watched_episodes>`);
    lines.push(`    <my_score>${item.score ?? 0}</my_score>`);
    lines.push(`    <my_status>${statusToMal(item.status)}</my_status>`);
    lines.push(`    <my_times_watched>${item.rewatchCount}</my_times_watched>`);
    lines.push(`    <my_comments>${mockCdata(item.notes ?? '')}</my_comments>`);
    lines.push('    <update_on_import>1</update_on_import>');
    lines.push('  </anime>');
  }
  lines.push('</myanimelist>');
  return `${lines.join('\n')}\n`;
}

function buildMockPortableItems(): PortableAnimeListItem[] {
  const items: PortableAnimeListItem[] = mockEntries.map((entry) => {
    const detail = findMockAnimeById(entry.anime.id);
    const externalIds: ExternalIds = detail?.externalIds ?? { anilistId: null, malId: null };
    return {
      animeId: entry.anime.id,
      canonicalTitle: entry.anime.canonicalTitle,
      format: entry.anime.format,
      totalEpisodes: entry.anime.totalEpisodes,
      externalIds,
      status: entry.status,
      episodesWatched: entry.episodesWatched,
      rewatchCount: entry.rewatchCount,
      score: entry.score,
      notes: entry.notes,
      updatedAt: entry.updatedAt,
    };
  });
  return items.sort((a, b) => {
    const byDate = b.updatedAt.localeCompare(a.updatedAt);
    if (byDate !== 0) return byDate;
    return a.canonicalTitle.localeCompare(b.canonicalTitle, undefined, { sensitivity: 'base' });
  });
}

function isMockGzipPayload(filename: string, rawBytes: Uint8Array): boolean {
  const magic = rawBytes.length >= 2 && rawBytes[0] === 0x1f && rawBytes[1] === 0x8b;
  const gzExtension = filename.toLowerCase().endsWith('.gz');
  return magic || gzExtension;
}

async function inflateMockGzipBytes(rawBytes: Uint8Array): Promise<Uint8Array> {
  try {
    const stream = new Blob([rawBytes as unknown as BlobPart])
      .stream()
      .pipeThrough(new DecompressionStream('gzip'));
    const buffer = await new Response(stream).arrayBuffer();
    return new Uint8Array(buffer);
  } catch {
    throw new ApiError(400, 'INVALID_IMPORT_FORMAT', 'Invalid or unreadable GZIP import file.');
  }
}

async function runMockMalImport(file: File | Blob, onConflict: ImportConflictPolicy): Promise<MalImportReport> {
  const filename = typeof (file as File).name === 'string' ? (file as File).name : '';
  const rawBytes = new Uint8Array(await file.arrayBuffer());
  if (rawBytes.length === 0) {
    throw new ApiError(422, 'EMPTY_IMPORT_FILE', 'Uploaded import file is empty.');
  }
  if (rawBytes.length > MAX_IMPORT_FILE_BYTES) {
    throw new ApiError(422, 'IMPORT_FILE_TOO_LARGE', 'Import file exceeds the 5 MB maximum size.');
  }
  const payloadBytes = isMockGzipPayload(filename, rawBytes) ? await inflateMockGzipBytes(rawBytes) : rawBytes;
  if (payloadBytes.length > MAX_IMPORT_DECOMPRESSED_BYTES) {
    throw new ApiError(
      422,
      'IMPORT_DECOMPRESSED_LIMIT_EXCEEDED',
      'Decompressed GZIP payload exceeds the 15 MB safety limit.',
    );
  }

  const text = new TextDecoder('utf-8').decode(payloadBytes).replace(/^\uFEFF/, '');
  const firstChar = text.trimStart().charAt(0);
  let rows: RawMockMalImportRow[];
  const errors: MalImportRowError[] = [];

  if (firstChar === '{' || firstChar === '[') {
    const parsed = parseMockMalJson(text);
    rows = parsed.rows;
    errors.push(...parsed.errors);
  } else if (firstChar === '<') {
    rows = parseMockMalXml(text);
  } else {
    throw new ApiError(
      400,
      'INVALID_IMPORT_FORMAT',
      'Unsupported import file format. Expected MAL XML, XML.GZ, or portable JSON.',
    );
  }

  const policy: ImportConflictPolicy = onConflict ?? 'SKIP';
  const existingByAnimeId = new Map<string, AnimeEntryResponse>();
  for (const entry of mockEntries) {
    existingByAnimeId.set(entry.anime.id, entry);
  }

  const adjustments: MalImportAdjustment[] = [];
  let imported = 0;
  let updated = 0;
  let skippedExisting = 0;
  let adjustedByDomainRules = 0;
  let unlinkedStubsCreated = 0;

  for (const row of rows) {
    if (row.parseError) {
      errors.push({
        rowNumber: row.rowNumber,
        malId: row.malId ?? null,
        title: row.title ?? null,
        reason: row.parseError,
      });
      continue;
    }

    const normalizedMalId = normalizeMockMalId(row.malId);
    let anime = normalizedMalId ? findMockAnimeByMalId(normalizedMalId) : undefined;
    if (!anime && row.animeId) {
      anime = findMockAnimeById(row.animeId);
    }
    if (!anime && row.anilistId) {
      anime = allMockAnimeDetails().find((item) => item.externalIds.anilistId === row.anilistId);
    }
    if (!anime && normalizedMalId == null && row.title) {
      const lowered = row.title.toLowerCase();
      anime = allMockAnimeDetails().find((item) => item.canonicalTitle.toLowerCase() === lowered);
    }

    if (!anime) {
      if (normalizedMalId == null) {
        errors.push({
          rowNumber: row.rowNumber,
          malId: row.malId ?? null,
          title: row.title ?? null,
          reason: 'Missing or invalid MAL identifier.',
        });
        continue;
      }
      if (!row.title || !row.title.trim()) {
        errors.push({
          rowNumber: row.rowNumber,
          malId: row.malId ?? null,
          title: row.title ?? null,
          reason: 'Missing title required to create an UNLINKED local stub.',
        });
        continue;
      }
      const totalEpisodes = row.totalEpisodes != null && row.totalEpisodes > 0 ? row.totalEpisodes : null;
      const stub: AnimeDetail = {
        id: nextMockStubId(),
        canonicalTitle: row.title.trim(),
        englishTitle: null,
        format: parseMockAnimeFormat(row.format),
        totalEpisodes,
        durationMinutes: null,
        airingStatus: totalEpisodes !== null ? 'FINISHED' : 'AIRING',
        season: null,
        seasonYear: null,
        startDate: null,
        coverImageUrl: null,
        globalScore: null,
        amaneScore: null,
        amaneScoreCount: 0,
        genres: [],
        studios: [],
        externalIds: { anilistId: row.anilistId ?? null, malId: normalizedMalId },
        rewatchMetric: { rewatchIndex: null, completedCount: 0, confidenceLabel: null },
        sequels: [],
      };
      mockCatalogStubs.push(stub);
      unlinkedStubsCreated++;
      anime = stub;
    }

    const initialStatus = mapMockWatchStatus(row.rawStatus);
    if (!initialStatus) {
      errors.push({
        rowNumber: row.rowNumber,
        malId: row.malId ?? null,
        title: row.title ?? null,
        reason: `Unknown or missing MAL status: ${row.rawStatus ?? ''}`,
      });
      continue;
    }

    const rawScore = row.score ?? null;
    if (rawScore != null && (rawScore < 0 || rawScore > 10)) {
      errors.push({
        rowNumber: row.rowNumber,
        malId: row.malId ?? null,
        title: row.title ?? null,
        reason: 'Score must be between 0 and 10.',
      });
      continue;
    }
    const score = rawScore == null || rawScore === 0 ? null : rawScore;

    const existing = existingByAnimeId.get(anime.id);
    if (existing && policy === 'SKIP') {
      skippedExisting++;
      continue;
    }

    const title = anime.canonicalTitle;
    const reportedMalId = normalizedMalId ?? row.malId ?? null;
    const rowAdjustments: MalImportAdjustment[] = [];
    let mappedStatus: WatchStatus = initialStatus;

    if (mappedStatus === 'COMPLETED' && (anime.airingStatus !== 'FINISHED' || anime.totalEpisodes === null)) {
      mappedStatus = 'WATCHING';
      rowAdjustments.push({
        malId: reportedMalId,
        title,
        ruleCode: 'RN-040',
        detail: 'Adjusted status from COMPLETED to WATCHING because the anime is not FINISHED or lacks confirmed totalEpisodes.',
      });
    }

    let episodes = row.watchedEpisodes == null ? 0 : row.watchedEpisodes;
    if (episodes < 0) {
      episodes = 0;
      rowAdjustments.push({
        malId: reportedMalId,
        title,
        ruleCode: 'RN-002',
        detail: 'Normalized negative watched episodes to 0.',
      });
    }
    if (anime.totalEpisodes !== null && episodes > anime.totalEpisodes) {
      episodes = anime.totalEpisodes;
      rowAdjustments.push({
        malId: reportedMalId,
        title,
        ruleCode: 'RN-002',
        detail: `Clamped watched episodes to totalEpisodes (${anime.totalEpisodes}).`,
      });
    }

    if (mappedStatus === 'COMPLETED') {
      const completedEpisodes = anime.totalEpisodes === null ? episodes : anime.totalEpisodes;
      if (episodes !== completedEpisodes) {
        episodes = completedEpisodes;
        rowAdjustments.push({
          malId: reportedMalId,
          title,
          ruleCode: 'RN-042',
          detail: 'Aligned watched episodes to totalEpisodes for COMPLETED entry.',
        });
      }
    } else if (
      anime.airingStatus === 'FINISHED' &&
      anime.totalEpisodes !== null &&
      episodes === anime.totalEpisodes
    ) {
      mappedStatus = 'COMPLETED';
      rowAdjustments.push({
        malId: reportedMalId,
        title,
        ruleCode: 'RN-003',
        detail: 'Transitioned status to COMPLETED because watched episodes reached totalEpisodes.',
      });
    }

    let rewatches = row.rewatchCount == null ? 0 : Math.max(0, row.rewatchCount);
    if (anime.airingStatus !== 'FINISHED' || anime.totalEpisodes === null) {
      if (rewatches > 0) {
        rewatches = 0;
        rowAdjustments.push({
          malId: reportedMalId,
          title,
          ruleCode: 'RN-035',
          detail: 'Reset rewatch count to 0 because the anime is not FINISHED or lacks confirmed totalEpisodes.',
        });
      }
    }

    let notes = row.notes ?? null;
    if (notes != null) {
      if (notes.trim().length === 0) {
        notes = null;
      } else if (notes.length > 500) {
        notes = notes.slice(0, 500);
        rowAdjustments.push({
          malId: reportedMalId,
          title,
          ruleCode: 'RN-025',
          detail: 'Truncated personal notes to 500 characters.',
        });
      }
    }

    if (rowAdjustments.length > 0) {
      adjustedByDomainRules++;
      adjustments.push(...rowAdjustments);
    }

    if (existing) {
      const saved: AnimeEntryResponse = {
        ...existing,
        status: mappedStatus,
        episodesWatched: episodes,
        rewatchCount: rewatches,
        rewatchActive: false,
        score,
        notes,
        updatedAt: nowIso(),
      };
      mockEntries = mockEntries.map((entry) => (entry.anime.id === existing.anime.id ? saved : entry));
      existingByAnimeId.set(anime.id, saved);
      updated++;
    } else {
      const created: AnimeEntryResponse = {
        id: `entry-import-${Date.now()}-${mockImportEntrySequence++}`,
        anime,
        status: mappedStatus,
        episodesWatched: episodes,
        rewatchCount: rewatches,
        rewatchActive: false,
        score,
        notes,
        updatedAt: nowIso(),
      };
      mockEntries = [created, ...mockEntries];
      existingByAnimeId.set(anime.id, created);
      imported++;
    }
  }

  return {
    totalProcessed: rows.length,
    imported,
    updated,
    skippedExisting,
    adjustedByDomainRules,
    unlinkedStubsCreated,
    adjustments,
    errors,
  };
}

async function runMockMalExport(format: MalExportFormat): Promise<ExportedMalListFile> {
  const items = buildMockPortableItems();
  const payload: PortableAnimeListExport = {
    exportedAt: nowIso(),
    username: mockProfile.username ?? 'usuario',
    totalEntries: items.length,
    items,
  };
  if (format === 'mal-json') {
    return {
      filename: 'amane-animelist.json',
      contentType: 'application/json',
      content: JSON.stringify(payload, null, 2),
    };
  }
  return {
    filename: 'amane-animelist.xml',
    contentType: 'application/xml',
    content: serializeMockMalXml(payload.username, items),
  };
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
    const favoriteItems: NonNullable<UserDataExport['favorites']> = [];
    const favoriteIds = mockFavorites[SELF_FAVORITES_KEY] ?? [];
    favoriteIds.forEach((animeId, index) => {
      const detail = findMockAnimeById(animeId);
      if (detail) {
        favoriteItems.push({
          displayOrder: index + 1,
          animeId: detail.id,
          canonicalTitle: detail.canonicalTitle,
          externalIds: detail.externalIds,
        });
      }
    });

    const episodeRatings: NonNullable<UserDataExport['episodeRatings']> = [];
    for (const [animeId, ratingsByEpisode] of mockEpisodeRatings.entries()) {
      const detail = findMockAnimeById(animeId);
      const canonicalTitle = detail?.canonicalTitle ?? animeId;
      for (const [episodeNumber, rating] of ratingsByEpisode.entries()) {
        episodeRatings.push({
          animeId,
          canonicalTitle,
          episodeNumber,
          score: rating.score,
          updatedAt: rating.updatedAt,
        });
      }
    }
    episodeRatings.sort((a, b) =>
      a.canonicalTitle.localeCompare(b.canonicalTitle) || a.episodeNumber - b.episodeNumber,
    );

    return {
      exportedAt: nowIso(),
      profile: { ...mockProfile },
      notificationPreferences: { ...mockPrefs },
      list: mockEntries.map((e) => {
        const detail = findMockAnimeById(e.anime.id);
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
      favorites: favoriteItems,
      episodeRatings,
    };
  },

  async searchAnimes(params: { q?: string; format?: AnimeFormat; genre?: string }): Promise<AnimeSearchPage> {
    let list = allMockAnimeDetails();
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
    let list = allMockAnimeDetails();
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
    const found = findMockAnimeById(animeId);
    if (!found) throw new ApiError(404, 'ANIME_NOT_FOUND', 'Anime no encontrado.');
    return found;
  },

  async getAnimeEpisodes(
    animeId: string,
    page = 0,
    size = 25,
  ): Promise<AnimeEpisodesOverviewResponse> {
    const anime = findMockAnimeById(animeId);
    if (!anime) throw new ApiError(404, 'ANIME_NOT_FOUND', 'Anime no encontrado.');
    return buildMockEpisodesOverview(anime, page, size);
  },

  async rateAnimeEpisode(
    animeId: string,
    episodeNumber: number,
    score: number,
  ): Promise<AnimeEpisodeItem> {
    if (!Number.isInteger(score) || score < 1 || score > 10) {
      throw new ApiError(422, 'INVALID_EPISODE_SCORE', 'La nota del episodio debe estar entre 1 y 10 (RN-004).');
    }
    if (!Number.isInteger(episodeNumber) || episodeNumber < 1) {
      throw new ApiError(422, 'EPISODE_OUT_OF_RANGE', 'El número de episodio debe ser mayor o igual a 1.');
    }
    const anime = findMockAnimeById(animeId);
    if (!anime) throw new ApiError(404, 'ANIME_NOT_FOUND', 'Anime no encontrado.');
    if (anime.airingStatus === 'NOT_YET_AIRED') {
      throw new ApiError(422, 'EPISODE_NOT_YET_AIRED', 'Esta obra todavía no se estrenó (RN-044).');
    }
    if (anime.totalEpisodes != null && episodeNumber > anime.totalEpisodes) {
      throw new ApiError(422, 'EPISODE_OUT_OF_RANGE', 'El episodio supera el total de la obra (RN-044).');
    }
    const seeds = ensureMockEpisodes(anime);
    const seed = seeds.find((item) => item.episodeNumber === episodeNumber);
    if (!seed) {
      if (anime.airingStatus === 'AIRING') {
        throw new ApiError(422, 'EPISODE_NOT_YET_AIRED', 'Este episodio todavía no se emitió (RN-044).');
      }
      throw new ApiError(422, 'EPISODE_OUT_OF_RANGE', 'El episodio no existe para esta obra (RN-044).');
    }
    if (!isMockEpisodeAired(anime, seed)) {
      throw new ApiError(422, 'EPISODE_NOT_YET_AIRED', 'Este episodio todavía no se emitió (RN-044).');
    }
    let ratingMap = mockEpisodeRatings.get(animeId);
    if (!ratingMap) {
      ratingMap = new Map<number, MockUserEpisodeRating>();
      mockEpisodeRatings.set(animeId, ratingMap);
    }
    ratingMap.set(episodeNumber, { score, updatedAt: nowIso() });
    return buildMockEpisodeItem(anime, seed);
  },

  async deleteAnimeEpisodeRating(animeId: string, episodeNumber: number): Promise<AnimeEpisodeItem> {
    if (!Number.isInteger(episodeNumber) || episodeNumber < 1) {
      throw new ApiError(422, 'EPISODE_OUT_OF_RANGE', 'El número de episodio debe ser mayor o igual a 1.');
    }
    const anime = findMockAnimeById(animeId);
    if (!anime) throw new ApiError(404, 'ANIME_NOT_FOUND', 'Anime no encontrado.');
    const seeds = ensureMockEpisodes(anime);
    const seed = seeds.find((item) => item.episodeNumber === episodeNumber);
    if (!seed) throw new ApiError(404, 'EPISODE_NOT_FOUND', `Episodio no encontrado: ${episodeNumber}.`);
    mockEpisodeRatings.get(animeId)?.delete(episodeNumber);
    return buildMockEpisodeItem(anime, seed);
  },

  async getMyFavoriteAnimes(): Promise<FavoriteAnimesResponse> {
    return { items: resolveFavoriteAnimeList(mockFavorites[SELF_FAVORITES_KEY] ?? []) };
  },

  async updateMyFavoriteAnimes(animeIds: string[]): Promise<FavoriteAnimesResponse> {
    if (!Array.isArray(animeIds)) {
      throw new ApiError(422, 'INVALID_FAVORITE_LIST', 'animeIds no puede ser nulo (RN-046).');
    }
    if (animeIds.length > 5) {
      throw new ApiError(422, 'FAVORITES_LIMIT_EXCEEDED', 'Podés elegir como máximo 5 animes favoritos (RN-046).');
    }
    const seen = new Set<string>();
    for (const animeId of animeIds) {
      if (typeof animeId !== 'string' || seen.has(animeId)) {
        throw new ApiError(422, 'DUPLICATE_FAVORITE_ANIME', 'La lista de favoritos no puede contener duplicados (RN-046).');
      }
      seen.add(animeId);
    }
    const resolved: AnimeSummary[] = [];
    for (const animeId of animeIds) {
      const anime = findMockAnimeById(animeId);
      if (!anime) throw new ApiError(404, 'ANIME_NOT_FOUND', `Anime no encontrado: ${animeId}.`);
      resolved.push(anime);
    }
    mockFavorites[SELF_FAVORITES_KEY] = [...animeIds];
    return { items: resolved };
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
      const selfFavorites = resolveFavoriteAnimeList(mockFavorites[SELF_FAVORITES_KEY] ?? []);
      return {
        username: mockProfile.username,
        bio: mockProfile.bio,
        listVisibility: mockProfile.listVisibility,
        createdAt: mockProfile.createdAt,
        canViewContent: true,
        stats: computeMockStats(mockEntries),
        favorites: selfFavorites,
        recentActivity: profileRecentActivityFor(mockEntries),
        socialContext: {
          relationship: 'SELF',
          friendshipId: null,
          compatibilityPercent: null,
          sharedAnimesCount: 0,
        },
      };
    }
    const target = MOCK_OTHER_USERS.find((u) => u.username.toLowerCase() === username.toLowerCase());
    if (!target) {
      throw new ApiError(404, 'USER_NOT_FOUND', 'Usuario no encontrado.');
    }
    const acceptedFriendship = mockFriendships.find(
      (f) => f.status === 'ACCEPTED' && f.friendUsername.toLowerCase() === target.username.toLowerCase(),
    );
    const pendingFriendship = mockFriendships.find(
      (f) => f.status === 'PENDING' && f.friendUsername.toLowerCase() === target.username.toLowerCase(),
    );
    const areFriends = Boolean(acceptedFriendship);
    let relationship: ProfileSocialRelationship = 'NONE';
    if (areFriends) {
      relationship = 'FRIENDS';
    } else if (pendingFriendship) {
      relationship =
        pendingFriendship.direction === 'OUTGOING' ? 'PENDING_OUTGOING' : 'PENDING_INCOMING';
    }
    const friendshipId =
      relationship === 'NONE'
        ? null
        : relationship === 'FRIENDS'
          ? acceptedFriendship?.id ?? null
          : pendingFriendship?.id ?? null;

    const canViewContent =
      target.listVisibility === 'PUBLIC' || (target.listVisibility === 'FRIENDS_ONLY' && areFriends);
    if (!canViewContent) {
      const hiddenContext: ProfileSocialContext = {
        relationship,
        friendshipId,
        compatibilityPercent: null,
        sharedAnimesCount: 0,
      };
      return {
        username: target.username,
        bio: target.bio,
        listVisibility: target.listVisibility,
        createdAt: target.createdAt,
        canViewContent: false,
        stats: emptyMockStats(),
        favorites: [],
        recentActivity: [],
        socialContext: hiddenContext,
      };
    }

    const compatibility = computeMockCompatibility(mockEntries, target.entries);
    return {
      username: target.username,
      bio: target.bio,
      listVisibility: target.listVisibility,
      createdAt: target.createdAt,
      canViewContent: true,
      stats: computeMockStats(target.entries),
      favorites: resolveFavoriteAnimeList(mockFavorites[otherUserFavoriteKey(target.username)] ?? []),
      recentActivity: profileRecentActivityFor(target.entries),
      socialContext: {
        relationship,
        friendshipId,
        compatibilityPercent: compatibility.compatibilityPercent,
        sharedAnimesCount: compatibility.sharedAnimesCount,
      },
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

  async getDiscordLinkStatus(): Promise<DiscordLinkStatusResponse> {
    return { ...discordLinkState };
  },

  async generateDiscordLinkToken(): Promise<DiscordLinkTokenResponse> {
    const ttlSeconds = 600;
    const now = Date.now();
    let code = generateDiscordLinkCode();
    while (discordActiveToken?.code === code) {
      code = generateDiscordLinkCode();
    }
    const expiresAtMs = now + ttlSeconds * 1000;
    discordActiveToken = { code, expiresAtMs };
    return { code, expiresAt: new Date(expiresAtMs).toISOString(), ttlSeconds };
  },

  async unlinkDiscordAccount(): Promise<void> {
    if (!discordLinkState.linked) {
      throw new ApiError(404, 'DISCORD_LINK_NOT_FOUND', 'No Discord account is linked to this profile.');
    }
    if (discordOnlyIdentity) {
      throw new ApiError(422, 'CANNOT_UNLINK_LAST_IDENTITY', 'Cannot unlink Discord because it is your only sign-in method.');
    }
    discordLinkState = { linked: false, discordUserId: null, linkedAt: null };
    discordActiveToken = null;
  },

  async importMalAnimeList(file: File | Blob, onConflict: ImportConflictPolicy = 'SKIP'): Promise<MalImportReport> {
    return runMockMalImport(file, onConflict);
  },

  async exportMyAnimeList(format: MalExportFormat = 'mal-xml'): Promise<ExportedMalListFile> {
    return runMockMalExport(format);
  },
};
