import type { ChatInputCommandInteraction, Interaction } from 'discord.js';
import type { BotCommandDeps } from './deps.js';
import { handleVincularCommand } from './vincular.js';
import { handleViendoAutocomplete, handleViendoCommand } from './viendo.js';
import { handleRecomendarAutocomplete, handleRecomendarCommand } from './recomendar.js';
import { handleNovedadesCommand } from './novedades.js';
import { handleAyudaCommand } from './ayuda.js';
import { handlePerfilCommand } from './perfil.js';
import { handleAnimeAutocomplete, handleAnimeCommand } from './anime.js';
import { handleBuzonAutocomplete, handleBuzonCommand } from './buzon.js';
import { handleDescubrirCommand } from './descubrir.js';
import { buildReplyOptions } from './reply.js';
import {
  formatErrorCode,
  formatUnknownCommand,
  resolveInteractionLang,
  type BotLang,
} from '../i18n/messages.js';

async function replyEphemeralSafe(
  interaction: ChatInputCommandInteraction,
  content: string,
): Promise<void> {
  const options = buildReplyOptions({ content, ephemeral: true });
  if (interaction.replied || interaction.deferred) {
    await interaction.followUp(options);
  } else {
    await interaction.reply(options);
  }
}

async function handleUnexpectedFailure(
  interaction: Interaction,
  defaultLocale: BotLang,
): Promise<void> {
  try {
    if (interaction.isAutocomplete()) {
      if (!interaction.responded) {
        await interaction.respond([]);
      }
      return;
    }
    if (interaction.isRepliable()) {
      const lang = resolveInteractionLang(interaction.locale, defaultLocale);
      const options = buildReplyOptions({
        content: formatErrorCode('INTERNAL_SERVER_ERROR', lang),
        ephemeral: true,
      });
      if (interaction.replied || interaction.deferred) {
        await interaction.followUp(options);
      } else {
        await interaction.reply(options);
      }
    }
  } catch {
    // Best-effort safety net: never rethrow from the interaction router.
  }
}

/**
 * Creates the Discord interaction handler routing autocomplete and slash commands
 * (F-BOT-001..004, ADR-010). Unexpected exceptions become safe ephemeral replies.
 */
export function createInteractionHandler(
  deps: BotCommandDeps,
): (interaction: Interaction) => Promise<void> {
  return async function handleInteraction(interaction: Interaction): Promise<void> {
    try {
      if (interaction.isAutocomplete()) {
        if (interaction.commandName === 'viendo') {
          await handleViendoAutocomplete(interaction, deps);
          return;
        }
        if (interaction.commandName === 'recomendar') {
          await handleRecomendarAutocomplete(interaction, deps);
          return;
        }
        if (interaction.commandName === 'anime') {
          await handleAnimeAutocomplete(interaction, deps);
          return;
        }
        if (interaction.commandName === 'buzon') {
          await handleBuzonAutocomplete(interaction, deps);
          return;
        }
        if (!interaction.responded) {
          await interaction.respond([]);
        }
        return;
      }

      if (interaction.isChatInputCommand()) {
        switch (interaction.commandName) {
          case 'vincular':
            await handleVincularCommand(interaction, deps);
            return;
          case 'viendo':
            await handleViendoCommand(interaction, deps);
            return;
          case 'recomendar':
            await handleRecomendarCommand(interaction, deps);
            return;
          case 'novedades':
            await handleNovedadesCommand(interaction, deps);
            return;
          case 'ayuda':
            await handleAyudaCommand(interaction, deps);
            return;
          case 'perfil':
            await handlePerfilCommand(interaction, deps);
            return;
          case 'anime':
            await handleAnimeCommand(interaction, deps);
            return;
          case 'buzon':
            await handleBuzonCommand(interaction, deps);
            return;
          case 'descubrir':
            await handleDescubrirCommand(interaction, deps);
            return;
          default: {
            const lang = resolveInteractionLang(interaction.locale, deps.defaultLocale);
            await replyEphemeralSafe(interaction, formatUnknownCommand(lang));
            return;
          }
        }
      }
    } catch {
      await handleUnexpectedFailure(interaction, deps.defaultLocale);
    }
  };
}
