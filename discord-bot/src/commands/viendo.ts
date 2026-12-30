import type { AutocompleteInteraction, ChatInputCommandInteraction } from 'discord.js';
import type { BotCommandDeps } from './deps.js';
import { animeTitleMatches, isUuid } from './shared.js';
import { buildReplyOptions, truncateChoiceName, truncateContent } from './reply.js';
import { formatApiError, resolveInteractionLang, type BotLang } from '../i18n/messages.js';
import type { AmaneApiClient } from '../api/amaneApiClient.js';

/**
 * Autocomplete for `/viendo anime:<búsqueda>` (F-BOT-002).
 * Returns up to 25 WATCHING entries; failures never throw and respond with [].
 */
export async function handleViendoAutocomplete(
  interaction: AutocompleteInteraction,
  { apiClient, defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);
  let choices: { name: string; value: string }[] = [];

  try {
    const focused = String(interaction.options.getFocused(true).value ?? '').trim();
    const page = await apiClient.getMyList(
      interaction.user.id,
      { status: 'WATCHING', q: focused || undefined, size: 25 },
      lang,
    );
    choices = page.content.slice(0, 25).map((entry) => ({
      name: truncateChoiceName(
        `${entry.anime.canonicalTitle} (${entry.episodesWatched}/${entry.anime.totalEpisodes ?? '?'})`,
      ),
      value: entry.anime.id,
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

async function replyWithPrivacy(
  interaction: ChatInputCommandInteraction,
  discordUserId: string,
  publico: boolean,
  baseContent: string,
  apiClient: AmaneApiClient,
  lang: BotLang,
): Promise<void> {
  let ephemeral = true;
  let warning: string | undefined;

  if (publico) {
    const me = await apiClient.getMe(discordUserId, lang);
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

  const content = truncateContent(warning ? `${baseContent}\n\n${warning}` : baseContent);
  await interaction.reply(buildReplyOptions({ content, ephemeral }));
}

/**
 * `/viendo` handler (F-BOT-002, RN-002..003, RN-024..025, RN-039..042).
 * Ephemeral by default; public only when `publico: true` AND `listVisibility === 'PUBLIC'`.
 * Personal notes are never rendered under any circumstance (RN-025).
 */
export async function handleViendoCommand(
  interaction: ChatInputCommandInteraction,
  { apiClient, defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);
  const discordUserId = interaction.user.id;

  try {
    const accionRaw = interaction.options.getString('accion');
    const animeOption = interaction.options.getString('anime')?.trim() || undefined;
    const publico = interaction.options.getBoolean('publico') ?? false;
    const accion = accionRaw ?? 'ver';
    const shouldIncrement = accion === 'sumar' || (accionRaw === null && animeOption !== undefined);

    if (shouldIncrement) {
      if (!animeOption) {
        const content =
          lang === 'es'
            ? 'Selecciona un anime del autocompletado para sumar +1 episodio.'
            : 'Pick an anime from autocomplete to add +1 episode.';
        await interaction.reply(buildReplyOptions({ content, ephemeral: true }));
        return;
      }

      let animeId = animeOption;
      if (!isUuid(animeOption)) {
        const page = await apiClient.getMyList(
          discordUserId,
          { status: 'WATCHING', q: animeOption, size: 5 },
          lang,
        );
        const exactMatch = page.content.find((entry) => animeTitleMatches(entry.anime, animeOption));
        if (exactMatch) {
          animeId = exactMatch.anime.id;
        } else if (page.content.length === 1) {
          animeId = page.content[0]!.anime.id;
        } else {
          const content =
            lang === 'es'
              ? 'No pude identificar un único anime en curso. Elígelo desde el autocompletado del comando.'
              : 'I could not identify a single watching anime. Pick it from the command autocomplete.';
          await interaction.reply(buildReplyOptions({ content, ephemeral: true }));
          return;
        }
      }

      const updated = await apiClient.incrementProgress(discordUserId, animeId, lang);
      const completedSuffix =
        updated.status === 'COMPLETED'
          ? lang === 'es'
            ? ' 🎉 ¡Completado!'
            : ' 🎉 Completed!'
          : '';
      const baseContent =
        lang === 'es'
          ? `✅ **${updated.anime.canonicalTitle}**: +1 episodio registrado (${updated.episodesWatched}/${
              updated.anime.totalEpisodes ?? '?'
            }).${completedSuffix}`
          : `✅ **${updated.anime.canonicalTitle}**: +1 episode recorded (${updated.episodesWatched}/${
              updated.anime.totalEpisodes ?? '?'
            }).${completedSuffix}`;
      await replyWithPrivacy(interaction, discordUserId, publico, baseContent, apiClient, lang);
      return;
    }

    const page = await apiClient.getMyList(discordUserId, { status: 'WATCHING', size: 15 }, lang);
    const lines = page.content.map(
      (entry) =>
        `• **${entry.anime.canonicalTitle}** — ${entry.episodesWatched}/${
          entry.anime.totalEpisodes ?? '?'
        } (${entry.status})`,
    );
    const baseContent =
      lines.length > 0
        ? lang === 'es'
          ? `📺 **Tus series en curso (${page.content.length})**\n${lines.join('\n')}`
          : `📺 **Your watching anime (${page.content.length})**\n${lines.join('\n')}`
        : lang === 'es'
          ? '📺 No tienes series en estado WATCHING en tu lista de Amane.'
          : '📺 You have no anime in WATCHING status on your Amane list.';

    await replyWithPrivacy(interaction, discordUserId, publico, baseContent, apiClient, lang);
  } catch (error) {
    await interaction.reply(
      buildReplyOptions({ content: formatApiError(error, lang), ephemeral: true }),
    );
  }
}
