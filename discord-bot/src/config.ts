import type { BotLang } from './i18n/messages.js';

export interface BotConfig {
  discordBotToken: string;
  discordApplicationId: string;
  discordDevGuildId?: string;
  amaneApiBaseUrl: string;
  oidcTokenUrl: string;
  oidcClientId: string;
  oidcClientSecret: string;
  oidcScope?: string;
  defaultLocale: BotLang;
}

export class BotConfigError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'BotConfigError';
  }
}

const DEFAULT_API_BASE_URL = 'http://localhost:8080/api/v1';
const DEFAULT_OIDC_CLIENT_ID = 'amane-discord-bot';
const DEFAULT_LOCALE: BotLang = 'es';

function requireEnv(env: NodeJS.ProcessEnv, key: string): string {
  const value = env[key]?.trim();
  if (!value) {
    throw new BotConfigError(`Missing required environment variable: ${key}`);
  }
  return value;
}

function optionalEnv(env: NodeJS.ProcessEnv, key: string): string | undefined {
  const value = env[key]?.trim();
  return value ? value : undefined;
}

function normalizeBaseUrl(value: string): string {
  return value.replace(/\/+$/, '');
}

function parseDefaultLocale(value: string | undefined): BotLang {
  if (!value) {
    return DEFAULT_LOCALE;
  }
  const normalized = value.toLowerCase();
  return normalized === 'en' ? 'en' : 'es';
}

export function loadBotConfig(env: NodeJS.ProcessEnv = process.env): BotConfig {
  const discordBotToken = requireEnv(env, 'DISCORD_BOT_TOKEN');
  const discordApplicationId = requireEnv(env, 'DISCORD_APPLICATION_ID');
  const oidcTokenUrl = requireEnv(env, 'OIDC_TOKEN_URL');
  const oidcClientSecret = requireEnv(env, 'OIDC_CLIENT_SECRET');

  const rawBaseUrl = optionalEnv(env, 'AMANE_API_BASE_URL') ?? DEFAULT_API_BASE_URL;
  const oidcClientId = optionalEnv(env, 'OIDC_CLIENT_ID') ?? DEFAULT_OIDC_CLIENT_ID;
  const oidcScope = optionalEnv(env, 'OIDC_SCOPE');
  const discordDevGuildId = optionalEnv(env, 'DISCORD_DEV_GUILD_ID');
  const defaultLocale = parseDefaultLocale(optionalEnv(env, 'DEFAULT_LOCALE'));

  return {
    discordBotToken,
    discordApplicationId,
    ...(discordDevGuildId ? { discordDevGuildId } : {}),
    amaneApiBaseUrl: normalizeBaseUrl(rawBaseUrl),
    oidcTokenUrl,
    oidcClientId,
    oidcClientSecret,
    ...(oidcScope ? { oidcScope } : {}),
    defaultLocale,
  };
}
