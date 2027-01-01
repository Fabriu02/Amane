import type { BotTokenProvider } from '../auth/oidcBotTokenProvider.js';
import type { BotLang } from '../i18n/messages.js';
import type {
  AnimeDetail,
  AnimeEntryPage,
  AnimeEntryResponse,
  AnimeEpisodesOverviewResponse,
  CatalogFeedResponse,
  CatalogSuggestResponse,
  CommunityTopResponse,
  CurrentUserProfile,
  DiscordLinkRedeemResponse,
  DiscordResolvedUserResponse,
  DiscoveryResponse,
  ProblemDetail,
  PublicUserProfile,
  RecommendationDirection,
  RecommendationPage,
  RecommendationResponse,
  RecommendationStatus,
  SequelAlertPage,
  WatchStatus,
} from './types.js';

export interface AmaneApiErrorOptions {
  retryAfter?: number;
  fieldErrors?: Record<string, string>;
}

export class AmaneApiError extends Error {
  readonly status: number;
  readonly errorCode: string;
  readonly detail: string;
  readonly retryAfter?: number;
  readonly fieldErrors?: Record<string, string>;

  constructor(status: number, errorCode: string, detail: string, options: AmaneApiErrorOptions = {}) {
    super(detail || errorCode);
    this.name = 'AmaneApiError';
    this.status = status;
    this.errorCode = errorCode;
    this.detail = detail;
    if (options.retryAfter !== undefined) {
      this.retryAfter = options.retryAfter;
    }
    if (options.fieldErrors !== undefined) {
      this.fieldErrors = options.fieldErrors;
    }
  }
}

export interface AmaneApiClientOptions {
  baseUrl: string;
  tokenProvider: BotTokenProvider;
  fetchFn?: typeof fetch;
}

type QueryParams = Record<string, string | number | boolean | undefined | null>;

interface RequestOptions {
  method: 'GET' | 'POST' | 'PATCH' | 'PUT' | 'DELETE';
  path: string;
  query?: QueryParams;
  body?: unknown;
  discordUserId?: string;
  lang?: BotLang;
  skipAuth?: boolean;
}

export interface GetMyListParams {
  status?: WatchStatus;
  q?: string;
  size?: number;
}

export interface GetRecommendationInboxParams {
  direction?: RecommendationDirection;
  status?: RecommendationStatus;
  size?: number;
}

export interface SendRecommendationPayload {
  recipientUsername: string;
  animeId: string;
  reason: string;
  confirmIfDropped?: boolean;
}

export class AmaneApiClient {
  private readonly baseUrl: string;
  private readonly tokenProvider: BotTokenProvider;
  private readonly fetchFn: typeof fetch;

  constructor(options: AmaneApiClientOptions) {
    this.baseUrl = options.baseUrl.replace(/\/+$/, '');
    this.tokenProvider = options.tokenProvider;
    this.fetchFn = options.fetchFn ?? fetch;
  }

  redeemDiscordLink(
    code: string,
    discordUserId: string,
    lang: BotLang = 'es',
  ): Promise<DiscordLinkRedeemResponse> {
    // The caller is not linked yet: never send X-Discord-User-Id on this endpoint.
    return this.request<DiscordLinkRedeemResponse>({
      method: 'POST',
      path: '/bot/discord/link',
      body: { code, discordUserId },
      lang,
    });
  }

  resolveDiscordUser(
    callerDiscordUserId: string,
    targetDiscordUserId: string,
    lang: BotLang = 'es',
  ): Promise<DiscordResolvedUserResponse> {
    return this.request<DiscordResolvedUserResponse>({
      method: 'GET',
      path: `/bot/discord/users/${encodeURIComponent(targetDiscordUserId)}`,
      discordUserId: callerDiscordUserId,
      lang,
    });
  }

  getMe(discordUserId: string, lang: BotLang = 'es'): Promise<CurrentUserProfile> {
    return this.request<CurrentUserProfile>({
      method: 'GET',
      path: '/me',
      discordUserId,
      lang,
    });
  }

  getMyList(
    discordUserId: string,
    params: GetMyListParams = {},
    lang: BotLang = 'es',
  ): Promise<AnimeEntryPage> {
    return this.request<AnimeEntryPage>({
      method: 'GET',
      path: '/me/list',
      query: { status: params.status, q: params.q, size: params.size },
      discordUserId,
      lang,
    });
  }

