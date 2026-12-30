import { Client, Events, GatewayIntentBits } from 'discord.js';
import { loadBotConfig } from './config.js';
import { OidcBotTokenProvider } from './auth/oidcBotTokenProvider.js';
import { AmaneApiClient } from './api/amaneApiClient.js';
import { createInteractionHandler } from './commands/router.js';
import type { BotCommandDeps } from './commands/deps.js';
import { isEntrypoint } from './utils/isEntrypoint.js';

/**
 * Creates the Discord gateway client wired to the Amane interaction router
 * (only the `Guilds` intent is required for slash commands — ADR-010).
 */
export function createBotClient(deps: BotCommandDeps): Client {
  const client = new Client({ intents: [GatewayIntentBits.Guilds] });
  const handleInteraction = createInteractionHandler(deps);

  client.once(Events.ClientReady, (readyClient) => {
    console.log(`[amane-bot] Logged in as ${readyClient.user.tag}`);
  });

  client.on(Events.InteractionCreate, (interaction) => {
    void handleInteraction(interaction);
  });

  return client;
}

async function main(): Promise<void> {
  const config = loadBotConfig();
  const tokenProvider = new OidcBotTokenProvider({
    tokenUrl: config.oidcTokenUrl,
    clientId: config.oidcClientId,
    clientSecret: config.oidcClientSecret,
    ...(config.oidcScope ? { scope: config.oidcScope } : {}),
  });
  const apiClient = new AmaneApiClient({
    baseUrl: config.amaneApiBaseUrl,
    tokenProvider,
  });
  const client = createBotClient({
    apiClient,
    defaultLocale: config.defaultLocale,
  });

  const shutdown = (): void => {
    void client.destroy();
  };
  process.once('SIGINT', shutdown);
  process.once('SIGTERM', shutdown);

  await client.login(config.discordBotToken);
}

if (isEntrypoint(import.meta.url)) {
  void main().catch((error: unknown) => {
    const message = error instanceof Error ? error.message : 'Unknown startup error';
    console.error(`[amane-bot] Startup error: ${message}`);
    process.exitCode = 1;
  });
}
