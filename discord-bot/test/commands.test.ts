import { describe, expect, it, vi } from 'vitest';
import {
  MessageFlags,
  type AutocompleteInteraction,
  type ChatInputCommandInteraction,
  type Interaction,
  type InteractionReplyOptions,
} from 'discord.js';
import type { AmaneApiClient } from '../src/api/amaneApiClient.js';
import { AmaneApiError } from '../src/api/amaneApiClient.js';
import { buildSlashCommands } from '../src/commands/definitions.js';
import { createInteractionHandler } from '../src/commands/router.js';
import { handleNovedadesCommand } from '../src/commands/novedades.js';
import {
  handleRecomendarAutocomplete,
  handleRecomendarCommand,
} from '../src/commands/recomendar.js';
import { handleViendoAutocomplete, handleViendoCommand } from '../src/commands/viendo.js';
import { handleVincularCommand } from '../src/commands/vincular.js';
import type { BotLang } from '../src/i18n/messages.js';
import type {
  AnimeEntryPage,
  AnimeEntryResponse,
  AnimeSummary,
  CurrentUserProfile,
  RecommendationResponse,
  SequelAlertPage,
} from '../src/api/types.js';

const USER_ID = '123456789012345678';
const OTHER_DISCORD_ID = '999888777666555444';
const ANIME_ID = '11111111-2222-4333-8444-555555555555';
const OTHER_ANIME_ID = '22222222-3333-4444-8555-666666666666';

function anime(overrides: Partial<AnimeSummary> = {}): AnimeSummary {
  return {
    id: ANIME_ID,
    canonicalTitle: 'Frieren',
    englishTitle: 'Frieren: Beyond Journey’s End',
    format: 'TV',
    airingStatus: 'FINISHED',
    totalEpisodes: 28,
    coverImageUrl: null,
    globalScore: 9.1,
    amaneScore: 8.9,
    genres: ['Adventure', 'Fantasy'],
    ...overrides,
  };
}

function entry(overrides: Partial<AnimeEntryResponse> = {}): AnimeEntryResponse {
  return {
    id: 'aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee',
    anime: anime(),
    status: 'WATCHING',
    episodesWatched: 5,
    rewatchCount: 0,
    rewatchActive: false,
    score: 9,
    notes: 'Nota super secreta',
    updatedAt: '2026-01-01T00:00:00Z',
    ...overrides,
  };
}

function entryPage(entries: AnimeEntryResponse[] = [entry()]): AnimeEntryPage {
  return {
    content: entries,
    page: 0,
    size: entries.length || 15,
    totalElements: entries.length,
    totalPages: entries.length > 0 ? 1 : 0,
  };
}

function profile(overrides: Partial<CurrentUserProfile> = {}): CurrentUserProfile {
  return {
    id: 'user-uuid',
    username: 'sakura',
    accountStatus: 'ACTIVE',
    listVisibility: 'PRIVATE',
    notesVisibility: 'PRIVATE',
    createdAt: '2026-01-01T00:00:00Z',
    ...overrides,
  };
}

function createMockApi() {
  return {
    redeemDiscordLink: vi.fn(),
    resolveDiscordUser: vi.fn(),
    getMe: vi.fn(),
    getMyList: vi.fn(),
    incrementProgress: vi.fn(),
    suggestAnimes: vi.fn(),
    sendRecommendation: vi.fn(),
    getSequelAlerts: vi.fn(),
    getCommunityTop: vi.fn(),
    getTrending: vi.fn(),
  };
}

type MockApi = ReturnType<typeof createMockApi>;

function deps(api: MockApi, defaultLocale: BotLang = 'es') {
  return {
    apiClient: api as unknown as AmaneApiClient,
    defaultLocale,
  };
}

interface CommandInteractionOptions {
  commandName?: string;
  locale?: string;
  userId?: string;
  strings?: Record<string, string | null>;
  booleans?: Record<string, boolean | null>;
  users?: Record<string, { id: string; username?: string } | null>;
}

