import { describe, expect, it } from 'vitest';
import { BotConfigError, loadBotConfig } from '../src/config.js';

const REQUIRED_ENV = {
  DISCORD_BOT_TOKEN: 'bot-token',
  DISCORD_APPLICATION_ID: 'app-id',
  OIDC_TOKEN_URL: 'http://idp.test/token',
  OIDC_CLIENT_SECRET: 'client-secret',
};

describe('loadBotConfig', () => {
  it('applies safe defaults and strips trailing slashes from the API base URL', () => {
    const config = loadBotConfig({
      ...REQUIRED_ENV,
      AMANE_API_BASE_URL: 'http://localhost:8080/api/v1///',
      OIDC_SCOPE: ' bot:act-as ',
      DISCORD_DEV_GUILD_ID: ' 42 ',
    });

    expect(config).toEqual({
      discordBotToken: 'bot-token',
      discordApplicationId: 'app-id',
      discordDevGuildId: '42',
      amaneApiBaseUrl: 'http://localhost:8080/api/v1',
      oidcTokenUrl: 'http://idp.test/token',
      oidcClientId: 'amane-discord-bot',
      oidcClientSecret: 'client-secret',
      oidcScope: 'bot:act-as',
      defaultLocale: 'es',
    });
  });

  it('supports English default locale and custom OIDC client id', () => {
    const config = loadBotConfig({
      ...REQUIRED_ENV,
      OIDC_CLIENT_ID: 'custom-bot',
      DEFAULT_LOCALE: 'EN',
    });

    expect(config.oidcClientId).toBe('custom-bot');
    expect(config.defaultLocale).toBe('en');
    expect(config.amaneApiBaseUrl).toBe('http://localhost:8080/api/v1');
    expect(config.discordDevGuildId).toBeUndefined();
    expect(config.oidcScope).toBeUndefined();
  });

  it.each([
    'DISCORD_BOT_TOKEN',
    'DISCORD_APPLICATION_ID',
    'OIDC_TOKEN_URL',
    'OIDC_CLIENT_SECRET',
  ])('throws a clear BotConfigError when %s is missing', (key) => {
    const env: NodeJS.ProcessEnv = { ...REQUIRED_ENV };
    delete env[key];

    expect(() => loadBotConfig(env)).toThrow(BotConfigError);
    expect(() => loadBotConfig(env)).toThrow(key);
  });
});
