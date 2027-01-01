import { EmbedBuilder, type ChatInputCommandInteraction } from 'discord.js';
import type { BotCommandDeps } from './deps.js';
import type { PublicUserProfile } from '../api/types.js';
import { buildReplyOptions, truncateContent } from './reply.js';
import { AMANE_CRIMSON, truncateEmbedValue } from './shared.js';
import {
  formatApiError,
  formatErrorCode,
  resolveInteractionLang,
  type BotLang,
} from '../i18n/messages.js';

function formatMinutesToDaysHours(minutes: number, lang: BotLang): string {
  const safeMinutes = Math.max(0, Math.floor(minutes));
  const totalHours = Math.floor(safeMinutes / 60);
  const days = Math.floor(totalHours / 24);
  const hours = totalHours % 24;
  return lang === 'es' ? `${days} d ${hours} h` : `${days} d ${hours} h`;
}

function buildProfileEmbed(profile: PublicUserProfile, lang: BotLang): EmbedBuilder {
  const embed = new EmbedBuilder()
    .setColor(AMANE_CRIMSON)
    .setTitle(`👤 @${profile.username}`);

  if (profile.canViewContent === false) {
    const privateMsg =
      lang === 'es'
        ? `🔒 La lista y estadísticas de **@${profile.username}** son privadas (\`${profile.listVisibility}\`).`
        : `🔒 **@${profile.username}**'s list and stats are private (\`${profile.listVisibility}\`).`;
    embed.setDescription(profile.bio ? `${profile.bio}\n\n${privateMsg}` : privateMsg);
    return embed;
  }

  if (profile.bio) {
    embed.setDescription(truncateEmbedValue(profile.bio, 1000));
  }

  const { stats } = profile;
  const watchTime = formatMinutesToDaysHours(stats.totalMinutesWatched ?? 0, lang);
  embed.addFields({
    name: lang === 'es' ? '⏱️ Tiempo visto y progreso' : '⏱️ Watch Time & Progress',
    value:
      lang === 'es'
        ? `**${watchTime}** · ${stats.totalEpisodesWatched} eps · ${stats.totalRewatches} rewatches`
        : `**${watchTime}** · ${stats.totalEpisodesWatched} eps · ${stats.totalRewatches} rewatches`,
    inline: false,
  });

  const completionText =
    typeof stats.completionRatePercent === 'number'
      ? ` · ${stats.completionRatePercent.toFixed(1)}%`
      : '';
  embed.addFields({
    name: lang === 'es' ? '📊 Distribución de lista' : '📊 List Breakdown',
    value:
      lang === 'es'
        ? `Viendo: **${stats.watchingCount}** · Completados: **${stats.completedCount}** · Pendientes: **${stats.planningCount}**\nEn pausa: **${stats.onHoldCount ?? 0}** · Abandonados: **${stats.droppedCount ?? 0}** · Total: **${stats.totalEntries}**${completionText}`
        : `Watching: **${stats.watchingCount}** · Completed: **${stats.completedCount}** · Plan to Watch: **${stats.planningCount}**\nOn Hold: **${stats.onHoldCount ?? 0}** · Dropped: **${stats.droppedCount ?? 0}** · Total: **${stats.totalEntries}**${completionText}`,
    inline: false,
  });

  const scoreValue =
    typeof stats.meanScore === 'number'
      ? lang === 'es'
        ? `⭐ **${stats.meanScore.toFixed(2)}** / 10 (${stats.scoredEntriesCount ?? 0} calificados)`
        : `⭐ **${stats.meanScore.toFixed(2)}** / 10 (${stats.scoredEntriesCount ?? 0} rated)`
      : lang === 'es'
        ? 'Sin calificaciones'
        : 'No ratings yet';
  embed.addFields({
    name: lang === 'es' ? '⭐ Nota media' : '⭐ Mean Score',
    value: scoreValue,
    inline: true,
  });

  if (
    profile.socialContext &&
    profile.socialContext.relationship !== 'SELF' &&
    typeof profile.socialContext.compatibilityPercent === 'number'
  ) {
    const shared = profile.socialContext.sharedAnimesCount;
    embed.addFields({
      name: lang === 'es' ? '🤝 Compatibilidad contigo' : '🤝 Taste Compatibility',
      value:
        lang === 'es'
          ? `**${profile.socialContext.compatibilityPercent.toFixed(1)}%** (${shared} animes en común)`
          : `**${profile.socialContext.compatibilityPercent.toFixed(1)}%** (${shared} shared anime)`,
      inline: true,
    });
  }

  if (stats.topGenres && stats.topGenres.length > 0) {
    const genreLines = stats.topGenres
      .slice(0, 5)
      .map((item) => `• ${item.genre} (${item.count})`);
    embed.addFields({
      name: lang === 'es' ? '🏷️ Top Géneros' : '🏷️ Top Genres',
      value: truncateEmbedValue(genreLines.join('\n')),
      inline: true,
    });
  }

  if (stats.topStudios && stats.topStudios.length > 0) {
    const studioLines = stats.topStudios
      .slice(0, 5)
      .map((item) => `• ${item.studio} (${item.count})`);
    embed.addFields({
      name: lang === 'es' ? '🎬 Top Estudios' : '🎬 Top Studios',
      value: truncateEmbedValue(studioLines.join('\n')),
      inline: true,
    });
  }

  if (profile.favorites && profile.favorites.length > 0) {
    const favLines = profile.favorites
      .slice(0, 5)
      .map((fav, idx) => `${idx + 1}. ⭐ **${fav.canonicalTitle}**`);
    embed.addFields({
      name: lang === 'es' ? '🌟 Vitrina de Favoritos' : '🌟 Favorites Showcase',
      value: truncateEmbedValue(favLines.join('\n')),
      inline: false,
    });
  }

  return embed;
}

