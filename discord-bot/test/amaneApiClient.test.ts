import { describe, expect, it, vi } from 'vitest';
import { AmaneApiClient, AmaneApiError } from '../src/api/amaneApiClient.js';
import { formatApiError } from '../src/i18n/messages.js';
import type { AnimeEntryResponse, AnimeSummary, CurrentUserProfile } from '../src/api/types.js';

const BASE_URL = 'http://api.amane.test/api/v1';
const DISCORD_USER_ID = '123456789012345678';
const TARGET_DISCORD_USER_ID = '999888777666555444';
const ANIME_ID = '11111111-2222-4333-8444-555555555555';

function jsonResponse(body: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(status === 204 ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json', ...headers },
  });
}

function problemBody(errorCode: string, detail: string, extra: Record<string, unknown> = {}) {
  return {
    type: `https://amane.app/errors/${errorCode.toLowerCase().replace(/_/g, '-')}`,
    title: 'Error',
    status: 400,
    detail,
    errorCode,
    timestamp: '2026-01-01T00:00:00Z',
    ...extra,
  };
}

function createTokenProvider(tokens: string[] = ['jwt-1', 'jwt-2']) {
  const queue = [...tokens];
  const fallback = tokens[tokens.length - 1] ?? 'jwt-default';
  const getAccessToken = vi.fn(async () => queue.shift() ?? fallback);
  const invalidate = vi.fn();
  return {
    provider: { getAccessToken, invalidate },
    getAccessToken,
    invalidate,
  };
}

function headersOf(call: unknown): Record<string, string> {
  const [, init] = call as [unknown, RequestInit | undefined];
  return (init?.headers ?? {}) as Record<string, string>;
}

function anime(overrides: Partial<AnimeSummary> = {}): AnimeSummary {
  return {
    id: ANIME_ID,
    canonicalTitle: 'Frieren',
    format: 'TV',
    airingStatus: 'FINISHED',
    totalEpisodes: 28,
    ...overrides,
  };
}

function entry(overrides: Partial<AnimeEntryResponse> = {}): AnimeEntryResponse {
  return {
    id: 'aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee',
    anime: anime(),
    status: 'WATCHING',
    episodesWatched: 6,
    rewatchCount: 0,
    rewatchActive: false,
    score: 9,
    notes: 'private note that must never be used in formatting',
    updatedAt: '2026-01-01T00:00:00Z',
    ...overrides,
  };
}

function profile(): CurrentUserProfile {
  return {
    id: 'user-uuid',
    username: 'sakura',
    accountStatus: 'ACTIVE',
    listVisibility: 'PRIVATE',
    notesVisibility: 'PRIVATE',
    createdAt: '2026-01-01T00:00:00Z',
  };
}

async function captureRejection(promise: Promise<unknown>): Promise<unknown> {
  try {
    await promise;
  } catch (error) {
    return error;
  }
  throw new Error('Expected promise to reject');
}

