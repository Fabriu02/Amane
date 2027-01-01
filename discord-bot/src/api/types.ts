/**
 * Types aligned 1:1 with Amane/specs/openapi.yaml (v1.3.0) for the subset of
 * endpoints consumed by the official Discord bot (ADR-006, ADR-010).
 */

export type AccountStatus = 'PENDING_ONBOARDING' | 'ACTIVE' | 'PENDING_DELETION' | 'DELETED';

export type Visibility = 'PUBLIC' | 'FRIENDS_ONLY' | 'PRIVATE';

export type AnimeFormat = 'TV' | 'MOVIE' | 'OVA' | 'ONA' | 'SPECIAL';

export type AiringStatus = 'AIRING' | 'FINISHED' | 'NOT_YET_AIRED';

export type AnimeSeason = 'WINTER' | 'SPRING' | 'SUMMER' | 'FALL';

export type WatchStatus = 'PLANNING' | 'WATCHING' | 'COMPLETED' | 'ON_HOLD' | 'DROPPED';

export type RecommendationStatus = 'PENDING' | 'ACCEPTED' | 'DISMISSED';

export type RelationType = 'SEQUEL' | 'PREQUEL' | 'SPIN_OFF' | 'SIDE_STORY';

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  errorCode?: string;
  timestamp?: string;
  fieldErrors?: Record<string, string>;
  retryAfter?: number;
}

export interface CurrentUserProfile {
  id: string;
  username?: string | null;
  email?: string | null;
  accountStatus: AccountStatus;
  bio?: string | null;
  listVisibility: Visibility;
  notesVisibility: Visibility;
  createdAt: string;
  lastLoginAt?: string | null;
  scheduledDeletionAt?: string | null;
}

export interface AnimeSummary {
  id: string;
  canonicalTitle: string;
  englishTitle?: string | null;
  format: AnimeFormat;
  totalEpisodes?: number | null;
  durationMinutes?: number | null;
  airingStatus: AiringStatus;
  season?: AnimeSeason | null;
  seasonYear?: number | null;
  coverImageUrl?: string | null;
  globalScore?: number | null;
  amaneScore?: number | null;
  amaneScoreCount?: number;
  genres?: string[];
}

export interface AnimeEntryResponse {
  id: string;
  anime: AnimeSummary;
  status: WatchStatus;
  episodesWatched: number;
  rewatchCount: number;
  rewatchActive: boolean;
  score?: number | null;
  notes?: string | null;
  updatedAt: string;
}

export interface AnimeEntryPage {
  content: AnimeEntryResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CatalogSuggestResponse {
  items: AnimeSummary[];
}

export interface CommunityTopResponse {
  items: AnimeSummary[];
}

export interface CatalogFeedResponse {
  items: AnimeSummary[];
  catalogDegraded: boolean;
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

export interface RecommendationResponse {
  id: string;
  senderUsername?: string | null;
  recipientUsername: string;
  anime: AnimeSummary;
  reason: string;
  status: RecommendationStatus;
  sentAt: string;
}

export interface DiscordLinkRedeemResponse {
  userId: string;
  username: string;
  discordUserId: string;
  linkedAt: string;
}

export interface DiscordResolvedUserResponse {
  username: string;
}

export interface ExternalIds {
  anilistId?: string | null;
  malId?: string | null;
}

export type ConfidenceLabel = 'IN_CALIBRATION' | 'REPRESENTATIVE_SAMPLE';

export interface RewatchMetric {
  rewatchIndex?: number | null;
  completedCount?: number;
  confidenceLabel?: ConfidenceLabel | null;
}

export interface AmaneScoreMetric {
  amaneScore?: number | null;
  voteCount?: number;
  confidenceLabel?: ConfidenceLabel | null;
}

export interface AnimeDetail extends AnimeSummary {
  startDate?: string | null;
  genres?: string[];
  studios?: string[];
  externalIds?: ExternalIds;
  rewatchMetric?: RewatchMetric;
  amaneMetric?: AmaneScoreMetric;
  sequels?: AnimeSummary[];
}

export interface AnimeEpisodesSummary {
  totalEpisodes?: number | null;
  knownEpisodesCount: number;
  airedEpisodesCount: number;
  ratedEpisodesCount: number;
  highestRatedEpisodeNumber?: number | null;
  highestRatedEpisodeScore?: number | null;
  lowestRatedEpisodeNumber?: number | null;
  lowestRatedEpisodeScore?: number | null;
  catalogDegraded: boolean;
}

export interface AnimeEpisodesOverviewResponse {
  animeId: string;
  summary: AnimeEpisodesSummary;
  heatmap?: unknown[];
  page?: unknown;
}

export interface GenreStatItem {
  genre: string;
  count: number;
  minutesWatched: number;
  meanScore?: number | null;
}

export interface StudioStatItem {
  studio: string;
  count: number;
  meanScore?: number | null;
}

export interface UserTrackerStats {
  totalEntries: number;
  watchingCount: number;
  completedCount: number;
  planningCount: number;
  onHoldCount?: number;
  droppedCount?: number;
  scoredEntriesCount?: number;
  totalEpisodesWatched: number;
  totalMinutesWatched?: number;
  totalRewatches: number;
  meanScore?: number | null;
  completionRatePercent?: number | null;
  topGenres?: GenreStatItem[];
  topStudios?: StudioStatItem[];
}

export type ProfileSocialRelationship =
  | 'SELF'
  | 'NONE'
  | 'FRIENDS'
  | 'PENDING_OUTGOING'
  | 'PENDING_INCOMING';

export interface ProfileSocialContext {
  relationship: ProfileSocialRelationship;
  friendshipId?: string | null;
  compatibilityPercent?: number | null;
  sharedAnimesCount: number;
}

export interface PublicUserProfile {
  username: string;
  bio?: string | null;
  listVisibility: Visibility;
  createdAt: string;
  canViewContent?: boolean;
  stats: UserTrackerStats;
  favorites?: AnimeSummary[];
  socialContext?: ProfileSocialContext;
}

export type RecommendationDirection = 'RECEIVED' | 'SENT';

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
