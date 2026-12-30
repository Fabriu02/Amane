/**
 * OAuth2 Client Credentials (M2M) token provider for the official Amane Discord bot
 * (RN-015, ADR-010). Caches the service JWT in memory and refreshes it proactively
 * before expiration, deduplicating concurrent refresh calls.
 */

export interface BotTokenProvider {
  getAccessToken(): Promise<string>;
  invalidate(): void;
}

export interface OidcBotTokenProviderOptions {
  tokenUrl: string;
  clientId: string;
  clientSecret: string;
  scope?: string;
  refreshSkewSeconds?: number;
  fetchFn?: typeof fetch;
  nowFn?: () => number;
}

interface TokenResponsePayload {
  access_token?: unknown;
  expires_in?: unknown;
  token_type?: unknown;
}

interface CachedToken {
  accessToken: string;
  expiresAtMs: number;
  expiresInMs: number;
}

export class OidcTokenError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'OidcTokenError';
  }
}

const DEFAULT_REFRESH_SKEW_SECONDS = 30;
const DEFAULT_EXPIRES_IN_SECONDS = 300;

export class OidcBotTokenProvider implements BotTokenProvider {
  private readonly tokenUrl: string;
  private readonly clientId: string;
  private readonly clientSecret: string;
  private readonly scope?: string;
  private readonly refreshSkewSeconds: number;
  private readonly fetchFn: typeof fetch;
  private readonly nowFn: () => number;

  private cachedToken: CachedToken | null = null;
  private inFlightPromise: Promise<string> | null = null;

  constructor(options: OidcBotTokenProviderOptions) {
    this.tokenUrl = options.tokenUrl;
    this.clientId = options.clientId;
    this.clientSecret = options.clientSecret;
    this.scope = options.scope;
    this.refreshSkewSeconds = options.refreshSkewSeconds ?? DEFAULT_REFRESH_SKEW_SECONDS;
    this.fetchFn = options.fetchFn ?? fetch;
    this.nowFn = options.nowFn ?? Date.now;
  }

  async getAccessToken(): Promise<string> {
    if (this.cachedToken && this.isCacheUsable(this.cachedToken)) {
      return this.cachedToken.accessToken;
    }

    if (this.inFlightPromise) {
      return this.inFlightPromise;
    }

    const request = this.requestNewToken();
    this.inFlightPromise = request;
    try {
      return await request;
    } finally {
      if (this.inFlightPromise === request) {
        this.inFlightPromise = null;
      }
    }
  }

  invalidate(): void {
    this.cachedToken = null;
  }

  private isCacheUsable(token: CachedToken): boolean {
    const skewMs = Math.min(
      this.refreshSkewSeconds * 1000,
      Math.floor(token.expiresInMs / 2),
    );
    return this.nowFn() < token.expiresAtMs - skewMs;
  }

  private async requestNewToken(): Promise<string> {
    const form = new URLSearchParams({
      grant_type: 'client_credentials',
      client_id: this.clientId,
      client_secret: this.clientSecret,
    });
    if (this.scope) {
      form.set('scope', this.scope);
    }

    let response: Response;
    try {
      response = await this.fetchFn(this.tokenUrl, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/x-www-form-urlencoded',
          Accept: 'application/json',
        },
        body: form.toString(),
      });
    } catch {
      throw new OidcTokenError('Could not reach the OIDC token endpoint.');
    }

    if (!response.ok) {
      throw new OidcTokenError(
        `OIDC token request failed with HTTP status ${response.status}.`,
      );
    }

    let payload: TokenResponsePayload;
    try {
      payload = (await response.json()) as TokenResponsePayload;
    } catch {
      throw new OidcTokenError('OIDC token endpoint returned an invalid response.');
    }

    const accessToken = payload?.access_token;
    if (typeof accessToken !== 'string' || accessToken.trim().length === 0) {
      throw new OidcTokenError('OIDC token endpoint did not return an access_token.');
    }

    const expiresInSeconds =
      typeof payload.expires_in === 'number' && Number.isFinite(payload.expires_in) && payload.expires_in > 0
        ? payload.expires_in
        : DEFAULT_EXPIRES_IN_SECONDS;
    const expiresInMs = Math.floor(expiresInSeconds * 1000);
    const now = this.nowFn();

    this.cachedToken = {
      accessToken,
      expiresAtMs: now + expiresInMs,
      expiresInMs,
    };

    return accessToken;
  }
}