function createCommandInteraction(options: CommandInteractionOptions = {}) {
  const replies: InteractionReplyOptions[] = [];
  const followUps: InteractionReplyOptions[] = [];
  const interaction = {
    commandName: options.commandName ?? 'viendo',
    locale: options.locale ?? 'es-ES',
    user: { id: options.userId ?? USER_ID },
    replied: false,
    deferred: false,
    options: {
      getString: (name: string) => options.strings?.[name] ?? null,
      getBoolean: (name: string) => options.booleans?.[name] ?? null,
      getUser: (name: string) => options.users?.[name] ?? null,
      getFocused: () => ({ name: 'anime', value: '' }),
    },
    reply: vi.fn(async (payload: InteractionReplyOptions) => {
      replies.push(payload);
      interaction.replied = true;
    }),
    followUp: vi.fn(async (payload: InteractionReplyOptions) => {
      followUps.push(payload);
    }),
  };
  return { interaction, replies, followUps };
}

function asChatInput(
  interaction: ReturnType<typeof createCommandInteraction>['interaction'],
): ChatInputCommandInteraction {
  return interaction as unknown as ChatInputCommandInteraction;
}

function createAutocompleteInteraction(
  focused: string,
  commandName = 'viendo',
  locale = 'es-ES',
) {
  const respond = vi.fn(async (_choices: readonly { name: string; value: string }[]) => {});
  const interaction = {
    commandName,
    locale,
    user: { id: USER_ID },
    responded: false,
    options: {
      getFocused: (full?: boolean) => (full ? { name: 'anime', value: focused } : focused),
    },
    respond,
  };
  return { interaction, respond };
}

describe('buildSlashCommands', () => {
  it('serializes the four slash commands with ES/EN localizations and valid options', () => {
    const builders = buildSlashCommands();
    const serialized = builders.map((builder) => builder.toJSON());
    expect(() => JSON.stringify(serialized)).not.toThrow();

    const parsed = JSON.parse(JSON.stringify(serialized)) as Array<{
      name: string;
      description: string;
      description_localizations?: Record<string, string>;
      options?: Array<{
        name?: string;
        type?: number;
        required?: boolean;
        min_length?: number;
        max_length?: number;
        autocomplete?: boolean;
        choices?: Array<{ name?: string; value?: string }>;
      }>;
    }>;
    expect(parsed.map((command) => command.name)).toEqual([
      'vincular',
      'viendo',
      'recomendar',
      'novedades',
    ]);
    for (const command of parsed) {
      expect(command.description_localizations?.['en-US']).toBeTruthy();
    }

    const vinculoOpciones = parsed[0]!.options ?? [];
    expect(vinculoOpciones).toHaveLength(1);
    expect(vinculoOpciones[0]).toMatchObject({
      name: 'codigo',
      type: 3,
      required: true,
      min_length: 6,
      max_length: 16,
    });

    const viendoOpciones = parsed[1]!.options ?? [];
    const accion = viendoOpciones.find((option) => option.name === 'accion');
    expect(accion?.choices?.map((choice) => choice.value)).toEqual(['ver', 'sumar']);
    const animeViendo = viendoOpciones.find((option) => option.name === 'anime');
    expect(animeViendo).toMatchObject({ type: 3, autocomplete: true });
    const publico = viendoOpciones.find((option) => option.name === 'publico');
    expect(publico).toMatchObject({ type: 5 });

    const recomendarOpciones = parsed[2]!.options ?? [];
    expect(recomendarOpciones.find((option) => option.name === 'anime')).toMatchObject({
      type: 3,
      required: true,
      autocomplete: true,
    });
    expect(recomendarOpciones.find((option) => option.name === 'motivo')).toMatchObject({
      type: 3,
      required: true,
      min_length: 10,
      max_length: 280,
    });
    expect(recomendarOpciones.find((option) => option.name === 'usuario_discord')).toMatchObject({
      type: 6,
    });
    expect(recomendarOpciones.find((option) => option.name === 'username_amane')).toMatchObject({
      type: 3,
    });
    expect(
      recomendarOpciones.find((option) => option.name === 'confirmar_abandonado'),
    ).toMatchObject({ type: 5 });

    const novedadesOpciones = parsed[3]!.options ?? [];
    const seccion = novedadesOpciones.find((option) => option.name === 'seccion');
    expect(seccion?.choices?.map((choice) => choice.value)).toEqual([
      'secuelas',
      'top',
      'tendencias',
    ]);
  });
});