  incrementProgress(
    discordUserId: string,
    animeId: string,
    lang: BotLang = 'es',
  ): Promise<AnimeEntryResponse> {
    return this.request<AnimeEntryResponse>({
      method: 'PATCH',
      path: `/me/list/${encodeURIComponent(animeId)}/progress`,
      body: { mode: 'INCREMENT' },
      discordUserId,
      lang,
    });
  }

  suggestAnimes(
    discordUserId: string,
    q: string,
    limit?: number,
    lang: BotLang = 'es',
  ): Promise<CatalogSuggestResponse> {
    return this.request<CatalogSuggestResponse>({
      method: 'GET',
      path: '/catalog/suggest',
      query: { q, limit },
      discordUserId,
      lang,
    });
  }

  sendRecommendation(
    discordUserId: string,
    payload: SendRecommendationPayload,
    lang: BotLang = 'es',
  ): Promise<RecommendationResponse> {
    return this.request<RecommendationResponse>({
      method: 'POST',
      path: '/recommendations',
      body: {
        recipientUsername: payload.recipientUsername,
        animeId: payload.animeId,
        reason: payload.reason,
        confirmIfDropped: payload.confirmIfDropped ?? false,
      },
      discordUserId,
      lang,
    });
  }

  getSequelAlerts(
    discordUserId: string,
    size?: number,
    lang: BotLang = 'es',
  ): Promise<SequelAlertPage> {
    return this.request<SequelAlertPage>({
      method: 'GET',
      path: '/me/news/sequels',
      query: { size },
      discordUserId,
      lang,
    });
  }

  getCommunityTop(
    discordUserId: string,
    limit?: number,
    lang: BotLang = 'es',
  ): Promise<CommunityTopResponse> {
    return this.request<CommunityTopResponse>({
      method: 'GET',
      path: '/catalog/top',
      query: { limit },
      discordUserId,
      lang,
    });
  }

  getTrending(discordUserId: string, lang: BotLang = 'es'): Promise<CatalogFeedResponse> {
    return this.request<CatalogFeedResponse>({
      method: 'GET',
      path: '/catalog/trending',
      discordUserId,
      lang,
    });
  }

  suggestAnimesPublic(
    q: string,
    limit?: number,
    lang: BotLang = 'es',
  ): Promise<CatalogSuggestResponse> {
    return this.request<CatalogSuggestResponse>({
      method: 'GET',
      path: '/catalog/suggest',
      query: { q, limit },
      lang,
      skipAuth: true,
    });
  }

  getAnimeDetailPublic(animeId: string, lang: BotLang = 'es'): Promise<AnimeDetail> {
    return this.request<AnimeDetail>({
      method: 'GET',
      path: `/animes/${encodeURIComponent(animeId)}`,
      lang,
      skipAuth: true,
    });
  }

  getAnimeEpisodesPublic(
    animeId: string,
    lang: BotLang = 'es',
  ): Promise<AnimeEpisodesOverviewResponse> {
    return this.request<AnimeEpisodesOverviewResponse>({
      method: 'GET',
      path: `/animes/${encodeURIComponent(animeId)}/episodes`,
      query: { page: 0, size: 1 },
      lang,
      skipAuth: true,
    });
  }

  getPublicUserProfile(
    discordUserId: string,
    username: string,
    lang: BotLang = 'es',
  ): Promise<PublicUserProfile> {
    return this.request<PublicUserProfile>({
      method: 'GET',
      path: `/users/${encodeURIComponent(username)}`,
      discordUserId,
      lang,
    });
  }

  getRecommendationInbox(
    discordUserId: string,
    params: GetRecommendationInboxParams = {},
    lang: BotLang = 'es',
  ): Promise<RecommendationPage> {
    return this.request<RecommendationPage>({
      method: 'GET',
      path: '/recommendations',
      query: {
        direction: params.direction ?? 'RECEIVED',
        status: params.status,
        size: params.size,
      },
      discordUserId,
      lang,
    });
  }

  acceptRecommendation(
    discordUserId: string,
    recommendationId: string,
    targetStatus: 'PLANNING' | 'WATCHING' = 'PLANNING',
    lang: BotLang = 'es',
  ): Promise<RecommendationResponse> {
    return this.request<RecommendationResponse>({
      method: 'POST',
      path: `/recommendations/${encodeURIComponent(recommendationId)}/accept`,
      body: { targetStatus },
      discordUserId,
      lang,
    });
  }

