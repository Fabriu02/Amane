import { describe, expect, it, vi } from 'vitest';
import {
  EmbedBuilder,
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
import { handleAyudaCommand } from '../src/commands/ayuda.js';
import { handlePerfilCommand } from '../src/commands/perfil.js';
import { handleAnimeAutocomplete, handleAnimeCommand } from '../src/commands/anime.js';
import { handleBuzonAutocomplete, handleBuzonCommand } from '../src/commands/buzon.js';
import { handleDescubrirCommand } from '../src/commands/descubrir.js';
import type { BotLang } from '../src/i18n/messages.js';
import type {
  AnimeDetail,
  AnimeEntryPage,
  AnimeEntryResponse,
  AnimeEpisodesOverviewResponse,
  AnimeSummary,
  CurrentUserProfile,
  DiscoveryResponse,
  PublicUserProfile,
  RecommendationPage,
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
    suggestAnimesPublic: vi.fn(),
    getAnimeDetailPublic: vi.fn(),
    getAnimeEpisodesPublic: vi.fn(),
    getPublicUserProfile: vi.fn(),
    getRecommendationInbox: vi.fn(),
    acceptRecommendation: vi.fn(),
    dismissRecommendation: vi.fn(),
    getDiscovery: vi.fn(),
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
  it('serializes the nine slash commands with ES/EN localizations and valid options', () => {
    const builders = buildSlashCommands();
    const serialized = builders.map((builder) => builder.toJSON());
    expect(() => JSON.stringify(serialized)).not.toThrow();

    const parsed = JSON.parse(JSON.stringify(serialized)) as Array<{
      name: string;
      name_localizations?: Record<string, string>;
      description: string;
      description_localizations?: Record<string, string>;
      options?: Array<{
        name?: string;
        type?: number;
        required?: boolean;
        min_length?: number;
        max_length?: number;
        autocomplete?: boolean;
        description_localizations?: Record<string, string>;
        choices?: Array<{
          name?: string;
          name_localizations?: Record<string, string>;
          value?: string;
        }>;
      }>;
    }>;
    expect(parsed.map((command) => command.name)).toEqual([
      'vincular',
      'viendo',
      'recomendar',
      'novedades',
      'ayuda',
      'perfil',
      'anime',
      'buzon',
      'descubrir',
    ]);
    for (const command of parsed) {
      expect(command.description_localizations?.['en-US']).toBeTruthy();
      for (const option of command.options ?? []) {
        expect(option.description_localizations?.['en-US']).toBeTruthy();
      }
    }

    expect(parsed[4]!.name_localizations?.['en-US']).toBe('help');
    expect(parsed[5]!.name_localizations?.['en-US']).toBe('profile');
    expect(parsed[6]!.name_localizations?.['en-US']).toBe('anime');
    expect(parsed[7]!.name_localizations?.['en-US']).toBe('inbox');
    expect(parsed[8]!.name_localizations?.['en-US']).toBe('discover');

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

    expect(parsed[4]!.options ?? []).toHaveLength(0);

    const perfilOpciones = parsed[5]!.options ?? [];
    expect(perfilOpciones.find((o) => o.name === 'usuario_discord')).toMatchObject({
      type: 6,
      required: false,
    });
    expect(perfilOpciones.find((o) => o.name === 'username_amane')).toMatchObject({
      type: 3,
      required: false,
      min_length: 3,
      max_length: 20,
    });
    expect(perfilOpciones.find((o) => o.name === 'publico')).toMatchObject({
      type: 5,
      required: false,
    });

    const animeOpciones = parsed[6]!.options ?? [];
    expect(animeOpciones.find((o) => o.name === 'anime')).toMatchObject({
      type: 3,
      required: true,
      autocomplete: true,
      max_length: 100,
    });
    expect(animeOpciones.find((o) => o.name === 'publico')).toMatchObject({
      type: 5,
      required: false,
    });

    const buzonOpciones = parsed[7]!.options ?? [];
    const buzonAccion = buzonOpciones.find((o) => o.name === 'accion');
    expect(buzonAccion?.choices?.map((c) => c.value)).toEqual([
      'listar',
      'aceptar',
      'descartar',
    ]);
    expect(buzonAccion?.choices?.[0]?.name_localizations?.['en-US']).toBe('View pending');
    expect(buzonOpciones.find((o) => o.name === 'recomendacion')).toMatchObject({
      type: 3,
      required: false,
      autocomplete: true,
      max_length: 100,
    });

    expect(parsed[8]!.options ?? []).toHaveLength(0);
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

  it('routes V2.1 slash commands and autocompletes (/ayuda, /anime, /perfil, /buzon, /descubrir)', async () => {
    const api = createMockApi();
    api.suggestAnimesPublic.mockResolvedValue({ items: [anime()] });
    api.getRecommendationInbox.mockResolvedValue({
      content: [],
      page: 0,
      size: 25,
      totalElements: 0,
      totalPages: 0,
    });
    api.getDiscovery.mockResolvedValue({ coldStart: true, items: [] });

    const handler = createInteractionHandler(deps(api));

    const animeAc = createAutocompleteInteraction('frie', 'anime');
    await handler(asInteraction(animeAc.interaction, { autocomplete: true, chatInput: false }));
    expect(api.suggestAnimesPublic).toHaveBeenCalledWith('frie', 10, 'es');

    const buzonAc = createAutocompleteInteraction('', 'buzon');
    await handler(asInteraction(buzonAc.interaction, { autocomplete: true, chatInput: false }));
    expect(api.getRecommendationInbox).toHaveBeenCalled();

    const ayudaCmd = createCommandInteraction({ commandName: 'ayuda' });
    await handler(asInteraction(ayudaCmd.interaction, { chatInput: true }));
    expect(ayudaCmd.replies[0]!.flags).toBe(MessageFlags.Ephemeral);

    const descubrirCmd = createCommandInteraction({ commandName: 'descubrir' });
    await handler(asInteraction(descubrirCmd.interaction, { chatInput: true }));
    expect(api.getDiscovery).toHaveBeenCalledWith(USER_ID, 'es');
  });
});

function embedJson(reply: InteractionReplyOptions) {
  const first = reply.embeds?.[0] as EmbedBuilder | undefined;
  return first?.toJSON();
}

describe('/ayuda', () => {
  it('renders an ephemeral Rich Embed guide in ES and EN without calling the API', async () => {
    const api = createMockApi();

    const es = createCommandInteraction({ commandName: 'ayuda', locale: 'es-ES' });
    await handleAyudaCommand(asChatInput(es.interaction), deps(api));
    expect(es.replies).toHaveLength(1);
    expect(es.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    const esJson = embedJson(es.replies[0]!);
    expect(esJson?.color).toBe(0xe11d48);
    expect(esJson?.title).toContain('Guía de Amane Bot');
    expect(esJson?.fields?.map((f) => f.value).join('\n')).toContain('/vincular');
    expect(esJson?.fields?.map((f) => f.value).join('\n')).toContain('/perfil');
    expect(esJson?.fields?.map((f) => f.value).join('\n')).toContain('/anime');
    expect(esJson?.fields?.map((f) => f.value).join('\n')).toContain('/buzon');
    expect(esJson?.fields?.map((f) => f.value).join('\n')).toContain('/descubrir');

    const en = createCommandInteraction({ commandName: 'ayuda', locale: 'en-US' });
    await handleAyudaCommand(asChatInput(en.interaction), deps(api));
    expect(en.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    const enJson = embedJson(en.replies[0]!);
    expect(enJson?.title).toContain('Amane Bot Guide');
    expect(enJson?.fields?.map((f) => f.value).join('\n')).toContain('Discord Integration');

    for (const fn of Object.values(api)) {
      expect(fn).not.toHaveBeenCalled();
    }
  });
});

describe('/anime', () => {
  function animeDetail(overrides: Partial<AnimeDetail> = {}): AnimeDetail {
    return {
      ...anime({ coverImageUrl: 'https://cdn.amane.test/frieren.jpg' }),
      season: 'FALL',
      seasonYear: 2023,
      genres: ['Adventure', 'Drama', 'Fantasy'],
      studios: ['Madhouse'],
      rewatchMetric: { rewatchIndex: 19.4, completedCount: 40, confidenceLabel: 'REPRESENTATIVE_SAMPLE' },
      amaneMetric: { amaneScore: 9.15, voteCount: 120, confidenceLabel: 'REPRESENTATIVE_SAMPLE' },
      ...overrides,
    };
  }

  function episodesOverview(): AnimeEpisodesOverviewResponse {
    return {
      animeId: ANIME_ID,
      summary: {
        totalEpisodes: 28,
        knownEpisodesCount: 28,
        airedEpisodesCount: 28,
        ratedEpisodesCount: 28,
        highestRatedEpisodeNumber: 26,
        highestRatedEpisodeScore: 9.8,
        lowestRatedEpisodeNumber: 1,
        lowestRatedEpisodeScore: 8.2,
        catalogDegraded: false,
      },
    };
  }

  it('autocompletes publicly with suggestAnimesPublic and swallows errors', async () => {
    const api = createMockApi();
    api.suggestAnimesPublic.mockResolvedValue({ items: [anime()] });
    const ok = createAutocompleteInteraction('frie', 'anime', 'en-US');
    await handleAnimeAutocomplete(ok.interaction as unknown as AutocompleteInteraction, deps(api));
    expect(api.suggestAnimesPublic).toHaveBeenCalledWith('frie', 10, 'en');
    expect(ok.respond).toHaveBeenCalledWith([{ name: 'Frieren [TV]', value: ANIME_ID }]);

    api.suggestAnimesPublic.mockRejectedValueOnce(new Error('network down'));
    const fail = createAutocompleteInteraction('frie', 'anime');
    await handleAnimeAutocomplete(fail.interaction as unknown as AutocompleteInteraction, deps(api));
    expect(fail.respond).toHaveBeenCalledWith([]);
  });

  it('renders a rich Embed ephemerally by default and publicly when publico=true using GUEST endpoints', async () => {
    const api = createMockApi();
    api.getAnimeDetailPublic.mockResolvedValue(animeDetail());
    api.getAnimeEpisodesPublic.mockResolvedValue(episodesOverview());

    const priv = createCommandInteraction({
      commandName: 'anime',
      strings: { anime: ANIME_ID },
    });
    await handleAnimeCommand(asChatInput(priv.interaction), deps(api));

    expect(api.getAnimeDetailPublic).toHaveBeenCalledWith(ANIME_ID, 'es');
    expect(api.getAnimeEpisodesPublic).toHaveBeenCalledWith(ANIME_ID, 'es');
    expect(api.getMe).not.toHaveBeenCalled();
    expect(priv.replies[0]!.flags).toBe(MessageFlags.Ephemeral);

    const json = embedJson(priv.replies[0]!);
    expect(json?.color).toBe(0xe11d48);
    expect(json?.title).toBe('Frieren');
    expect(json?.thumbnail?.url).toBe('https://cdn.amane.test/frieren.jpg');
    const fieldsText = json?.fields?.map((f) => `${f.name}: ${f.value}`).join('\n') ?? '';
    expect(fieldsText).toContain('9.15');
    expect(fieldsText).toContain('19.4%');
    expect(fieldsText).toContain('Ep. #26');
    expect(fieldsText).toContain('9.80');
    expect(fieldsText).toContain('Madhouse');
    expect(fieldsText).toContain('Adventure, Drama, Fantasy');

    const pub = createCommandInteraction({
      commandName: 'anime',
      strings: { anime: 'Frieren' },
      booleans: { publico: true },
    });
    api.suggestAnimesPublic.mockResolvedValue({ items: [anime()] });
    await handleAnimeCommand(asChatInput(pub.interaction), deps(api));

    expect(api.suggestAnimesPublic).toHaveBeenCalledWith('Frieren', 5, 'es');
    expect(pub.replies[0]!.flags).toBeUndefined();
    expect(embedJson(pub.replies[0]!)?.title).toBe('Frieren');
  });

  it('tolerates getAnimeEpisodesPublic failures without aborting the anime card and skips invalid cover URLs', async () => {
    const api = createMockApi();
    api.getAnimeDetailPublic.mockResolvedValue(animeDetail({ coverImageUrl: 'javascript:alert(1)' }));
    api.getAnimeEpisodesPublic.mockRejectedValue(new AmaneApiError(503, 'JIKAN_UNAVAILABLE', 'Down'));

    const { interaction, replies } = createCommandInteraction({
      commandName: 'anime',
      strings: { anime: ANIME_ID },
    });
    await handleAnimeCommand(asChatInput(interaction), deps(api));

    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    const json = embedJson(replies[0]!);
    expect(json?.title).toBe('Frieren');
    expect(json?.thumbnail).toBeUndefined();
    expect(json?.fields?.some((f) => f.name.includes('Mejor Episodio'))).toBe(false);
  });

  it('replies ephemerally with ANIME_NOT_FOUND when suggestAnimesPublic returns empty', async () => {
    const api = createMockApi();
    api.suggestAnimesPublic.mockResolvedValue({ items: [] });

    const { interaction, replies } = createCommandInteraction({
      commandName: 'anime',
      strings: { anime: 'nonexistent' },
      booleans: { publico: true },
    });
    await handleAnimeCommand(asChatInput(interaction), deps(api));

    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('No se encontró el anime');
  });
});

describe('/perfil', () => {
  function publicProfile(overrides: Partial<PublicUserProfile> = {}): PublicUserProfile {
    return {
      username: 'sakura',
      bio: 'Amante del slice of life',
      listVisibility: 'PUBLIC',
      createdAt: '2026-01-01T00:00:00Z',
      canViewContent: true,
      stats: {
        totalEntries: 20,
        watchingCount: 3,
        completedCount: 12,
        planningCount: 4,
        onHoldCount: 1,
        droppedCount: 0,
        scoredEntriesCount: 11,
        totalEpisodesWatched: 310,
        totalMinutesWatched: 1500,
        totalRewatches: 2,
        meanScore: 8.45,
        completionRatePercent: 60.0,
        topGenres: [{ genre: 'Fantasy', count: 8, minutesWatched: 600, meanScore: 8.7 }],
        topStudios: [{ studio: 'Madhouse', count: 5, meanScore: 9.0 }],
      },
      favorites: [anime(), anime({ id: OTHER_ANIME_ID, canonicalTitle: 'Steins;Gate' })],
      socialContext: {
        relationship: 'SELF',
        friendshipId: null,
        compatibilityPercent: null,
        sharedAnimesCount: 0,
      },
      ...overrides,
    };
  }

  it('shows own profile ephemerally by default and publicly only when publico=true and listVisibility=PUBLIC', async () => {
    const api = createMockApi();
    api.getMe.mockResolvedValue(profile({ username: 'sakura', listVisibility: 'PUBLIC' }));
    api.getPublicUserProfile.mockResolvedValue(publicProfile());

    const priv = createCommandInteraction({ commandName: 'perfil' });
    await handlePerfilCommand(asChatInput(priv.interaction), deps(api));
    expect(priv.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    const json = embedJson(priv.replies[0]!);
    expect(json?.title).toBe('👤 @sakura');
    const fieldsText = json?.fields?.map((f) => `${f.name}: ${f.value}`).join('\n') ?? '';
    expect(fieldsText).toContain('1 d 1 h');
    expect(fieldsText).toContain('310 eps');
    expect(fieldsText).toContain('8.45');
    expect(fieldsText).toContain('Fantasy');
    expect(fieldsText).toContain('Madhouse');
    expect(fieldsText).toContain('Steins;Gate');

    const pub = createCommandInteraction({ commandName: 'perfil', booleans: { publico: true } });
    await handlePerfilCommand(asChatInput(pub.interaction), deps(api));
    expect(pub.replies[0]!.flags).toBeUndefined();

    api.getMe.mockResolvedValueOnce(profile({ username: 'sakura', listVisibility: 'FRIENDS_ONLY' }));
    const forcedPriv = createCommandInteraction({
      commandName: 'perfil',
      booleans: { publico: true },
    });
    await handlePerfilCommand(asChatInput(forcedPriv.interaction), deps(api));
    expect(forcedPriv.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(forcedPriv.replies[0]!.content).toContain('PUBLIC');
  });

  it('resolves third-party Discord user, displays compatibility % and ALWAYS enforces ephemeral even if publico=true', async () => {
    const api = createMockApi();
    api.resolveDiscordUser.mockResolvedValue({ username: 'kuro' });
    api.getPublicUserProfile.mockResolvedValue(
      publicProfile({
        username: 'kuro',
        socialContext: {
          relationship: 'FRIENDS',
          friendshipId: 'fr-1',
          compatibilityPercent: 87.5,
          sharedAnimesCount: 14,
        },
      }),
    );

    const { interaction, replies } = createCommandInteraction({
      commandName: 'perfil',
      users: { usuario_discord: { id: OTHER_DISCORD_ID } },
      booleans: { publico: true },
    });
    await handlePerfilCommand(asChatInput(interaction), deps(api));

    expect(api.resolveDiscordUser).toHaveBeenCalledWith(USER_ID, OTHER_DISCORD_ID, 'es');
    expect(api.getPublicUserProfile).toHaveBeenCalledWith(USER_ID, 'kuro', 'es');
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('🔒');

    const json = embedJson(replies[0]!);
    const fieldsText = json?.fields?.map((f) => `${f.name}: ${f.value}`).join('\n') ?? '';
    expect(fieldsText).toContain('87.5%');
    expect(fieldsText).toContain('14 animes en común');
  });

  it('handles private third-party profiles (canViewContent=false) without leaking stats', async () => {
    const api = createMockApi();
    api.getPublicUserProfile.mockResolvedValue(
      publicProfile({
        username: 'kuro',
        listVisibility: 'PRIVATE',
        canViewContent: false,
        socialContext: { relationship: 'NONE', sharedAnimesCount: 0 },
      }),
    );

    const { interaction, replies } = createCommandInteraction({
      commandName: 'perfil',
      strings: { username_amane: 'kuro' },
    });
    await handlePerfilCommand(asChatInput(interaction), deps(api));

    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    const json = embedJson(replies[0]!);
    expect(json?.description).toContain('PRIVATE');
    expect(json?.fields ?? []).toHaveLength(0);
  });

  it('rejects both options together and propagates 404 USER_NOT_FOUND uniformly without mentioning blocks (RN-031)', async () => {
    const api = createMockApi();

    const both = createCommandInteraction({
      commandName: 'perfil',
      strings: { username_amane: 'kuro' },
      users: { usuario_discord: { id: OTHER_DISCORD_ID } },
    });
    await handlePerfilCommand(asChatInput(both.interaction), deps(api));
    expect(both.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(api.resolveDiscordUser).not.toHaveBeenCalled();

    api.resolveDiscordUser.mockRejectedValue(
      new AmaneApiError(404, 'USER_NOT_FOUND', 'Blocked silently.'),
    );
    const blocked = createCommandInteraction({
      commandName: 'perfil',
      users: { usuario_discord: { id: OTHER_DISCORD_ID } },
    });
    await handlePerfilCommand(asChatInput(blocked.interaction), deps(api));
    expect(blocked.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(blocked.replies[0]!.content).not.toMatch(/bloque/i);
  });
});

describe('/buzon', () => {
  const recItem: RecommendationResponse = {
    id: 'rec-uuid-1',
    senderUsername: 'kuro',
    recipientUsername: 'sakura',
    anime: anime(),
    reason: 'Te va a encantar la banda sonora',
    status: 'PENDING',
    sentAt: '2026-01-01T00:00:00Z',
  };

  function recPage(items: RecommendationResponse[] = [recItem]): RecommendationPage {
    return {
      content: items,
      page: 0,
      size: 10,
      totalElements: items.length,
      totalPages: items.length > 0 ? 1 : 0,
    };
  }

  it('lists pending recommendations ephemerally and handles empty inbox', async () => {
    const api = createMockApi();
    api.getRecommendationInbox.mockResolvedValueOnce(recPage([recItem]));

    const withItems = createCommandInteraction({ commandName: 'buzon' });
    await handleBuzonCommand(asChatInput(withItems.interaction), deps(api));
    expect(api.getRecommendationInbox).toHaveBeenCalledWith(
      USER_ID,
      { direction: 'RECEIVED', status: 'PENDING', size: 10 },
      'es',
    );
    expect(withItems.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    const json = embedJson(withItems.replies[0]!);
    expect(json?.title).toContain('Buzón');
    expect(json?.fields?.[0]?.name).toContain('Frieren');
    expect(json?.fields?.[0]?.name).toContain('@kuro');
    expect(json?.fields?.[0]?.value).toContain('banda sonora');

    api.getRecommendationInbox.mockResolvedValueOnce(recPage([]));
    const empty = createCommandInteraction({ commandName: 'buzon', locale: 'en-US' });
    await handleBuzonCommand(asChatInput(empty.interaction), deps(api));
    expect(empty.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(embedJson(empty.replies[0]!)?.description).toContain('up to date');
  });

  it('autocompletes pending recommendations, filters by query, and recovers from errors', async () => {
    const api = createMockApi();
    api.getRecommendationInbox.mockResolvedValueOnce(
      recPage([
        recItem,
        { ...recItem, id: 'rec-uuid-2', senderUsername: 'hana', anime: anime({ canonicalTitle: 'Monster' }) },
      ]),
    );
    const ok = createAutocompleteInteraction('kuro', 'buzon');
    await handleBuzonAutocomplete(ok.interaction as unknown as AutocompleteInteraction, deps(api));
    expect(ok.respond).toHaveBeenCalledWith([
      { name: 'Frieren — de @kuro', value: 'rec-uuid-1' },
    ]);

    api.getRecommendationInbox.mockRejectedValueOnce(new Error('boom'));
    const fail = createAutocompleteInteraction('', 'buzon');
    await handleBuzonAutocomplete(fail.interaction as unknown as AutocompleteInteraction, deps(api));
    expect(fail.respond).toHaveBeenCalledWith([]);
  });

  it('accepts to PLANNING and dismisses recommendations ephemerally, requiring recomendacion id', async () => {
    const api = createMockApi();
    api.acceptRecommendation.mockResolvedValue({ ...recItem, status: 'ACCEPTED' });
    api.dismissRecommendation.mockResolvedValue(undefined);

    const missing = createCommandInteraction({
      commandName: 'buzon',
      strings: { accion: 'aceptar' },
    });
    await handleBuzonCommand(asChatInput(missing.interaction), deps(api));
    expect(missing.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(api.acceptRecommendation).not.toHaveBeenCalled();

    const accepted = createCommandInteraction({
      commandName: 'buzon',
      strings: { accion: 'aceptar', recomendacion: 'rec-uuid-1' },
    });
    await handleBuzonCommand(asChatInput(accepted.interaction), deps(api));
    expect(api.acceptRecommendation).toHaveBeenCalledWith(USER_ID, 'rec-uuid-1', 'PLANNING', 'es');
    expect(accepted.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(embedJson(accepted.replies[0]!)?.description).toContain('PLANNING');

    const dismissed = createCommandInteraction({
      commandName: 'buzon',
      strings: { accion: 'descartar', recomendacion: 'rec-uuid-1' },
    });
    await handleBuzonCommand(asChatInput(dismissed.interaction), deps(api));
    expect(api.dismissRecommendation).toHaveBeenCalledWith(USER_ID, 'rec-uuid-1', 'es');
    expect(dismissed.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(embedJson(dismissed.replies[0]!)?.title).toContain('descartada');
  });
});

describe('/descubrir', () => {
  it('shows affinity recommendations with explanations and coldStart notice always ephemerally', async () => {
    const api = createMockApi();
    const coldResponse: DiscoveryResponse = {
      coldStart: true,
      items: [
        { anime: anime(), explanation: 'Muy valorada por la comunidad en Fantasía.' },
      ],
    };
    api.getDiscovery.mockResolvedValueOnce(coldResponse);

    const cold = createCommandInteraction({ commandName: 'descubrir' });
    await handleDescubrirCommand(asChatInput(cold.interaction), deps(api));
    expect(api.getDiscovery).toHaveBeenCalledWith(USER_ID, 'es');
    expect(cold.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    const coldJson = embedJson(cold.replies[0]!);
    expect(coldJson?.color).toBe(0xe11d48);
    expect(coldJson?.description).toContain('al menos 3 animes');
    expect(coldJson?.fields?.[0]?.name).toContain('Frieren');
    expect(coldJson?.fields?.[0]?.value).toContain('Fantasía');

    api.getDiscovery.mockResolvedValueOnce({
      coldStart: false,
      items: [{ anime: anime(), explanation: 'Matches your Fantasy taste.' }],
    });
    const warm = createCommandInteraction({ commandName: 'descubrir', locale: 'en-US' });
    await handleDescubrirCommand(asChatInput(warm.interaction), deps(api));
    expect(warm.replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    const warmJson = embedJson(warm.replies[0]!);
    expect(warmJson?.description).toBeUndefined();
    expect(warmJson?.fields?.[0]?.value).toContain('Matches your Fantasy taste.');
  });

  it('replies ephemerally on API errors', async () => {
    const api = createMockApi();
    api.getDiscovery.mockRejectedValue(
      new AmaneApiError(403, 'DISCORD_ACCOUNT_NOT_LINKED', 'Not linked.'),
    );
    const { interaction, replies } = createCommandInteraction({ commandName: 'descubrir' });
    await handleDescubrirCommand(asChatInput(interaction), deps(api));
    expect(replies[0]!.flags).toBe(MessageFlags.Ephemeral);
    expect(replies[0]!.content).toContain('/vincular');
  });
});