describe('/vincular', () => {
  it('redeems a normalized code and always replies ephemerally', async () => {
    const api = createMockApi();
    api.redeemDiscordLink.mockResolvedValue({
      userId: 'user-uuid',
      username: 'sakura',
      discordUserId: USER_ID,
      linkedAt: '2026-01-01T00:00:00Z',
    });
    const { interaction, replies } = createCommandInteraction({
      commandName: 'vincular',
      locale: 'es-ES',
      strings: { codigo: '  amn-abc123 ' },
    });

    await handleVincularCommand(asChatInput(interaction), deps(api));

    expect(api.redeemDiscordLink).toHaveBeenCalledWith('AMN-ABC123', USER_ID, 'es');
    expect(replies).toHaveLength(1);
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('@sakura');
  });

  it('replies ephemerally with a friendly message for an expired or invalid code', async () => {
    const api = createMockApi();
    api.redeemDiscordLink.mockRejectedValue(
      new AmaneApiError(
        422,
        'INVALID_OR_EXPIRED_LINK_CODE',
        'Internal detail at http://private.internal/stack',
      ),
    );
    const { interaction, replies } = createCommandInteraction({
      commandName: 'vincular',
      locale: 'es-ES',
      strings: { codigo: 'AMN-EXPIRED' },
    });

    await handleVincularCommand(asChatInput(interaction), deps(api));

    expect(replies).toHaveLength(1);
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('10 minutos');
    expect(replies[0]!.content).not.toContain('private.internal');
    expect(replies[0]!.content).not.toContain('Internal detail');
  });
});

