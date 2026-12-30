import type { AutocompleteInteraction, ChatInputCommandInteraction } from 'discord.js';
import type { BotCommandDeps } from './deps.js';
import { animeTitleMatches, isUuid } from './shared.js';
import { buildReplyOptions, truncateChoiceName, truncateContent } from './reply.js';
import { formatApiError, formatErrorCode, resolveInteractionLang } from '../i18n/messages.js';

/**
 * Autocomplete for `/recomendar anime:<búsqueda>` using `/catalog/suggest` (F-BOT-003).
 */
export async function handleRecomendarAutocomplete(
  interaction: AutocompleteInteraction,
  { apiClient, defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);
  let choices: { name: string; value: string }[] = [];

  try {
    const focused = String(interaction.options.getFocused(true).value ?? '').trim();
    if (focused.length > 0) {
      const result = await apiClient.suggestAnimes(interaction.user.id, focused, 10, lang);
      choices = result.items.slice(0, 10).map((anime) => ({
        name: truncateChoiceName(`${anime.canonicalTitle} [${anime.format}]`),
        value: anime.id,
      }));
    }
  } catch {
    choices = [];
  }

  try {
    await interaction.respond(choices);
  } catch {
    // Interaction may have expired; autocomplete errors must never bubble up.
  }
}

/**
 * `/recomendar` handler (F-BOT-003, RN-005..008, RN-031, RN-033..034, ADR-010).
 * Always ephemeral on both success and error to protect privacy and silent blocks.
 */
export async function handleRecomendarCommand(
  interaction: ChatInputCommandInteraction,
  { apiClient, defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);
  const replyEphemeral = async (content: string): Promise<void> => {
    await interaction.reply(
      buildReplyOptions({ content: truncateContent(content), ephemeral: true }),
    );
  };

  try {
    const animeInput = (interaction.options.getString('anime') ?? '').trim();
    const motivo = (interaction.options.getString('motivo') ?? '').trim();
    const discordUser = interaction.options.getUser('usuario_discord');
    const amaneUsername = (interaction.options.getString('username_amane') ?? '').trim();
    const confirmarAbandonado = interaction.options.getBoolean('confirmar_abandonado') ?? false;

    const hasDiscordUser = discordUser !== null;
    const hasAmaneUsername = amaneUsername.length > 0;
    if (hasDiscordUser === hasAmaneUsername) {
      const content =
        lang === 'es'
          ? 'Indica exactamente un destinatario: menciona a un miembro con `usuario_discord` o escribe su `username_amane` (no ambos).'
          : 'Specify exactly one recipient: mention a member with `usuario_discord` or provide their `username_amane` (not both).';
      await replyEphemeral(content);
      return;
    }

    if (motivo.length < 10 || motivo.length > 280) {
      await replyEphemeral(formatErrorCode('INVALID_RECOMMENDATION_REASON', lang));
      return;
    }

    if (animeInput.length === 0) {
      await replyEphemeral(formatErrorCode('ANIME_NOT_FOUND', lang));
      return;
    }

    let recipientUsername = amaneUsername;
    if (discordUser) {
      const resolved = await apiClient.resolveDiscordUser(
        interaction.user.id,
        discordUser.id,
        lang,
      );
      recipientUsername = resolved.username;
    }

    let animeId = animeInput;
    let animeTitle: string | undefined;
    if (!isUuid(animeInput)) {
      const suggestions = await apiClient.suggestAnimes(interaction.user.id, animeInput, 5, lang);
      const match =
        suggestions.items.find((anime) => animeTitleMatches(anime, animeInput)) ??
        suggestions.items[0];
      if (!match) {
        await replyEphemeral(formatErrorCode('ANIME_NOT_FOUND', lang));
        return;
      }
      animeId = match.id;
      animeTitle = match.canonicalTitle;
    }

    const sent = await apiClient.sendRecommendation(
      interaction.user.id,
      {
        recipientUsername,
        animeId,
        reason: motivo,
        confirmIfDropped: confirmarAbandonado,
      },
      lang,
    );

    const recipient = sent.recipientUsername || recipientUsername;
    const title = sent.anime?.canonicalTitle ?? animeTitle ?? (lang === 'es' ? 'el anime' : 'the anime');
    const content =
      lang === 'es'
        ? `✅ Recomendación enviada al buzón de **@${recipient}**: **${title}**.\nMotivo: ${motivo}`
        : `✅ Recommendation sent to **@${recipient}**'s inbox: **${title}**.\nReason: ${motivo}`;
    await replyEphemeral(content);
  } catch (error) {
    await replyEphemeral(formatApiError(error, lang));
  }
}
