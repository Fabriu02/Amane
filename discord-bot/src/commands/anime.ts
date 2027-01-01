import {
  EmbedBuilder,
  type AutocompleteInteraction,
  type ChatInputCommandInteraction,
} from 'discord.js';
import type { BotCommandDeps } from './deps.js';
import type { AnimeDetail, AnimeEpisodesOverviewResponse } from '../api/types.js';
import { buildReplyOptions, truncateChoiceName } from './reply.js';
import {
  AMANE_CRIMSON,
  animeTitleMatches,
  isUuid,
  isValidHttpUrl,
  truncateEmbedTitle,
  truncateEmbedValue,
} from './shared.js';
import {
  formatApiError,
  formatErrorCode,
  resolveInteractionLang,
  type BotLang,
} from '../i18n/messages.js';

/**
 * Public autocomplete for `/anime anime:<búsqueda>` using GUEST `/catalog/suggest` (F-BOT-005).
 */
export async function handleAnimeAutocomplete(
  interaction: AutocompleteInteraction,
  { apiClient, defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);
  let choices: { name: string; value: string }[] = [];

  try {
    const focused = String(interaction.options.getFocused(true).value ?? '').trim();
    if (focused.length > 0) {
      const result = await apiClient.suggestAnimesPublic(focused, 10, lang);
      choices = result.items.slice(0, 10).map((item) => ({
        name: truncateChoiceName(`${item.canonicalTitle} [${item.format}]`),
        value: item.id,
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

function buildDescription(detail: AnimeDetail, lang: BotLang): string {
  const lines: string[] = [];
  if (
    detail.englishTitle &&
    detail.englishTitle.trim().toLowerCase() !== detail.canonicalTitle.trim().toLowerCase()
  ) {
    lines.push(`*${detail.englishTitle}*`);
  }
  const epLabel =
    lang === 'es'
      ? `${detail.totalEpisodes ?? '?'} eps`
      : `${detail.totalEpisodes ?? '?'} eps`;
  const parts = [detail.format, detail.airingStatus, epLabel];
  if (detail.season && detail.seasonYear) {
    parts.push(`${detail.season} ${detail.seasonYear}`);
  } else if (detail.seasonYear) {
    parts.push(String(detail.seasonYear));
  }
  lines.push(parts.join(' · '));
  return lines.join('\n');
}

function formatScoreField(detail: AnimeDetail, lang: BotLang): string {
  const parts: string[] = [];
  const amaneScore = detail.amaneMetric?.amaneScore ?? detail.amaneScore;
  const voteCount = detail.amaneMetric?.voteCount ?? detail.amaneScoreCount;

  if (typeof amaneScore === 'number') {
    const votesSuffix =
      typeof voteCount === 'number'
        ? lang === 'es'
          ? ` (${voteCount} votos)`
          : ` (${voteCount} votes)`
        : '';
    parts.push(`Amane: **${amaneScore.toFixed(2)}**${votesSuffix}`);
  }
  if (typeof detail.globalScore === 'number') {
    parts.push(`Global: ⭐ **${detail.globalScore.toFixed(2)}**`);
  }
  if (parts.length === 0) {
    return lang === 'es' ? 'Sin calificaciones aún' : 'No ratings yet';
  }
  return parts.join('\n');
}

/**
 * `/anime` handler (F-BOT-005, ADR-010, ADR-012).
 * Works in GUEST mode without a linked Amane account. Public catalog reply when `publico: true`.
 */
export async function handleAnimeCommand(
  interaction: ChatInputCommandInteraction,
  { apiClient, defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);

  try {
    const animeInput = (interaction.options.getString('anime') ?? '').trim();
    const publico = interaction.options.getBoolean('publico') ?? false;

    if (animeInput.length === 0) {
      await interaction.reply(
        buildReplyOptions({ content: formatErrorCode('ANIME_NOT_FOUND', lang), ephemeral: true }),
      );
      return;
    }

    let animeId = animeInput;
    if (!isUuid(animeInput)) {
      const suggestions = await apiClient.suggestAnimesPublic(animeInput, 5, lang);
      const match =
        suggestions.items.find((item) => animeTitleMatches(item, animeInput)) ??
        suggestions.items[0];
      if (!match) {
        await interaction.reply(
          buildReplyOptions({ content: formatErrorCode('ANIME_NOT_FOUND', lang), ephemeral: true }),
        );
        return;
      }
      animeId = match.id;
    }

    const detail = await apiClient.getAnimeDetailPublic(animeId, lang);

    let episodesOverview: AnimeEpisodesOverviewResponse | null = null;
    try {
      episodesOverview = await apiClient.getAnimeEpisodesPublic(animeId, lang);
    } catch {
      episodesOverview = null;
    }

    const embed = new EmbedBuilder()
      .setColor(AMANE_CRIMSON)
      .setTitle(truncateEmbedTitle(detail.canonicalTitle))
      .setDescription(buildDescription(detail, lang));

    if (isValidHttpUrl(detail.coverImageUrl)) {
      embed.setThumbnail(detail.coverImageUrl);
    }

    embed.addFields({
      name: lang === 'es' ? '⭐ Puntuación' : '⭐ Score',
      value: formatScoreField(detail, lang),
      inline: true,
    });

    if (typeof detail.rewatchMetric?.rewatchIndex === 'number') {
      embed.addFields({
        name: lang === 'es' ? '🔁 Índice de Revisitado' : '🔁 Rewatch Index',
        value: `${detail.rewatchMetric.rewatchIndex.toFixed(1)}%`,
        inline: true,
      });
    }

    const topEpNum = episodesOverview?.summary.highestRatedEpisodeNumber;
    const topEpScore = episodesOverview?.summary.highestRatedEpisodeScore;
    if (typeof topEpNum === 'number' && typeof topEpScore === 'number') {
      embed.addFields({
        name: lang === 'es' ? '🏆 Mejor Episodio (IMDb)' : '🏆 Top Episode (IMDb)',
        value: `Ep. #${topEpNum} — ⭐ ${topEpScore.toFixed(2)}`,
        inline: true,
      });
    }

    if (detail.genres && detail.genres.length > 0) {
      embed.addFields({
        name: lang === 'es' ? '🏷️ Géneros' : '🏷️ Genres',
        value: truncateEmbedValue(detail.genres.join(', ')),
        inline: false,
      });
    }

    if (detail.studios && detail.studios.length > 0) {
      embed.addFields({
        name: lang === 'es' ? '🎬 Estudios' : '🎬 Studios',
        value: truncateEmbedValue(detail.studios.join(', ')),
        inline: false,
      });
    }

    await interaction.reply(buildReplyOptions({ embeds: [embed], ephemeral: !publico }));
  } catch (error) {
    await interaction.reply(
      buildReplyOptions({ content: formatApiError(error, lang), ephemeral: true }),
    );
  }
}