/**
 * `/perfil` handler (F-BOT-006, F-PRF-001..003, ADR-010, ADR-013, RN-024..025, RN-031, RN-046..047).
 * Own profile respects `publico` only when `listVisibility === 'PUBLIC'`.
 * Third-party profiles are ALWAYS strictly ephemeral.
 */
export async function handlePerfilCommand(
  interaction: ChatInputCommandInteraction,
  { apiClient, defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);
  const discordUserId = interaction.user.id;

  try {
    const discordUser = interaction.options.getUser('usuario_discord');
    const amaneUsername = (interaction.options.getString('username_amane') ?? '').trim();
    const publico = interaction.options.getBoolean('publico') ?? false;

    const hasDiscordUser = discordUser !== null;
    const hasAmaneUsername = amaneUsername.length > 0;
    if (hasDiscordUser && hasAmaneUsername) {
      const content =
        lang === 'es'
          ? 'Indica solo una opción para buscar: `usuario_discord` o `username_amane` (no ambos).'
          : 'Specify only one lookup option: `usuario_discord` or `username_amane` (not both).';
      await interaction.reply(buildReplyOptions({ content, ephemeral: true }));
      return;
    }

    const isThirdPartyLookup = hasDiscordUser || hasAmaneUsername;
    let profile: PublicUserProfile;
    let ephemeral = true;
    let warning: string | undefined;

    if (!isThirdPartyLookup) {
      const me = await apiClient.getMe(discordUserId, lang);
      if (!me.username) {
        await interaction.reply(
          buildReplyOptions({ content: formatErrorCode('ONBOARDING_REQUIRED', lang), ephemeral: true }),
        );
        return;
      }
      profile = await apiClient.getPublicUserProfile(discordUserId, me.username, lang);

      if (publico) {
        if (me.listVisibility === 'PUBLIC') {
          ephemeral = false;
        } else {
          ephemeral = true;
          warning =
            lang === 'es'
              ? '🔒 Se mostró esta respuesta en privado porque tu visibilidad de lista en Amane no es `PUBLIC`.'
              : '🔒 This reply was shown privately because your Amane list visibility is not `PUBLIC`.';
        }
      }
    } else {
      let targetUsername = amaneUsername;
      if (discordUser) {
        const resolved = await apiClient.resolveDiscordUser(discordUserId, discordUser.id, lang);
        targetUsername = resolved.username;
      }
      profile = await apiClient.getPublicUserProfile(discordUserId, targetUsername, lang);

      // Strict ADR-010 rule: third-party profiles are ALWAYS ephemeral even if publico=true.
      ephemeral = true;
      if (publico) {
        warning =
          lang === 'es'
            ? '🔒 Los perfiles de otros usuarios siempre se consultan en privado.'
            : '🔒 Other users’ profiles are always shown privately.';
      }
    }

    const embed = buildProfileEmbed(profile, lang);
    await interaction.reply(
      buildReplyOptions({
        embeds: [embed],
        ...(warning ? { content: truncateContent(warning) } : {}),
        ephemeral,
      }),
    );
  } catch (error) {
    await interaction.reply(
      buildReplyOptions({ content: formatApiError(error, lang), ephemeral: true }),
    );
  }
}
