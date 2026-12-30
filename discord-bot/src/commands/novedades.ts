import type { ChatInputCommandInteraction } from 'discord.js';
import type { BotCommandDeps } from './deps.js';
import { buildReplyOptions, truncateContent } from './reply.js';
import { formatApiError, resolveInteractionLang } from '../i18n/messages.js';
import type { AnimeSummary } from '../api/types.js';

function formatScore(anime: AnimeSummary): string {
  if (typeof anime.amaneScore === 'number') {
    return ` — Amane ${anime.amaneScore.toFixed(2)}`;
  }
  if (typeof anime.globalScore === 'number') {
    return ` — ⭐ ${anime.globalScore.toFixed(2)}`;
  }
  return '';
}

function buildNumberedRanking(items: AnimeSummary[]): string[] {
  return items.map(
    (anime, index) =>
      `${index + 1}. **${anime.canonicalTitle}** (${anime.format})${formatScore(anime)}`,
  );
}

/**
 * `/novedades` handler (F-BOT-004, F-NOT-001, RN-043, ADR-010).
 * Always ephemeral to protect personal sequel feeds in shared channels.
 */
export async function handleNovedadesCommand(
  interaction: ChatInputCommandInteraction,
  { apiClient, defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);

  try {
    const seccion = interaction.options.getString('seccion') ?? 'secuelas';
    let content: string;

    if (seccion === 'top') {
      const top = await apiClient.getCommunityTop(interaction.user.id, 10, lang);
      const items = top.items.slice(0, 10);
      if (items.length === 0) {
        content =
          lang === 'es'
            ? '🏆 El Top Comunitario de Amane está vacío por ahora.'
            : '🏆 The Amane Community Top is empty for now.';
      } else {
        const header =
          lang === 'es'
            ? '🏆 **Top Comunitario de Amane**'
            : '🏆 **Amane Community Top**';
        content = `${header}\n${buildNumberedRanking(items).join('\n')}`;
      }
    } else if (seccion === 'tendencias') {
      const feed = await apiClient.getTrending(interaction.user.id, lang);
      const items = feed.items.slice(0, 10);
      if (items.length === 0) {
        content =
          lang === 'es'
            ? '📈 No hay tendencias disponibles por ahora.'
            : '📈 No trends available right now.';
      } else {
        const header =
          lang === 'es'
            ? '📈 **Tendencias actuales en Amane**'
            : '📈 **Current Amane trends**';
        content = `${header}\n${buildNumberedRanking(items).join('\n')}`;
      }
      if (feed.catalogDegraded) {
        content +=
          lang === 'es'
            ? '\n\n⚠️ El catálogo está en modo degradado; las tendencias pueden estar desactualizadas.'
            : '\n\n⚠️ The catalog is in degraded mode; trends may be outdated.';
      }
    } else {
      const page = await apiClient.getSequelAlerts(interaction.user.id, 10, lang);
      const items = page.content.slice(0, 10);
      if (items.length === 0) {
        content =
          lang === 'es'
            ? '🔔 No tienes alertas de secuelas por ahora.'
            : '🔔 You have no sequel alerts right now.';
      } else {
        const lines = items.map((item) =>
          lang === 'es'
            ? `• **${item.sequelAnime.canonicalTitle}** (${item.relationType}, ${item.sequelAnime.format}, ${item.sequelAnime.airingStatus}) — secuela de *${item.followedAnime.canonicalTitle}*`
            : `• **${item.sequelAnime.canonicalTitle}** (${item.relationType}, ${item.sequelAnime.format}, ${item.sequelAnime.airingStatus}) — sequel to *${item.followedAnime.canonicalTitle}*`,
        );
        const header =
          lang === 'es'
            ? '🔔 **Secuelas de tus animes seguidos**'
            : '🔔 **Sequels of your followed anime**';
        content = `${header}\n${lines.join('\n')}`;
      }
    }

    await interaction.reply(
      buildReplyOptions({ content: truncateContent(content), ephemeral: true }),
    );
  } catch (error) {
    await interaction.reply(
      buildReplyOptions({ content: formatApiError(error, lang), ephemeral: true }),
    );
  }
}
