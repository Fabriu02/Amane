export type AccountStatus = 'PENDING_ONBOARDING' | 'ACTIVE' | 'PENDING_DELETION' | 'DELETED';
export type Visibility = 'PUBLIC' | 'FRIENDS_ONLY' | 'PRIVATE';
export type AnimeFormat = 'TV' | 'MOVIE' | 'OVA' | 'ONA' | 'SPECIAL';
export type AiringStatus = 'AIRING' | 'FINISHED' | 'NOT_YET_AIRED';
export type AnimeSeason = 'WINTER' | 'SPRING' | 'SUMMER' | 'FALL';
export type WatchStatus = 'PLANNING' | 'WATCHING' | 'COMPLETED' | 'ON_HOLD' | 'DROPPED';
export type ProgressMode = 'INCREMENT' | 'DECREMENT' | 'SET';
export type FriendshipStatus = 'PENDING' | 'ACCEPTED';
export type FriendshipFilter = 'ACCEPTED' | 'PENDING_INCOMING' | 'PENDING_OUTGOING';
export type RecommendationStatus = 'PENDING' | 'ACCEPTED' | 'DISMISSED';
export type RecommendationDirection = 'RECEIVED' | 'SENT';
export type NotificationType =
  | 'FRIEND_REQUEST_RECEIVED'
  | 'FRIEND_REQUEST_ACCEPTED'
  | 'RECOMMENDATION_RECEIVED'
  | 'SEQUEL_AIRING_ALERT';
export type RelationType = 'SEQUEL' | 'SPIN_OFF' | 'SIDE_STORY';

export interface ProblemDetail {
  type?: string;
  title?: string;
  status: number;
  detail: string;
  instance?: string;
  errorCode: string;
  timestamp?: string;
  fieldErrors?: Record<string, string>;
  retryAfter?: number;
}

export interface CurrentUserProfile {
  id: string;
  username: string | null;
  email: string | null;
  accountStatus: AccountStatus;
  bio: string | null;
  listVisibility: Visibility;
  notesVisibility: Visibility;
  createdAt: string;
  lastLoginAt: string | null;
  scheduledDeletionAt: string | null;
}

export interface ScoreBucketItem {
  score: number;
  count: number;
}

export interface GenreStatItem {
  genre: string;
  count: number;
  minutesWatched: number;
  meanScore: number | null;
}

export interface StudioStatItem {
  studio: string;
  count: number;
  meanScore: number | null;
}

export interface FormatStatItem {
  format: AnimeFormat;
  count: number;
  minutesWatched: number;
}

export interface ReleaseDecadeStatItem {
  decade: string;
  count: number;
  meanScore: number | null;
}

export interface UserTrackerStats {
  totalEntries: number;
  watchingCount: number;
  completedCount: number;
  planningCount: number;
  totalEpisodesWatched: number;
  totalRewatches: number;
  meanScore: number | null;
  onHoldCount?: number;
  droppedCount?: number;
  scoredEntriesCount?: number;
  totalMinutesWatched?: number;
  completionRatePercent?: number | null;
  scoreDistribution?: ScoreBucketItem[];
  topGenres?: GenreStatItem[];
  topStudios?: StudioStatItem[];
  formatBreakdown?: FormatStatItem[];
  releaseYearBreakdown?: ReleaseDecadeStatItem[];
}

export type ProfileSocialRelationship =
  | 'SELF'
  | 'NONE'
  | 'FRIENDS'
  | 'PENDING_OUTGOING'
  | 'PENDING_INCOMING';

export interface ProfileSocialContext {
  relationship: ProfileSocialRelationship;
  friendshipId: string | null;
  compatibilityPercent: number | null;
  sharedAnimesCount: number;
}

export interface ProfileRecentActivityItem {
  anime: AnimeSummary;
  status: WatchStatus;
  episodesWatched: number;
  rewatchCount: number;
  score: number | null;
  updatedAt: string;
}

