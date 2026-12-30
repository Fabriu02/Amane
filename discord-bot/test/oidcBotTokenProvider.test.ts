import { describe, expect, it, vi } from 'vitest';
import { OidcBotTokenProvider, OidcTokenError } from '../src/auth/oidcBotTokenProvider.js';

const TOKEN_URL = 'http://idp.test/realms/amane/protocol/openid-connect/token';
const CLIENT_SECRET = 'super-secret-client-value';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

async function captureRejection(promise: Promise<unknown>): Promise<unknown> {
  try {
    await promise;
  } catch (error) {
    return error;
  }
  throw new Error('Expected promise to reject');
}

describe('OidcBotTokenProvider', () => {
  it('requests a client_credentials JWT and reuses it from memory cache while valid', async () => {
    let now = 1_000_000;
    const fetchFn = vi.fn<typeof fetch>(async () =>
      jsonResponse({ access_token: 'jwt-1', expires_in: 60, token_type: 'Bearer' }),
    );
    const provider = new OidcBotTokenProvider({
      tokenUrl: TOKEN_URL,
      clientId: 'amane-discord-bot',
      clientSecret: CLIENT_SECRET,
      scope: 'bot:act-as',
      refreshSkewSeconds: 10,
      fetchFn,
      nowFn: () => now,
    });

    expect(await provider.getAccessToken()).toBe('jwt-1');
    now += 10_000;
    expect(await provider.getAccessToken()).toBe('jwt-1');
    expect(fetchFn).toHaveBeenCalledTimes(1);

    const [url, init] = fetchFn.mock.calls[0]!;
    expect(url).toBe(TOKEN_URL);
    expect(init?.method).toBe('POST');
    const headers = init?.headers as Record<string, string>;
    expect(headers['Content-Type']).toBe('application/x-www-form-urlencoded');
    const form = new URLSearchParams(String(init?.body));
    expect(form.get('grant_type')).toBe('client_credentials');
    expect(form.get('client_id')).toBe('amane-discord-bot');
    expect(form.get('client_secret')).toBe(CLIENT_SECRET);
    expect(form.get('scope')).toBe('bot:act-as');
  });

  it('refreshes proactively when entering the refreshSkewSeconds window', async () => {
    let now = 5_000_000;
    const fetchFn = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse({ access_token: 'jwt-old', expires_in: 60 }))
      .mockResolvedValueOnce(jsonResponse({ access_token: 'jwt-new', expires_in: 60 }));
    const provider = new OidcBotTokenProvider({
      tokenUrl: TOKEN_URL,
      clientId: 'amane-discord-bot',
      clientSecret: CLIENT_SECRET,
      refreshSkewSeconds: 30,
      fetchFn,
      nowFn: () => now,
    });

    expect(await provider.getAccessToken()).toBe('jwt-old');
    // expiresAt = t0 + 60s, skew = 30s -> boundary at t0 + 30s
    now += 29_999;
    expect(await provider.getAccessToken()).toBe('jwt-old');
    expect(fetchFn).toHaveBeenCalledTimes(1);
    now += 1;
    expect(await provider.getAccessToken()).toBe('jwt-new');
    expect(fetchFn).toHaveBeenCalledTimes(2);
  });

  it('caps refresh skew at half of expires_in for short-lived tokens', async () => {
    let now = 9_000_000;
    const fetchFn = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse({ access_token: 'short-old', expires_in: 10 }))
      .mockResolvedValueOnce(jsonResponse({ access_token: 'short-new', expires_in: 10 }));
    const provider = new OidcBotTokenProvider({
      tokenUrl: TOKEN_URL,
      clientId: 'amane-discord-bot',
      clientSecret: CLIENT_SECRET,
      refreshSkewSeconds: 30,
      fetchFn,
      nowFn: () => now,
    });

    expect(await provider.getAccessToken()).toBe('short-old');
    // skew = min(30s, 10s/2) = 5s -> boundary at t0 + 5s
    now += 4_999;
    expect(await provider.getAccessToken()).toBe('short-old');
    now += 1;
    expect(await provider.getAccessToken()).toBe('short-new');
    expect(fetchFn).toHaveBeenCalledTimes(2);
  });

  it('deduplicates concurrent token requests into a single in-flight call', async () => {
    let resolveFetch!: (value: Response) => void;
    const fetchFn = vi.fn<typeof fetch>(
      () =>
        new Promise<Response>((resolve) => {
          resolveFetch = resolve;
        }),
    );
    const provider = new OidcBotTokenProvider({
      tokenUrl: TOKEN_URL,
      clientId: 'amane-discord-bot',
      clientSecret: CLIENT_SECRET,
      fetchFn,
      nowFn: () => 1_000,
    });

    const first = provider.getAccessToken();
    const second = provider.getAccessToken();
    expect(fetchFn).toHaveBeenCalledTimes(1);

    resolveFetch(jsonResponse({ access_token: 'jwt-shared', expires_in: 60 }));
    expect(await Promise.all([first, second])).toEqual(['jwt-shared', 'jwt-shared']);
    expect(await provider.getAccessToken()).toBe('jwt-shared');
    expect(fetchFn).toHaveBeenCalledTimes(1);
  });

  it('clears the cached token on invalidate() and fetches a new one', async () => {
    const fetchFn = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse({ access_token: 'jwt-1', expires_in: 300 }))
      .mockResolvedValueOnce(jsonResponse({ access_token: 'jwt-2', expires_in: 300 }));
    const provider = new OidcBotTokenProvider({
      tokenUrl: TOKEN_URL,
      clientId: 'amane-discord-bot',
      clientSecret: CLIENT_SECRET,
      fetchFn,
      nowFn: () => 1_000,
    });

    expect(await provider.getAccessToken()).toBe('jwt-1');
    provider.invalidate();
    expect(await provider.getAccessToken()).toBe('jwt-2');
    expect(fetchFn).toHaveBeenCalledTimes(2);
  });

  it('throws a clean OidcTokenError on HTTP failures without leaking clientSecret', async () => {
    const fetchFn = vi.fn<typeof fetch>(async () =>
      new Response('invalid_client', { status: 401 }),
    );
    const provider = new OidcBotTokenProvider({
      tokenUrl: TOKEN_URL,
      clientId: 'amane-discord-bot',
      clientSecret: CLIENT_SECRET,
      fetchFn,
      nowFn: () => 1_000,
    });

    const error = await captureRejection(provider.getAccessToken());
    expect(error).toBeInstanceOf(OidcTokenError);
    const message = (error as Error).message;
    expect(message).toContain('401');
    expect(message).not.toContain(CLIENT_SECRET);
    expect(message).not.toContain(TOKEN_URL);
  });

  it('rejects when the token response lacks access_token', async () => {
    const fetchFn = vi.fn<typeof fetch>(async () => jsonResponse({ token_type: 'Bearer' }));
    const provider = new OidcBotTokenProvider({
      tokenUrl: TOKEN_URL,
      clientId: 'amane-discord-bot',
      clientSecret: CLIENT_SECRET,
      fetchFn,
      nowFn: () => 1_000,
    });

    const error = await captureRejection(provider.getAccessToken());
    expect(error).toBeInstanceOf(OidcTokenError);
    expect((error as Error).message).not.toContain(CLIENT_SECRET);
  });

  it('wraps network errors in a clean OidcTokenError without leaking clientSecret', async () => {
    const fetchFn = vi.fn<typeof fetch>(async () => {
      throw new TypeError(`fetch failed for ${TOKEN_URL}?client_secret=${CLIENT_SECRET}`);
    });
    const provider = new OidcBotTokenProvider({
      tokenUrl: TOKEN_URL,
      clientId: 'amane-discord-bot',
      clientSecret: CLIENT_SECRET,
      fetchFn,
      nowFn: () => 1_000,
    });

    const error = await captureRejection(provider.getAccessToken());
    expect(error).toBeInstanceOf(OidcTokenError);
    const message = (error as Error).message;
    expect(message).not.toContain(CLIENT_SECRET);
    expect(message).not.toContain(TOKEN_URL);
  });
});
