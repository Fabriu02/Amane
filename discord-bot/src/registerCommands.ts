import { REST, Routes } from 'discord.js';
import { loadBotConfig, type BotConfig } from './config.js';
import { buildSlashCommands } from './commands/definitions.js';
import { isEntrypoint } from './utils/isEntrypoint.js';

export type RegisterCommandsConfig = Pick<
  BotConfig,
  'discordBotToken' | 'discordApplicationId' | 'discordDevGuildId'
>;

/**
 * Registers the official Amane slash commands globally, or instantly in a development guild
 * when `DISCORD_DEV_GUILD_ID` is configured (F-BOT-001..004, ADR-010).
 */
export async function registerSlashCommands(
  config: RegisterCommandsConfig = loadBotConfig(),
): Promise<void> {
  const body = buildSlashCommands().map((command) => command.toJSON());
  const rest = new REST({ version: '10' }).setToken(config.discordBotToken);

  if (config.discordDevGuildId) {
    await rest.put(
      Routes.applicationGuildCommands(config.discordApplicationId, config.discordDevGuildId),
      { body },
    );
    console.log(
      `[amane-bot] ${body.length} slash commands registered in dev guild ${config.discordDevGuildId}.`,
    );
    return;
  }

  await rest.put(Routes.applicationCommands(config.discordApplicationId), { body });
  console.log(`[amane-bot] ${body.length} global slash commands registered.`);
}

if (isEntrypoint(import.meta.url)) {
  void registerSlashCommands().catch((error: unknown) => {
    const message = error instanceof Error ? error.message : 'Unknown registration error';
    console.error(`[amane-bot] Error registering slash commands: ${message}`);
    process.exitCode = 1;
  });
}