describe('/viendo', () => {
  it('lists WATCHING entries ephemerally by default and never renders personal notes (RN-025)', async () => {
    const api = createMockApi();
    api.getMyList.mockResolvedValue(entryPage([entry({ notes: 'Nota super secreta' })]));
    const { interaction, replies } = createCommandInteraction({ commandName: 'viendo' });

    await handleViendoCommand(asChatInput(interaction), deps(api));

    expect(api.getMyList).toHaveBeenCalledWith(USER_ID, { status: 'WATCHING', size: 15 }, 'es');
    expect(api.getMe).not.toHaveBeenCalled();
    expect(replies).toHaveLength(1);
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('Frieren');
    expect(replies[0]!.content).toContain('5/28');
    expect(replies[0]!.content).not.toContain('Nota super secreta');
  });

  it.each(['PRIVATE', 'FRIENDS_ONLY'] as const)(
    'forces ephemeral privacy warning when publico=true but listVisibility=%s (RN-024)',
    async (visibility) => {
      const api = createMockApi();
      api.getMe.mockResolvedValue(profile({ listVisibility: visibility }));
      api.getMyList.mockResolvedValue(entryPage([entry({ notes: 'Nota super secreta' })]));
      const { interaction, replies } = createCommandInteraction({
        commandName: 'viendo',
        booleans: { publico: true },
      });

      await handleViendoCommand(asChatInput(interaction), deps(api));

      expect(api.getMe).toHaveBeenCalledWith(USER_ID, 'es');
      expect(replies).toHaveLength(1);
      expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
      expect(replies[0]!.content).toContain('en privado');
      expect(replies[0]!.content).toContain('PUBLIC');
      expect(replies[0]!.content).not.toContain('Nota super secreta');
    },
  );

  it('allows a public reply when publico=true and listVisibility=PUBLIC, still hiding notes (RN-024..025)', async () => {
    const api = createMockApi();
    api.getMe.mockResolvedValue(profile({ listVisibility: 'PUBLIC' }));
    api.getMyList.mockResolvedValue(
      entryPage([entry({ notes: 'Nota super secreta', episodesWatched: 12 })]),
    );
    const { interaction, replies } = createCommandInteraction({
      commandName: 'viendo',
      booleans: { publico: true },
    });

    await handleViendoCommand(asChatInput(interaction), deps(api));

    expect(api.getMe).toHaveBeenCalledWith(USER_ID, 'es');
    expect(replies).toHaveLength(1);
    expect(replies[0]!.flags).toBeUndefined();
    expect(replies[0]!.content).toContain('Frieren');
    expect(replies[0]!.content).toContain('12/28');
    expect(replies[0]!.content).not.toContain('Nota super secreta');
  });

  it('increments +1 episode by UUID with PATCH /me/list/{id}/progress and replies ephemerally', async () => {
    const api = createMockApi();
    api.incrementProgress.mockResolvedValue(entry({ episodesWatched: 6 }));
    const { interaction, replies } = createCommandInteraction({
      commandName: 'viendo',
      strings: { accion: 'sumar', anime: ANIME_ID },
    });

    await handleViendoCommand(asChatInput(interaction), deps(api));

    expect(api.incrementProgress).toHaveBeenCalledWith(USER_ID, ANIME_ID, 'es');
    expect(api.getMyList).not.toHaveBeenCalled();
    expect(replies).toHaveLength(1);
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('Frieren');
    expect(replies[0]!.content).toContain('6/28');
    expect(replies[0]!.content).not.toContain('Nota super secreta');
  });

  it('announces auto-completion when +1 reaches the final episode (RN-003, RN-042)', async () => {
    const api = createMockApi();
    api.incrementProgress.mockResolvedValue(
      entry({ episodesWatched: 28, status: 'COMPLETED' }),
    );
    const { interaction, replies } = createCommandInteraction({
      commandName: 'viendo',
      strings: { accion: 'sumar', anime: ANIME_ID },
    });

    await handleViendoCommand(asChatInput(interaction), deps(api));

    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('28/28');
    expect(replies[0]!.content).toContain('¡Completado!');
    expect(replies[0]!.content).not.toContain('Nota super secreta');
  });

  it('resolves a non-UUID anime query from a single WATCHING match and increments it', async () => {
    const api = createMockApi();
    api.getMyList.mockResolvedValue(entryPage([entry({ episodesWatched: 7 })]));
    api.incrementProgress.mockResolvedValue(entry({ episodesWatched: 8 }));
    const { interaction, replies } = createCommandInteraction({
      commandName: 'viendo',
      strings: { accion: 'sumar', anime: 'frieren' },
    });

    await handleViendoCommand(asChatInput(interaction), deps(api));

    expect(api.getMyList).toHaveBeenCalledWith(
      USER_ID,
      { status: 'WATCHING', q: 'frieren', size: 5 },
      'es',
    );
    expect(api.incrementProgress).toHaveBeenCalledWith(USER_ID, ANIME_ID, 'es');
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('8/28');
  });

  it('treats an anime option without explicit accion as increment (+1)', async () => {
    const api = createMockApi();
    api.incrementProgress.mockResolvedValue(entry({ episodesWatched: 6 }));
    const { interaction, replies } = createCommandInteraction({
      commandName: 'viendo',
      strings: { anime: ANIME_ID },
    });

    await handleViendoCommand(asChatInput(interaction), deps(api));

    expect(api.incrementProgress).toHaveBeenCalledWith(USER_ID, ANIME_ID, 'es');
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
  });

  it('asks ephemerally for an anime when accion=sumar has no anime option', async () => {
    const api = createMockApi();
    const { interaction, replies } = createCommandInteraction({
      commandName: 'viendo',
      strings: { accion: 'sumar' },
    });

    await handleViendoCommand(asChatInput(interaction), deps(api));

    expect(api.incrementProgress).not.toHaveBeenCalled();
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('autocompletado');
  });

  it('always replies ephemerally on API errors such as DISCORD_ACCOUNT_NOT_LINKED', async () => {
    const api = createMockApi();
    api.getMyList.mockRejectedValue(
      new AmaneApiError(403, 'DISCORD_ACCOUNT_NOT_LINKED', 'Not linked.'),
    );
    const { interaction, replies } = createCommandInteraction({
      commandName: 'viendo',
      booleans: { publico: true },
    });

    await handleViendoCommand(asChatInput(interaction), deps(api));

    expect(api.getMe).not.toHaveBeenCalled();
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('/vincular');
    expect(replies[0]!.content).toContain('Integración con Discord');
  });

  it('autocompletes up to 25 WATCHING entries and swallows errors returning []', async () => {
    const api = createMockApi();
    api.getMyList.mockResolvedValue(entryPage([entry()]));
    const ok = createAutocompleteInteraction('frie', 'viendo');
    await handleViendoAutocomplete(
      ok.interaction as unknown as AutocompleteInteraction,
      deps(api),
    );

    expect(api.getMyList).toHaveBeenCalledWith(
      USER_ID,
      { status: 'WATCHING', q: 'frie', size: 25 },
      'es',
    );
    expect(ok.respond).toHaveBeenCalledWith([
      { name: 'Frieren (5/28)', value: ANIME_ID },
    ]);

    const failingApi = createMockApi();
    failingApi.getMyList.mockRejectedValue(
      new AmaneApiError(403, 'DISCORD_ACCOUNT_NOT_LINKED', 'Not linked.'),
    );
    const failed = createAutocompleteInteraction('', 'viendo');
    await handleViendoAutocomplete(
      failed.interaction as unknown as AutocompleteInteraction,
      deps(failingApi),
    );
    expect(failed.respond).toHaveBeenCalledWith([]);
  });
});