export interface PublicUserProfile {
  username: string;
  bio: string | null;
  listVisibility: Visibility;
  createdAt: string;
  canViewContent?: boolean;
  stats: UserTrackerStats;
  favorites?: AnimeSummary[];
  recentActivity?: ProfileRecentActivityItem[];
  socialContext?: ProfileSocialContext;
}

export interface FavoriteAnimesResponse {
  items: AnimeSummary[];
}

export interface NotificationPreferences {
  emailRecommendations: boolean;
  emailFriendRequests: boolean;
  emailSequels: boolean;
}

export interface ExternalIds {
  anilistId: string | null;
  malId: string | null;
}

export interface RewatchMetric {
  rewatchIndex: number | null;
  completedCount: number;
  confidenceLabel: 'IN_CALIBRATION' | 'REPRESENTATIVE_SAMPLE' | null;
}

export interface AmaneScoreMetric {
  amaneScore: number | null;
  voteCount: number;
  confidenceLabel: 'IN_CALIBRATION' | 'REPRESENTATIVE_SAMPLE' | null;
}

export interface AnimeSummary {
  id: string;
  canonicalTitle: string;
  englishTitle?: string | null;
  format: AnimeFormat;
  totalEpisodes: number | null;
  durationMinutes: number | null;
  airingStatus: AiringStatus;
  season: AnimeSeason | null;
  seasonYear: number | null;
  coverImageUrl: string | null;
  globalScore: number | null;
  amaneScore?: number | null;
  amaneScoreCount?: number;
  genres?: string[];
}

export interface AnimeDetail extends AnimeSummary {
  startDate: string | null;
  genres: string[];
  studios: string[];
  externalIds: ExternalIds;
  rewatchMetric: RewatchMetric;
  amaneMetric?: AmaneScoreMetric;
  sequels: AnimeSummary[];
}

export type EpisodeConfidenceLabel = 'IN_CALIBRATION' | 'REPRESENTATIVE_SAMPLE';

export interface AnimeEpisodeItem {
  episodeNumber: number;
  title: string | null;
  romanjiTitle: string | null;
  airedDate: string | null;
  aired: boolean;
  isFiller: boolean;
  isRecap: boolean;
  communityScore: number | null;
  voteCount: number;
  confidenceLabel: EpisodeConfidenceLabel | null;
  externalScore: number | null;
  userScore: number | null;
}

export interface AnimeEpisodeHeatmapCell {
  episodeNumber: number;
  title: string | null;
  aired: boolean;
  isFiller: boolean;
  isRecap: boolean;
  communityScore: number | null;
  voteCount: number;
  confidenceLabel: EpisodeConfidenceLabel | null;
  externalScore: number | null;
  userScore: number | null;
}

export interface AnimeEpisodesSummary {
  totalEpisodes: number | null;
  knownEpisodesCount: number;
  airedEpisodesCount: number;
  ratedEpisodesCount: number;
  highestRatedEpisodeNumber: number | null;
  highestRatedEpisodeScore: number | null;
  lowestRatedEpisodeNumber: number | null;
  lowestRatedEpisodeScore: number | null;
  catalogDegraded: boolean;
}

