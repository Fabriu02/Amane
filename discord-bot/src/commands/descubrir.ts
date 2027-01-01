import { EmbedBuilder, type ChatInputCommandInteraction } from 'discord.js';
import type { BotCommandDeps } from './deps.js';
import { buildReplyOptions } from './reply.js';
import { AMANE_CRIMSON, truncateEmbedTitle, truncateEmbedValue } from './shared.js';
import { formatApiError, resolveInteractionLang } from '../i18n/messages.js';

/**
 * `/descubrir` handler (F-BOT-007, F-REC-001, RN-037..038, ADR-010).
 * Always ephemeral to keep personal affinity recommendations private.
 */
export async function handleDescubrirCommand(
  interaction: ChatInputCommandInteraction,
  { apiClient, defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);

  try {
    const discovery = await apiClient.getDiscovery(interaction.user.id, lang);

    const embed = new EmbedBuilder()
      .setColor(AMANE_CRIMSON)
      .setTitle(
        lang === 'es'
          ? '✨ Descubrimiento por Afinidad'
          : '✨ Affinity Discovery',
      );

    const coldStartNote = discovery.coldStart
      ? lang === 'es'
        ? '💡 *Modo inicial: califica al menos 3 animes con nota ≥ 7 para calibrar aún mejor estas sugerencias a tus gustos.*'
        : '💡 *Starter mode: rate at least 3 anime ≥ 7 to calibrate these suggestions even closer to your taste.*'
      : undefined;

    const items = discovery.items.slice(0, 5);
    if (items.length === 0) {
      const emptyMsg =
        lang === 'es'
          ? 'No hay sugerencias disponibles por ahora. Añade o califica más animes en tu lista.'
          : 'No suggestions available right now. Add or rate more anime on your list.';
      embed.setDescription(coldStartNote ? `${coldStartNote}\n\n${emptyMsg}` : emptyMsg);
    } else {
      if (coldStartNote) {
        embed.setDescription(coldStartNote);
      }
      for (const item of items) {
        embed.addFields({
          name: truncateEmbedTitle(`${item.anime.canonicalTitle} (${item.anime.format})`),
          value: truncateEmbedValue(item.explanation),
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