  dismissRecommendation(
    discordUserId: string,
    recommendationId: string,
    lang: BotLang = 'es',
  ): Promise<void> {
    return this.request<void>({
      method: 'POST',
      path: `/recommendations/${encodeURIComponent(recommendationId)}/dismiss`,
      discordUserId,
      lang,
    });
  }

  getDiscovery(discordUserId: string, lang: BotLang = 'es'): Promise<DiscoveryResponse> {
    return this.request<DiscoveryResponse>({
      method: 'GET',
      path: '/me/discovery',
      discordUserId,
      lang,
    });
  }

  private buildUrl(path: string, query?: QueryParams): string {
    const params = new URLSearchParams();
    if (query) {
      for (const [key, value] of Object.entries(query)) {
        if (value !== undefined && value !== null) {
          params.set(key, String(value));
        }
      }
    }
    const queryString = params.toString();
    return `${this.baseUrl}${path}${queryString ? `?${queryString}` : ''}`;
  }

  private async request<T>(options: RequestOptions): Promise<T> {
    const url = this.buildUrl(options.path, options.query);
    const lang = options.lang ?? 'es';
    const skipAuth = options.skipAuth === true;
    const maxAttempts = skipAuth ? 1 : 2;

    for (let attempt = 0; attempt < maxAttempts; attempt += 1) {
      const headers: Record<string, string> = {
        Accept: 'application/json',
        'Accept-Language': lang,
      };
      if (!skipAuth) {
        const accessToken = await this.tokenProvider.getAccessToken();
        headers.Authorization = `Bearer ${accessToken}`;
        if (options.discordUserId) {
          headers['X-Discord-User-Id'] = options.discordUserId;
        }
      }
      if (options.body !== undefined) {
        headers['Content-Type'] = 'application/json';
      }

      let response: Response;
      try {
        response = await this.fetchFn(url, {
          method: options.method,
          headers,
          ...(options.body !== undefined ? { body: JSON.stringify(options.body) } : {}),
        });
      } catch {
        throw new AmaneApiError(0, 'NETWORK_ERROR', 'Network error while contacting Amane API.');
      }

      if (!skipAuth && response.status === 401 && attempt === 0) {
        this.tokenProvider.invalidate();
        continue;
      }

      if (!response.ok) {
        throw await this.toApiError(response);
      }

      if (response.status === 204) {
        return undefined as T;
      }

      const rawBody = await response.text();
      if (!rawBody.trim()) {
        return undefined as T;
      }
      try {
        return JSON.parse(rawBody) as T;
      } catch {
        throw new AmaneApiError(response.status, 'INVALID_RESPONSE', 'Invalid JSON response from Amane API.');
      }
    }

    throw new AmaneApiError(401, 'UNAUTHORIZED', 'Unauthorized after token refresh.');
  }

  private async toApiError(response: Response): Promise<AmaneApiError> {
    let problem: ProblemDetail = {};
    try {
      const rawBody = await response.text();
      if (rawBody.trim()) {
        const parsed: unknown = JSON.parse(rawBody);
        if (typeof parsed === 'object' && parsed !== null) {
          problem = parsed as ProblemDetail;
        }
      }
    } catch {
      problem = {};
    }

    const errorCode =
      typeof problem.errorCode === 'string' && problem.errorCode.trim().length > 0
        ? problem.errorCode
        : `HTTP_${response.status}`;
    const detail =
      typeof problem.detail === 'string' && problem.detail.trim().length > 0
        ? problem.detail
        : response.statusText || 'Request failed';

    let retryAfter: number | undefined;
    const retryAfterHeader = response.headers.get('Retry-After');
    if (retryAfterHeader !== null && retryAfterHeader.trim().length > 0) {
      const parsedHeader = Number(retryAfterHeader);
      if (Number.isFinite(parsedHeader) && parsedHeader >= 0) {
        retryAfter = parsedHeader;
      }
    }
    if (
      retryAfter === undefined &&
      typeof problem.retryAfter === 'number' &&
      Number.isFinite(problem.retryAfter) &&
      problem.retryAfter >= 0
    ) {
      retryAfter = problem.retryAfter;
    }

    const fieldErrors =
      problem.fieldErrors && typeof problem.fieldErrors === 'object'
        ? problem.fieldErrors
        : undefined;

    return new AmaneApiError(response.status, errorCode, detail, {
      ...(retryAfter !== undefined ? { retryAfter } : {}),
      ...(fieldErrors !== undefined ? { fieldErrors } : {}),
    });
  }
}