export interface AnimeEpisodePage {
  content: AnimeEpisodeItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AnimeEpisodesOverviewResponse {
  animeId: string;
  summary: AnimeEpisodesSummary;
  heatmap: AnimeEpisodeHeatmapCell[];
  page: AnimeEpisodePage;
}

export interface AnimeSearchPage {
  content: AnimeSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  catalogDegraded: boolean;
}

export interface CatalogFeedResponse {
  items: AnimeSummary[];
  catalogDegraded: boolean;
}

export interface SeasonalFeedResponse extends CatalogFeedResponse {
  season: AnimeSeason;
  seasonYear: number;
}

export interface CommunityTopResponse {
  items: AnimeSummary[];
}

export interface CatalogSuggestResponse {
  items: AnimeSummary[];
}

export interface CatalogGenresResponse {
  items: string[];
}

export interface AnimeListFilterParams {
  status?: WatchStatus;
  genre?: string;
  q?: string;
}

export interface AnimeEntryResponse {
  id: string;
  anime: AnimeSummary;
  status: WatchStatus;
  episodesWatched: number;
  rewatchCount: number;
  rewatchActive: boolean;
  score: number | null;
  notes: string | null;
  updatedAt: string;
}

export interface AnimeEntryPage {
  content: AnimeEntryResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface FriendshipResponse {
  id: string;
  friendUserId: string;
  friendUsername: string;
  status: FriendshipStatus;
  createdAt: string;
}

export interface FriendshipPage {
  content: FriendshipResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface BlockedUserResponse {
  userId: string;
  username: string;
  blockedAt: string;
}

export interface RecommendationResponse {
  id: string;
  senderUsername: string | null;
  recipientUsername: string;
  anime: AnimeSummary;
  reason: string;
  status: RecommendationStatus;
  sentAt: string;
}

export interface RecommendationPage {
  content: RecommendationResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface DiscoveryItem {
  anime: AnimeSummary;
  explanation: string;
}

export interface DiscoveryResponse {
  coldStart: boolean;
  items: DiscoveryItem[];
}

export interface SequelAlertItem {
  followedAnime: AnimeSummary;
  sequelAnime: AnimeSummary;
  relationType: RelationType;
}

export interface SequelAlertPage {
  content: SequelAlertItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface NotificationItem {
  id: string;
  type: NotificationType;
  title: string;
  message: string;
  actionUrl: string;
  read: boolean;
  createdAt: string;
}

export interface NotificationPage {
  content: NotificationItem[];
  unreadCount: number;
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface UserDataExport {
  exportedAt: string;
  profile: CurrentUserProfile;
  notificationPreferences: NotificationPreferences;
  list: Array<{
    animeId: string;
    canonicalTitle: string;
    externalIds: ExternalIds;
    status: WatchStatus;
    episodesWatched: number;
    rewatchCount: number;
    score: number | null;
    notes: string | null;
    updatedAt: string;
  }>;
  favorites?: Array<{
    displayOrder: number;
    animeId: string;
    canonicalTitle: string;
    externalIds: ExternalIds;
  }>;
  episodeRatings?: Array<{
    animeId: string;
    canonicalTitle: string;
    episodeNumber: number;
    score: number;
    updatedAt: string;
  }>;
}

export type ImportConflictPolicy = 'SKIP' | 'OVERWRITE';
export type MalExportFormat = 'mal-xml' | 'mal-json';

export interface DiscordLinkStatusResponse {
  linked: boolean;
  discordUserId?: string | null;
  linkedAt?: string | null;
}

export interface DiscordLinkTokenResponse {
  code: string;
  expiresAt: string;
  ttlSeconds: number;
}

export interface MalImportAdjustment {
  malId?: string | null;
  title: string;
  ruleCode: string;
  detail: string;
}

export interface MalImportRowError {
  rowNumber: number;
  malId?: string | null;
  title?: string | null;
  reason: string;
}

export interface MalImportReport {
  totalProcessed: number;
  imported: number;
  updated: number;
  skippedExisting: number;
  adjustedByDomainRules: number;
  unlinkedStubsCreated: number;
  adjustments: MalImportAdjustment[];
  errors: MalImportRowError[];
}

export interface PortableAnimeListItem {
  animeId: string;
  canonicalTitle: string;
  format: AnimeFormat;
  totalEpisodes?: number | null;
  externalIds: ExternalIds;
  status: WatchStatus;
  episodesWatched: number;
  rewatchCount: number;
  score?: number | null;
  notes?: string | null;
  updatedAt: string;
}

export interface PortableAnimeListExport {
  exportedAt: string;
  username: string;
  totalEntries: number;
  items: PortableAnimeListItem[];
}

export interface ExportedMalListFile {
  filename: string;
  contentType: string;
  content: string;
}
