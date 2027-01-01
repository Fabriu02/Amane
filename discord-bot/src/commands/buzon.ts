import {
  EmbedBuilder,
  type AutocompleteInteraction,
  type ChatInputCommandInteraction,
} from 'discord.js';
import type { BotCommandDeps } from './deps.js';
import { buildReplyOptions, truncateChoiceName } from './reply.js';
import { AMANE_CRIMSON, truncateEmbedTitle, truncateEmbedValue } from './shared.js';
import { formatApiError, resolveInteractionLang } from '../i18n/messages.js';

/**
 * Autocomplete for `/buzon recomendacion:<id>` listing PENDING received recommendations (F-BOT-007).
 */
export async function handleBuzonAutocomplete(
  interaction: AutocompleteInteraction,
  { apiClient, defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);
  let choices: { name: string; value: string }[] = [];

  try {
    const focused = String(interaction.options.getFocused(true).value ?? '')
      .trim()
      .toLowerCase();
    const page = await apiClient.getRecommendationInbox(
      interaction.user.id,
      { direction: 'RECEIVED', status: 'PENDING', size: 25 },
      lang,
    );
    const filtered = focused
      ? page.content.filter((rec) => {
          const titleMatch = rec.anime.canonicalTitle.toLowerCase().includes(focused);
          const senderMatch = (rec.senderUsername ?? '').toLowerCase().includes(focused);
          return titleMatch || senderMatch;
        })
      : page.content;

    const fromWord = lang === 'es' ? 'de' : 'from';
    choices = filtered.slice(0, 25).map((rec) => ({
      name: truncateChoiceName(
        `${rec.anime.canonicalTitle} — ${fromWord} @${rec.senderUsername ?? 'anon'}`,
      ),
      value: rec.id,
    }));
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
 * `/buzon` handler (F-BOT-007, F-SOC-003, RN-009, ADR-010).
 * Always ephemeral to protect social inbox privacy.
 */
export async function handleBuzonCommand(
  interaction: ChatInputCommandInteraction,
  { apiClient, defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);
  const discordUserId = interaction.user.id;

  try {
    const accion = interaction.options.getString('accion') ?? 'listar';
    const recId = interaction.options.getString('recomendacion')?.trim();

    if (accion === 'aceptar' || accion === 'descartar') {
      if (!recId) {
        const content =
          lang === 'es'
            ? 'Selecciona una recomendación pendiente desde el autocompletado del campo `recomendacion`.'
            : 'Select a pending recommendation from the `recomendacion` autocomplete field.';
        await interaction.reply(buildReplyOptions({ content, ephemeral: true }));
        return;
      }

      if (accion === 'aceptar') {
        const accepted = await apiClient.acceptRecommendation(
          discordUserId,
          recId,
          'PLANNING',
          lang,
        );
        const embed = new EmbedBuilder()
          .setColor(AMANE_CRIMSON)
          .setTitle(lang === 'es' ? '✅ Recomendación aceptada' : '✅ Recommendation Accepted')
          .setDescription(
            lang === 'es'
              ? `Añadiste **${accepted.anime.canonicalTitle}** a tu lista en **Pendientes (PLANNING)**${
                  accepted.senderUsername ? ` (recomendado por @${accepted.senderUsername})` : ''
                }.`
              : `Added **${accepted.anime.canonicalTitle}** to your **Plan to Watch (PLANNING)** list${
                  accepted.senderUsername ? ` (recommended by @${accepted.senderUsername})` : ''
                }.`,
          );
        await interaction.reply(buildReplyOptions({ embeds: [embed], ephemeral: true }));
        return;
      }

      await apiClient.dismissRecommendation(discordUserId, recId, lang);
      const embed = new EmbedBuilder()
        .setColor(AMANE_CRIMSON)
        .setTitle(lang === 'es' ? '🗑️ Recomendación descartada' : '🗑️ Recommendation Dismissed')
        .setDescription(
          lang === 'es'
            ? 'La recomendación fue descartada de tu buzón.'
            : 'The recommendation has been dismissed from your inbox.',
        );
      await interaction.reply(buildReplyOptions({ embeds: [embed], ephemeral: true }));
      return;
    }

    const page = await apiClient.getRecommendationInbox(
      discordUserId,
      { direction: 'RECEIVED', status: 'PENDING', size: 10 },
      lang,
    );

    const embed = new EmbedBuilder()
      .setColor(AMANE_CRIMSON)
      .setTitle(
        lang === 'es' ? '💌 Buzón de Recomendaciones' : '💌 Recommendations Inbox',
      );

    if (page.content.length === 0) {
      embed.setDescription(
        lang === 'es'
          ? 'Tu buzón está al día. No tienes recomendaciones pendientes por revisar.'
          : 'Your inbox is up to date. You have no pending recommendations to review.',
      );
    } else {
      embed.setDescription(
        lang === 'es'
          ? `Tienes **${page.content.length}** recomendación(es) pendiente(s). Usa \`/buzon accion:aceptar\` o \`/buzon accion:descartar\`.`
          : `You have **${page.content.length}** pending recommendation(s). Use \`/buzon accion:aceptar\` or \`/buzon accion:descartar\`.`,
      );
      for (const rec of page.content.slice(0, 10)) {
        const sender = rec.senderUsername ? `@${rec.senderUsername}` : 'anon';
        embed.addFields({
          name: truncateEmbedTitle(
            `${rec.anime.canonicalTitle} (${rec.anime.format}) — ${
              lang === 'es' ? 'de' : 'from'
            } ${sender}`,
          ),
          value: truncateEmbedValue(rec.reason),
          inline: false,
        });
      }
    }

    await interaction.reply(buildReplyOptions({ embeds: [embed], ephemeral: true }));
  } catch (error) {
    await interaction.reply(
      buildReplyOptions({ content: formatApiError(error, lang), ephemeral: true }),
    );
  }
}
