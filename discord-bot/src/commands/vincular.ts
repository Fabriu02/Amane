import type { ChatInputCommandInteraction } from 'discord.js';
import type { BotCommandDeps } from './deps.js';
import { buildReplyOptions } from './reply.js';
import { formatApiError, resolveInteractionLang } from '../i18n/messages.js';

/**
 * `/vincular` handler (F-BOT-001, ADR-010).
 * Always ephemeral, both on success and on error.
 */
export async function handleVincularCommand(
  interaction: ChatInputCommandInteraction,
  { apiClient, defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);
  try {
    const rawCode = interaction.options.getString('codigo') ?? '';
    const code = rawCode.trim().toUpperCase();
    const result = await apiClient.redeemDiscordLink(code, interaction.user.id, lang);
    const content =
      lang === 'es'
        ? `✅ Tu cuenta de Discord quedó vinculada con **@${result.username}** en Amane.`
        : `✅ Your Discord account is now linked to **@${result.username}** on Amane.`;
    await interaction.reply(buildReplyOptions({ content, ephemeral: true }));
  } catch (error) {
    await interaction.reply(
      buildReplyOptions({ content: formatApiError(error, lang), ephemeral: true }),
    );
  }
}