describe('AmaneApiClient', () => {
  it('redeems a Discord link without sending X-Discord-User-Id and with M2M bearer auth', async () => {
    const fetchFn = vi.fn<typeof fetch>().mockResolvedValueOnce(
      jsonResponse({
        userId: 'user-uuid',
        username: 'sakura',
        discordUserId: DISCORD_USER_ID,
        linkedAt: '2026-01-01T00:00:00Z',
      }),
    );
    const { provider } = createTokenProvider(['jwt-1']);
    const client = new AmaneApiClient({
      baseUrl: `${BASE_URL}/`,
      tokenProvider: provider,
      fetchFn,
    });

    const result = await client.redeemDiscordLink('AMN-ABC123', DISCORD_USER_ID, 'es');
    expect(result.username).toBe('sakura');

    const [url, init] = fetchFn.mock.calls[0]!;
    expect(url).toBe(`${BASE_URL}/bot/discord/link`);
    expect(init?.method).toBe('POST');
    const headers = init?.headers as Record<string, string>;
    expect(headers.Authorization).toBe('Bearer jwt-1');
    expect(headers['Accept-Language']).toBe('es');
    expect(headers['Content-Type']).toBe('application/json');
    expect(Object.keys(headers).map((key) => key.toLowerCase())).not.toContain(
      'x-discord-user-id',
    );
    expect(JSON.parse(String(init?.body))).toEqual({
      code: 'AMN-ABC123',
      discordUserId: DISCORD_USER_ID,
    });
  });

  it('sends Authorization, Accept-Language and X-Discord-User-Id across delegated endpoints', async () => {
    const fetchFn = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse(profile()))
      .mockResolvedValueOnce(
        jsonResponse({ content: [entry()], page: 0, size: 15, totalElements: 1, totalPages: 1 }),
      )
      .mockResolvedValueOnce(jsonResponse({ username: 'kuro' }))
      .mockResolvedValueOnce(jsonResponse({ items: [anime()] }))
      .mockResolvedValueOnce(jsonResponse(entry()))
      .mockResolvedValueOnce(
        jsonResponse({
          id: 'rec-1',
          recipientUsername: 'kuro',
          anime: anime(),
          reason: 'Muy buena serie de fantasia',
          status: 'PENDING',
          sentAt: '2026-01-01T00:00:00Z',
        }),
      )
      .mockResolvedValueOnce(
        jsonResponse({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 }),
      )
      .mockResolvedValueOnce(jsonResponse({ items: [anime()] }))
      .mockResolvedValueOnce(jsonResponse({ items: [anime()], catalogDegraded: false }));

    const { provider } = createTokenProvider(['jwt-1']);
    const client = new AmaneApiClient({ baseUrl: BASE_URL, tokenProvider: provider, fetchFn });

    await client.getMe(DISCORD_USER_ID, 'en');
    await client.getMyList(
      DISCORD_USER_ID,
      { status: 'WATCHING', q: 'one piece', size: 15 },
      'en',
    );
    await client.resolveDiscordUser(DISCORD_USER_ID, TARGET_DISCORD_USER_ID, 'es');
    await client.suggestAnimes(DISCORD_USER_ID, 'naruto', 10, 'en');
    await client.incrementProgress(DISCORD_USER_ID, ANIME_ID, 'es');
    await client.sendRecommendation(
      DISCORD_USER_ID,
      {
        recipientUsername: 'kuro',
        animeId: ANIME_ID,
        reason: 'Muy buena serie de fantasia',
        confirmIfDropped: true,
      },
      'es',
    );
    await client.getSequelAlerts(DISCORD_USER_ID, 10, 'es');
    await client.getCommunityTop(DISCORD_USER_ID, 10, 'es');
    await client.getTrending(DISCORD_USER_ID, 'en');

    expect(fetchFn).toHaveBeenCalledTimes(9);

    const urls = fetchFn.mock.calls.map((call) => String(call[0]));
    expect(urls).toEqual([
      `${BASE_URL}/me`,
      `${BASE_URL}/me/list?status=WATCHING&q=one+piece&size=15`,
      `${BASE_URL}/bot/discord/users/${TARGET_DISCORD_USER_ID}`,
      `${BASE_URL}/catalog/suggest?q=naruto&limit=10`,
      `${BASE_URL}/me/list/${ANIME_ID}/progress`,
      `${BASE_URL}/recommendations`,
      `${BASE_URL}/me/news/sequels?size=10`,
      `${BASE_URL}/catalog/top?limit=10`,
      `${BASE_URL}/catalog/trending`,
    ]);

    const methods = fetchFn.mock.calls.map((call) => call[1]?.method);
    expect(methods).toEqual([
      'GET',
      'GET',
      'GET',
      'GET',
      'PATCH',
      'POST',
      'GET',
      'GET',
      'GET',
    ]);

    // X-Discord-User-Id is present on every delegated request (caller snowflake)
    for (let index = 0; index < fetchFn.mock.calls.length; index += 1) {
      const headers = headersOf(fetchFn.mock.calls[index]);
      expect(headers.Authorization).toBe('Bearer jwt-1');
      expect(headers['X-Discord-User-Id']).toBe(DISCORD_USER_ID);
    }

    expect(headersOf(fetchFn.mock.calls[0])['Accept-Language']).toBe('en');
    expect(headersOf(fetchFn.mock.calls[3])['Accept-Language']).toBe('en');
    expect(headersOf(fetchFn.mock.calls[8])['Accept-Language']).toBe('en');

    expect(JSON.parse(String(fetchFn.mock.calls[4]![1]?.body))).toEqual({ mode: 'INCREMENT' });
    expect(JSON.parse(String(fetchFn.mock.calls[5]![1]?.body))).toEqual({
      recipientUsername: 'kuro',
      animeId: ANIME_ID,
      reason: 'Muy buena serie de fantasia',
      confirmIfDropped: true,
    });
  });

  it('invalidates and retries exactly once when the backend responds 401', async () => {
    const fetchFn = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse(problemBody('UNAUTHORIZED', 'Token expired'), 401))
      .mockResolvedValueOnce(jsonResponse(profile()));
    const { provider, getAccessToken, invalidate } = createTokenProvider(['jwt-old', 'jwt-new']);
    const client = new AmaneApiClient({ baseUrl: BASE_URL, tokenProvider: provider, fetchFn });

    const result = await client.getMe(DISCORD_USER_ID, 'es');
    expect(result.id).toBe('user-uuid');
    expect(invalidate).toHaveBeenCalledTimes(1);
    expect(getAccessToken).toHaveBeenCalledTimes(2);
    expect(fetchFn).toHaveBeenCalledTimes(2);
    expect(headersOf(fetchFn.mock.calls[0]).Authorization).toBe('Bearer jwt-old');
    expect(headersOf(fetchFn.mock.calls[1]).Authorization).toBe('Bearer jwt-new');
  });

  it('does not retry more than once when 401 persists', async () => {
    const fetchFn = vi
      .fn<typeof fetch>()
      .mockResolvedValue(jsonResponse(problemBody('UNAUTHORIZED', 'Still unauthorized'), 401));
    const { provider, getAccessToken, invalidate } = createTokenProvider(['jwt-1', 'jwt-2']);
    const client = new AmaneApiClient({ baseUrl: BASE_URL, tokenProvider: provider, fetchFn });

    const error = await captureRejection(client.getMe(DISCORD_USER_ID, 'es'));
    expect(error).toBeInstanceOf(AmaneApiError);
    expect((error as AmaneApiError).status).toBe(401);
    expect(fetchFn).toHaveBeenCalledTimes(2);
    expect(getAccessToken).toHaveBeenCalledTimes(2);
    expect(invalidate).toHaveBeenCalledTimes(1);
  });

  it('parses RFC 9457 ProblemDetail, fieldErrors and Retry-After header', async () => {
    const fetchFn = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(
        jsonResponse(
          problemBody('DISCORD_ACCOUNT_NOT_LINKED', 'internal-secret-detail http://internal:8080/x'),
          403,
        ),
      )
      .mockResolvedValueOnce(
        jsonResponse(problemBody('CONCURRENT_UPDATE', 'Concurrent update conflict.'), 409),
      )
      .mockResolvedValueOnce(
        jsonResponse(
          problemBody('RATE_LIMIT_EXCEEDED', 'Too many requests.'),
          429,
          { 'Retry-After': '42' },
        ),
      )
      .mockResolvedValueOnce(
        jsonResponse(
          problemBody('VALIDATION_ERROR', 'One or more request fields are invalid.', {
            fieldErrors: { reason: 'size must be between 10 and 280' },
          }),
          400,
        ),
      );
    const { provider } = createTokenProvider(['jwt-1']);
    const client = new AmaneApiClient({ baseUrl: BASE_URL, tokenProvider: provider, fetchFn });

    const notLinked = (await captureRejection(
      client.getMe(DISCORD_USER_ID, 'es'),
    )) as AmaneApiError;
    expect(notLinked).toBeInstanceOf(AmaneApiError);
    expect(notLinked.status).toBe(403);
    expect(notLinked.errorCode).toBe('DISCORD_ACCOUNT_NOT_LINKED');
    expect(notLinked.detail).toContain('internal-secret-detail');

    const notLinkedEs = formatApiError(notLinked, 'es');
    expect(notLinkedEs).toContain('Integración con Discord');
    expect(notLinkedEs).toContain('/vincular');
    expect(notLinkedEs).not.toContain('internal-secret-detail');
    expect(notLinkedEs).not.toContain('http://internal');
    const notLinkedEn = formatApiError(notLinked, 'en');
    expect(notLinkedEn).toContain('Settings');
    expect(notLinkedEn).toContain('/vincular');

    const conflict = (await captureRejection(
      client.getMe(DISCORD_USER_ID, 'es'),
    )) as AmaneApiError;
    expect(conflict.status).toBe(409);
    expect(conflict.errorCode).toBe('CONCURRENT_UPDATE');
    expect(formatApiError(conflict, 'es').toLowerCase()).toContain('conflicto');
    expect(formatApiError(conflict, 'en').toLowerCase()).toContain('conflict');

    const rateLimited = (await captureRejection(
      client.getMe(DISCORD_USER_ID, 'es'),
    )) as AmaneApiError;
    expect(rateLimited.status).toBe(429);
    expect(rateLimited.errorCode).toBe('RATE_LIMIT_EXCEEDED');
    expect(rateLimited.retryAfter).toBe(42);
    expect(formatApiError(rateLimited, 'es')).toContain('42 segundos');
    expect(formatApiError(rateLimited, 'en')).toContain('42 seconds');

    const validation = (await captureRejection(client.getMe(DISCORD_USER_ID, 'es'))) as AmaneApiError;
    expect(validation.status).toBe(400);
    expect(validation.errorCode).toBe('VALIDATION_ERROR');
    expect(validation.fieldErrors).toEqual({ reason: 'size must be between 10 and 280' });
  });

  it('falls back to ProblemDetail.retryAfter when the Retry-After header is absent', async () => {
    const fetchFn = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(
        jsonResponse(
          problemBody('RATE_LIMIT_EXCEEDED', 'Too many requests.', { retryAfter: 17 }),
          429,
        ),
      );
    const { provider } = createTokenProvider(['jwt-1']);
    const client = new AmaneApiClient({ baseUrl: BASE_URL, tokenProvider: provider, fetchFn });

    const error = (await captureRejection(
      client.getMe(DISCORD_USER_ID, 'es'),
    )) as AmaneApiError;
    expect(error.retryAfter).toBe(17);
    expect(formatApiError(error, 'es')).toContain('17 segundos');
  });

  it('maps USER_NOT_FOUND uniformly without ever mentioning blocks or raw details', async () => {
    const error = new AmaneApiError(404, 'USER_NOT_FOUND', 'Blocked silently by target user.');
    const es = formatApiError(error, 'es');
    const en = formatApiError(error, 'en');
    expect(es.toLowerCase()).not.toMatch(/bloque/);
    expect(en.toLowerCase()).not.toMatch(/block/);
    expect(es).not.toContain('Blocked silently');
    expect(en).not.toContain('Blocked silently');
    expect(es).toBe(
      formatApiError(new AmaneApiError(404, 'USER_NOT_FOUND', 'User not found.'), 'es'),
    );
  });

  it('calls GUEST catalog endpoints with skipAuth=true without invoking tokenProvider or sending auth headers', async () => {
    const fetchFn = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse({ items: [anime()] }))
      .mockResolvedValueOnce(
        jsonResponse({
          ...anime(),
          studios: ['Madhouse'],
          rewatchMetric: { rewatchIndex: 18.5, completedCount: 20, confidenceLabel: 'REPRESENTATIVE_SAMPLE' },
          amaneMetric: { amaneScore: 9.2, voteCount: 45, confidenceLabel: 'REPRESENTATIVE_SAMPLE' },
        }),
      )
      .mockResolvedValueOnce(
        jsonResponse({
          animeId: ANIME_ID,
          summary: {
            totalEpisodes: 28,
            knownEpisodesCount: 28,
            airedEpisodesCount: 28,
            ratedEpisodesCount: 28,
            highestRatedEpisodeNumber: 26,
            highestRatedEpisodeScore: 9.8,
            lowestRatedEpisodeNumber: 1,
            lowestRatedEpisodeScore: 8.1,
            catalogDegraded: false,
          },
        }),
      );

    const { provider, getAccessToken, invalidate } = createTokenProvider(['jwt-1']);
    const client = new AmaneApiClient({ baseUrl: BASE_URL, tokenProvider: provider, fetchFn });

    const suggested = await client.suggestAnimesPublic('frieren', 5, 'es');
    const detail = await client.getAnimeDetailPublic(ANIME_ID, 'en');
    const episodes = await client.getAnimeEpisodesPublic(ANIME_ID, 'es');

    expect(suggested.items).toHaveLength(1);
    expect(detail.studios).toEqual(['Madhouse']);
    expect(episodes.summary.highestRatedEpisodeNumber).toBe(26);

    expect(getAccessToken).not.toHaveBeenCalled();
    expect(invalidate).not.toHaveBeenCalled();
    expect(fetchFn).toHaveBeenCalledTimes(3);

    expect(fetchFn.mock.calls.map((c) => String(c[0]))).toEqual([
      `${BASE_URL}/catalog/suggest?q=frieren&limit=5`,
      `${BASE_URL}/animes/${ANIME_ID}`,
      `${BASE_URL}/animes/${ANIME_ID}/episodes?page=0&size=1`,
    ]);

    for (const call of fetchFn.mock.calls) {
      const headers = headersOf(call);
      const lowerKeys = Object.keys(headers).map((k) => k.toLowerCase());
      expect(lowerKeys).not.toContain('authorization');
      expect(lowerKeys).not.toContain('x-discord-user-id');
      expect(headers.Accept).toBe('application/json');
    }
    expect(headersOf(fetchFn.mock.calls[0])['Accept-Language']).toBe('es');
    expect(headersOf(fetchFn.mock.calls[1])['Accept-Language']).toBe('en');
  });

  it('does not retry or invalidate token on 401 when skipAuth=true', async () => {
    const fetchFn = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse(problemBody('UNAUTHORIZED', 'Unauthorized'), 401));
    const { provider, getAccessToken, invalidate } = createTokenProvider(['jwt-1']);
    const client = new AmaneApiClient({ baseUrl: BASE_URL, tokenProvider: provider, fetchFn });

    const error = await captureRejection(client.getAnimeDetailPublic(ANIME_ID, 'es'));
    expect(error).toBeInstanceOf(AmaneApiError);
    expect((error as AmaneApiError).status).toBe(401);
    expect(fetchFn).toHaveBeenCalledTimes(1);
    expect(getAccessToken).not.toHaveBeenCalled();
    expect(invalidate).not.toHaveBeenCalled();
  });

  it('sends Bearer auth and X-Discord-User-Id for profile, recommendation inbox, and discovery endpoints', async () => {
    const fetchFn = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(
        jsonResponse({
          username: 'sakura',
          listVisibility: 'PUBLIC',
          createdAt: '2026-01-01T00:00:00Z',
          canViewContent: true,
          stats: {
            totalEntries: 12,
            watchingCount: 2,
            completedCount: 8,
            planningCount: 2,
            totalEpisodesWatched: 150,
            totalRewatches: 1,
          },
        }),
      )
      .mockResolvedValueOnce(
        jsonResponse({
          content: [],
          page: 0,
          size: 10,
          totalElements: 0,
          totalPages: 0,
        }),
      )
      .mockResolvedValueOnce(
        jsonResponse({
          id: 'rec-1',
          senderUsername: 'kuro',
          recipientUsername: 'sakura',
          anime: anime(),
          reason: 'Excelente serie de fantasía',
          status: 'ACCEPTED',
          sentAt: '2026-01-01T00:00:00Z',
        }),
      )
      .mockResolvedValueOnce(jsonResponse(null, 204))
      .mockResolvedValueOnce(
        jsonResponse({
          coldStart: false,
          items: [{ anime: anime(), explanation: 'Por tu afinidad con Fantasía' }],
        }),
      );

    const { provider } = createTokenProvider(['jwt-1']);
    const client = new AmaneApiClient({ baseUrl: BASE_URL, tokenProvider: provider, fetchFn });

    const userProfile = await client.getPublicUserProfile(DISCORD_USER_ID, 'sakura', 'es');
    const inbox = await client.getRecommendationInbox(
      DISCORD_USER_ID,
      { direction: 'RECEIVED', status: 'PENDING', size: 10 },
      'en',
    );
    const accepted = await client.acceptRecommendation(DISCORD_USER_ID, 'rec-1', 'PLANNING', 'es');
    const dismissed = await client.dismissRecommendation(DISCORD_USER_ID, 'rec-2', 'es');
    const discovery = await client.getDiscovery(DISCORD_USER_ID, 'en');

    expect(userProfile.username).toBe('sakura');
    expect(inbox.content).toEqual([]);
    expect(accepted.status).toBe('ACCEPTED');
    expect(dismissed).toBeUndefined();
    expect(discovery.items).toHaveLength(1);

    expect(fetchFn.mock.calls.map((c) => String(c[0]))).toEqual([
      `${BASE_URL}/users/sakura`,
      `${BASE_URL}/recommendations?direction=RECEIVED&status=PENDING&size=10`,
      `${BASE_URL}/recommendations/rec-1/accept`,
      `${BASE_URL}/recommendations/rec-2/dismiss`,
      `${BASE_URL}/me/discovery`,
    ]);
    expect(fetchFn.mock.calls.map((c) => c[1]?.method)).toEqual([
      'GET',
      'GET',
      'POST',
      'POST',
      'GET',
    ]);
    expect(JSON.parse(String(fetchFn.mock.calls[2]![1]?.body))).toEqual({
      targetStatus: 'PLANNING',
    });

    for (const call of fetchFn.mock.calls) {
      const headers = headersOf(call);
      expect(headers.Authorization).toBe('Bearer jwt-1');
      expect(headers['X-Discord-User-Id']).toBe(DISCORD_USER_ID);
    }
  });

  it('maps RECOMMENDATION_NOT_FOUND and RECOMMENDATION_ALREADY_PROCESSED in ES and EN', () => {
    const notFound = new AmaneApiError(404, 'RECOMMENDATION_NOT_FOUND', 'Not found.');
    const already = new AmaneApiError(409, 'RECOMMENDATION_ALREADY_PROCESSED', 'Processed.');

    expect(formatApiError(notFound, 'es').toLowerCase()).toContain('recomendación');
    expect(formatApiError(notFound, 'en').toLowerCase()).toContain('recommendation');
    expect(formatApiError(already, 'es').toLowerCase()).toContain('aceptada o descartada');
    expect(formatApiError(already, 'en').toLowerCase()).toContain('accepted or dismissed');
  });
});