describe('/recomendar', () => {
  const validReason = 'Muy buena serie de fantasia';

  it('resolves a Discord mention via /bot/discord/users/{id} and sends the recommendation ephemerally', async () => {
    const api = createMockApi();
    api.resolveDiscordUser.mockResolvedValue({ username: 'kuro' });
    api.sendRecommendation.mockResolvedValue({
      id: 'rec-1',
      recipientUsername: 'kuro',
      anime: anime(),
      reason: validReason,
      status: 'PENDING',
      sentAt: '2026-01-01T00:00:00Z',
    } satisfies RecommendationResponse);
    const { interaction, replies } = createCommandInteraction({
      commandName: 'recomendar',
      strings: { anime: ANIME_ID, motivo: `  ${validReason}  ` },
      users: { usuario_discord: { id: OTHER_DISCORD_ID } },
    });

    await handleRecomendarCommand(asChatInput(interaction), deps(api));

    expect(api.resolveDiscordUser).toHaveBeenCalledWith(USER_ID, OTHER_DISCORD_ID, 'es');
    expect(api.suggestAnimes).not.toHaveBeenCalled();
    expect(api.sendRecommendation).toHaveBeenCalledWith(
      USER_ID,
      {
        recipientUsername: 'kuro',
        animeId: ANIME_ID,
        reason: validReason,
        confirmIfDropped: false,
      },
      'es',
    );
    expect(replies).toHaveLength(1);
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('@kuro');
    expect(replies[0]!.content).toContain('Frieren');
  });

  it('resolves an anime title via suggestAnimes and a recipient by Amane username, always ephemeral', async () => {
    const api = createMockApi();
    api.suggestAnimes.mockResolvedValue({
      items: [
        anime({ id: OTHER_ANIME_ID, canonicalTitle: 'Other Show' }),
        anime({ id: ANIME_ID, canonicalTitle: 'Frieren' }),
      ],
    });
    api.sendRecommendation.mockResolvedValue({
      id: 'rec-2',
      recipientUsername: 'kuro',
      anime: anime(),
      reason: validReason,
      status: 'PENDING',
      sentAt: '2026-01-01T00:00:00Z',
    } satisfies RecommendationResponse);
    const { interaction, replies } = createCommandInteraction({
      commandName: 'recomendar',
      strings: { anime: 'Frieren', motivo: validReason, username_amane: 'kuro' },
      booleans: { confirmar_abandonado: true },
    });

    await handleRecomendarCommand(asChatInput(interaction), deps(api));

    expect(api.resolveDiscordUser).not.toHaveBeenCalled();
    expect(api.suggestAnimes).toHaveBeenCalledWith(USER_ID, 'Frieren', 5, 'es');
    expect(api.sendRecommendation).toHaveBeenCalledWith(
      USER_ID,
      {
        recipientUsername: 'kuro',
        animeId: ANIME_ID,
        reason: validReason,
        confirmIfDropped: true,
      },
      'es',
    );
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('@kuro');
    expect(replies[0]!.content).toContain('Frieren');
  });

  it('returns a uniform ephemeral message for 404 USER_NOT_FOUND without revealing silent blocks (RN-031)', async () => {
    const api = createMockApi();
    api.resolveDiscordUser.mockRejectedValue(
      new AmaneApiError(404, 'USER_NOT_FOUND', 'Blocked silently by target user.'),
    );
    const first = createCommandInteraction({
      commandName: 'recomendar',
      strings: { anime: ANIME_ID, motivo: validReason },
      users: { usuario_discord: { id: OTHER_DISCORD_ID } },
    });
    await handleRecomendarCommand(asChatInput(first.interaction), deps(api));

    expect(first.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(first.replies[0]!.content).not.toMatch(/bloque/i);
    expect(first.replies[0]!.content).not.toContain('Blocked silently');
    expect(api.sendRecommendation).not.toHaveBeenCalled();

    const api2 = createMockApi();
    api2.resolveDiscordUser.mockRejectedValue(
      new AmaneApiError(404, 'USER_NOT_FOUND', 'Recipient is not linked.'),
    );
    const second = createCommandInteraction({
      commandName: 'recomendar',
      strings: { anime: ANIME_ID, motivo: validReason },
      users: { usuario_discord: { id: OTHER_DISCORD_ID } },
    });
    await handleRecomendarCommand(asChatInput(second.interaction), deps(api2));
    expect(second.replies[0]!.content).toBe(first.replies[0]!.content);
  });

  it('explains the confirmar_abandonado option when RECIPIENT_DROPPED_CONFIRMATION_REQUIRED occurs (RN-007)', async () => {
    const api = createMockApi();
    api.sendRecommendation.mockRejectedValue(
      new AmaneApiError(409, 'RECIPIENT_DROPPED_CONFIRMATION_REQUIRED', 'Dropped.'),
    );
    const { interaction, replies } = createCommandInteraction({
      commandName: 'recomendar',
      strings: { anime: ANIME_ID, motivo: validReason, username_amane: 'kuro' },
    });

    await handleRecomendarCommand(asChatInput(interaction), deps(api));

    expect(replies).toHaveLength(1);
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('confirmar_abandonado');
    expect(replies[0]!.content).toContain('DROPPED');
  });

  it('validates recipient exclusivity and reason length before calling the API', async () => {
    const api = createMockApi();

    const none = createCommandInteraction({
      commandName: 'recomendar',
      strings: { anime: ANIME_ID, motivo: validReason },
    });
    await handleRecomendarCommand(asChatInput(none.interaction), deps(api));
    expect(none.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(none.replies[0]!.content).toContain('exactamente un destinatario');

    const both = createCommandInteraction({
      commandName: 'recomendar',
      strings: { anime: ANIME_ID, motivo: validReason, username_amane: 'kuro' },
      users: { usuario_discord: { id: OTHER_DISCORD_ID } },
    });
    await handleRecomendarCommand(asChatInput(both.interaction), deps(api));
    expect(both.replies[0]!.flags).toBe(MessageFlags.Ephemeral);

    const shortReason = createCommandInteraction({
      commandName: 'recomendar',
      strings: { anime: ANIME_ID, motivo: 'corto', username_amane: 'kuro' },
    });
    await handleRecomendarCommand(asChatInput(shortReason.interaction), deps(api));
    expect(shortReason.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(shortReason.replies[0]!.content).toContain('10 y 280');

    expect(api.resolveDiscordUser).not.toHaveBeenCalled();
    expect(api.sendRecommendation).not.toHaveBeenCalled();
    expect(api.suggestAnimes).not.toHaveBeenCalled();
  });

  it('reports ANIME_NOT_FOUND ephemerally when suggestAnimes has no matches', async () => {
    const api = createMockApi();
    api.suggestAnimes.mockResolvedValue({ items: [] });
    const { interaction, replies } = createCommandInteraction({
      commandName: 'recomendar',
      strings: { anime: 'inexistente', motivo: validReason, username_amane: 'kuro' },
    });

    await handleRecomendarCommand(asChatInput(interaction), deps(api));

    expect(api.sendRecommendation).not.toHaveBeenCalled();
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('No se encontró el anime');
  });

  it('autocompletes with suggestAnimes only when focused has at least one character', async () => {
    const api = createMockApi();
    const empty = createAutocompleteInteraction('', 'recomendar');
    await handleRecomendarAutocomplete(
      empty.interaction as unknown as AutocompleteInteraction,
      deps(api),
    );
    expect(api.suggestAnimes).not.toHaveBeenCalled();
    expect(empty.respond).toHaveBeenCalledWith([]);

    api.suggestAnimes.mockResolvedValue({ items: [anime()] });
    const filled = createAutocompleteInteraction('frie', 'recomendar');
    await handleRecomendarAutocomplete(
      filled.interaction as unknown as AutocompleteInteraction,
      deps(api),
    );
    expect(api.suggestAnimes).toHaveBeenCalledWith(USER_ID, 'frie', 10, 'es');
    expect(filled.respond).toHaveBeenCalledWith([{ name: 'Frieren [TV]', value: ANIME_ID }]);

    const failingApi = createMockApi();
    failingApi.suggestAnimes.mockRejectedValue(new Error('boom'));
    const failed = createAutocompleteInteraction('frie', 'recomendar');
    await handleRecomendarAutocomplete(
      failed.interaction as unknown as AutocompleteInteraction,
      deps(failingApi),
    );
    expect(failed.respond).toHaveBeenCalledWith([]);
  });
});

describe('/novedades', () => {
  const sequelPage: SequelAlertPage = {
    content: [
      {
        followedAnime: anime(),
        sequelAnime: anime({
          id: OTHER_ANIME_ID,
          canonicalTitle: 'Frieren Movie',
          format: 'MOVIE',
          airingStatus: 'NOT_YET_AIRED',
        }),
        relationType: 'SEQUEL',
      },
    ],
    page: 0,
    size: 10,
    totalElements: 1,
    totalPages: 1,
  };

  it('shows sequel alerts ephemerally by default', async () => {
    const api = createMockApi();
    api.getSequelAlerts.mockResolvedValue(sequelPage);
    const { interaction, replies } = createCommandInteraction({ commandName: 'novedades' });

    await handleNovedadesCommand(asChatInput(interaction), deps(api));

    expect(api.getSequelAlerts).toHaveBeenCalledWith(USER_ID, 10, 'es');
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('Frieren Movie');
    expect(replies[0]!.content).toContain('SEQUEL');
    expect(replies[0]!.content).toContain('MOVIE');
    expect(replies[0]!.content).toContain('NOT_YET_AIRED');
    expect(replies[0]!.content).toContain('Frieren');
  });

  it('shows the Community Top ranking ephemerally with amaneScore or globalScore', async () => {
    const api = createMockApi();
    api.getCommunityTop.mockResolvedValue({
      items: [
        anime({ amaneScore: 8.91234 }),
        anime({ id: OTHER_ANIME_ID, canonicalTitle: 'Second Show', amaneScore: null, globalScore: 7.5 }),
      ],
    });
    const { interaction, replies } = createCommandInteraction({
      commandName: 'novedades',
      strings: { seccion: 'top' },
    });

    await handleNovedadesCommand(asChatInput(interaction), deps(api));

    expect(api.getCommunityTop).toHaveBeenCalledWith(USER_ID, 10, 'es');
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('1. **Frieren** (TV)');
    expect(replies[0]!.content).toContain('8.91');
    expect(replies[0]!.content).toContain('2. **Second Show** (TV)');
    expect(replies[0]!.content).toContain('7.50');
  });

  it('shows trending anime ephemerally and warns when catalogDegraded is true', async () => {
    const api = createMockApi();
    api.getTrending.mockResolvedValue({ items: [anime()], catalogDegraded: true });
    const { interaction, replies } = createCommandInteraction({
      commandName: 'novedades',
      strings: { seccion: 'tendencias' },
    });

    await handleNovedadesCommand(asChatInput(interaction), deps(api));

    expect(api.getTrending).toHaveBeenCalledWith(USER_ID, 'es');
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('Frieren');
    expect(replies[0]!.content).toContain('degradado');
  });

  it('always replies ephemerally on API errors', async () => {
    const api = createMockApi();
    api.getSequelAlerts.mockRejectedValue(
      new AmaneApiError(429, 'RATE_LIMIT_EXCEEDED', 'Too many requests.', { retryAfter: 30 }),
    );
    const { interaction, replies } = createCommandInteraction({ commandName: 'novedades' });

    await handleNovedadesCommand(asChatInput(interaction), deps(api));

    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('30 segundos');
  });
});

describe('interaction router', () => {
  function asInteraction(interaction: object, flags: {
    autocomplete?: boolean;
    chatInput?: boolean;
    repliable?: boolean;
  } = {}): Interaction {
    return {
      ...interaction,
      isAutocomplete: () => flags.autocomplete ?? false,
      isChatInputCommand: () => flags.chatInput ?? true,
      isRepliable: () => flags.repliable ?? true,
    } as unknown as Interaction;
  }

  it('routes slash commands to their handlers', async () => {
    const api = createMockApi();
    api.getMyList.mockResolvedValue(entryPage());
    const { interaction, replies } = createCommandInteraction({ commandName: 'viendo' });

    const handler = createInteractionHandler(deps(api));
    await handler(asInteraction(interaction, { chatInput: true }));

    expect(api.getMyList).toHaveBeenCalled();
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
  });

  it('replies ephemerally for unknown commands', async () => {
    const api = createMockApi();
    const { interaction, replies } = createCommandInteraction({ commandName: 'desconocido' });

    const handler = createInteractionHandler(deps(api));
    await handler(asInteraction(interaction, { chatInput: true }));

    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toBe('Comando no reconocido.');
  });

  it('catches unexpected failures and replies safely with an ephemeral message', async () => {
    const api = createMockApi();
    api.getMyList.mockRejectedValue(new Error('unexpected boom'));
    const replies: InteractionReplyOptions[] = [];
    let callCount = 0;
    const interaction = {
      commandName: 'viendo',
      locale: 'es-ES',
      user: { id: USER_ID },
      replied: false,
      deferred: false,
      options: {
        getString: () => null,
        getBoolean: () => null,
        getUser: () => null,
      },
      reply: vi.fn(async (payload: InteractionReplyOptions) => {
        callCount += 1;
        if (callCount === 1) {
          throw new Error('discord reply failed once');
        }
        replies.push(payload);
      }),
      followUp: vi.fn(async () => {}),
    };

    const handler = createInteractionHandler(deps(api));
    await handler(asInteraction(interaction, { chatInput: true }));

    expect(replies).toHaveLength(1);
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('problema interno');
  });

  it('routes autocomplete interactions and answers [] for unknown commands', async () => {
    const api = createMockApi();
    const respond = vi.fn(async () => {});
    const interaction = {
      commandName: 'otro',
      locale: 'es-ES',
      responded: false,
      respond,
    };
    const handler = createInteractionHandler(deps(api));
    await handler(asInteraction(interaction, { autocomplete: true, chatInput: false }));

    expect(respond).toHaveBeenCalledWith([]);
  });
});
