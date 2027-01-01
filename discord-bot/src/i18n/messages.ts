/**
 * Bilingual (ES/EN) user-facing messages for the Amane Discord bot.
 * Never exposes stack traces, internal URLs, raw backend details or raw secrets.
 */

export type BotLang = 'es' | 'en';

export function resolveInteractionLang(
  discordLocale?: string | null,
  fallback: BotLang = 'es',
): BotLang {
  if (!discordLocale) {
    return fallback;
  }
  const normalized = discordLocale.toLowerCase();
  if (normalized.startsWith('es')) {
    return 'es';
  }
  if (normalized.startsWith('en')) {
    return 'en';
  }
  return fallback;
}

const FALLBACK_MESSAGE: Record<BotLang, string> = {
  es: 'No se pudo completar la operación con Amane. Inténtalo de nuevo más tarde.',
  en: 'Could not complete the operation with Amane. Please try again later.',
};

const UNKNOWN_COMMAND_MESSAGE: Record<BotLang, string> = {
  es: 'Comando no reconocido.',
  en: 'Unrecognized command.',
};

function formatRetryAfter(lang: BotLang, retryAfter?: number): string {
  if (typeof retryAfter === 'number' && Number.isFinite(retryAfter) && retryAfter > 0) {
    const seconds = Math.ceil(retryAfter);
    return lang === 'es'
      ? ` Vuelve a intentarlo en ${seconds} segundos.`
      : ` Please try again in ${seconds} seconds.`;
  }
  return lang === 'es'
    ? ' Vuelve a intentarlo en unos instantes.'
    : ' Please try again shortly.';
}

const ERROR_MESSAGE_BUILDERS: Record<string, (lang: BotLang, retryAfter?: number) => string> = {
  DISCORD_ACCOUNT_NOT_LINKED: (lang) =>
    lang === 'es'
      ? 'Tu cuenta de Discord no está vinculada a Amane. Entra en Amane Web (Ajustes → Integración con Discord), genera un código y ejecuta `/vincular` con ese código.'
      : 'Your Discord account is not linked to Amane. Open Amane Web (Settings → Discord Integration), generate a code and run `/vincular` with it.',
  INVALID_OR_EXPIRED_LINK_CODE: (lang) =>
    lang === 'es'
      ? 'El código de vinculación es inválido, ya venció (dura 10 minutos) o ya fue utilizado. Genera uno nuevo en Amane Web.'
      : 'The link code is invalid, expired (valid for 10 minutes) or already used. Generate a new one in Amane Web.',
  DISCORD_IDENTITY_ALREADY_LINKED: (lang) =>
    lang === 'es'
      ? 'Esta cuenta de Discord ya está vinculada a otro perfil de Amane.'
      : 'This Discord account is already linked to another Amane profile.',
  INVALID_DISCORD_USER_ID: (lang) =>
    lang === 'es'
      ? 'El identificador de usuario de Discord no es válido.'
      : 'The Discord user identifier is invalid.',
  ONBOARDING_REQUIRED: (lang) =>
    lang === 'es'
      ? 'Debes completar tu registro eligiendo un nombre de usuario en Amane Web antes de usar el bot.'
      : 'You must complete your registration by choosing a username in Amane Web before using the bot.',
  ACCOUNT_PENDING_DELETION: (lang) =>
    lang === 'es'
      ? 'Tu cuenta de Amane está pendiente de eliminación y no está activa. Reactívala en Amane Web para continuar.'
      : 'Your Amane account is pending deletion and is not active. Reactivate it in Amane Web to continue.',
  ACCOUNT_DELETED: (lang) =>
    lang === 'es'
      ? 'Tu cuenta de Amane fue eliminada y no está activa.'
      : 'Your Amane account has been deleted and is not active.',
  ACCOUNT_NOT_ACTIVE: (lang) =>
    lang === 'es'
      ? 'Tu cuenta de Amane no está activa. Revisa su estado en Amane Web.'
      : 'Your Amane account is not active. Check its status in Amane Web.',
  RATE_LIMIT_EXCEEDED: (lang, retryAfter) =>
    (lang === 'es'
      ? 'Has alcanzado el límite de peticiones a Amane.'
      : 'You have reached the Amane request limit.') + formatRetryAfter(lang, retryAfter),
  CONCURRENT_UPDATE: (lang) =>
    lang === 'es'
      ? 'Hubo un conflicto por una actualización simultánea en Amane. Inténtalo de nuevo.'
      : 'A concurrent update conflict occurred in Amane. Please try again.',
  EPISODE_LIMIT_EXCEEDED: (lang) =>
    lang === 'es'
      ? 'No puedes superar el total de episodios de esta obra.'
      : 'You cannot exceed the total number of episodes for this anime.',
  COMPLETION_NOT_ALLOWED_WHILE_AIRING: (lang) =>
    lang === 'es'
      ? 'No puedes marcar esta obra como completada mientras aún se está emitiendo.'
      : 'You cannot mark this anime as completed while it is still airing.',
  INVALID_EPISODE_COUNT: (lang) =>
    lang === 'es'
      ? 'La cantidad de episodios vistos no es válida.'
      : 'The watched episode count is invalid.',
  ANIME_ENTRY_NOT_FOUND: (lang) =>
    lang === 'es'
      ? 'Ese anime no se encuentra en tu lista personal de Amane.'
      : 'That anime was not found in your personal Amane list.',
  ANIME_NOT_FOUND: (lang) =>
    lang === 'es'
      ? 'No se encontró el anime solicitado.'
      : 'The requested anime was not found.',
  USER_NOT_FOUND: (lang) =>
    lang === 'es'
      ? 'No se encontró el usuario indicado en Amane o no está disponible para recibir esta acción.'
      : 'The specified user was not found in Amane or is not available for this action.',
  FRIENDSHIP_REQUIRED: (lang) =>
    lang === 'es'
      ? 'Solo puedes enviar recomendaciones a amigos aceptados en Amane.'
      : 'You can only send recommendations to accepted friends in Amane.',
  SELF_RECOMMENDATION_NOT_ALLOWED: (lang) =>
    lang === 'es'
      ? 'No puedes recomendarte un anime a ti mismo.'
      : 'You cannot recommend an anime to yourself.',
  RECIPIENT_ALREADY_WATCHING_OR_COMPLETED: (lang) =>
    lang === 'es'
      ? 'Tu amigo ya está viendo o ya completó ese anime.'
      : 'Your friend is already watching or has already completed that anime.',
  RECIPIENT_DROPPED_CONFIRMATION_REQUIRED: (lang) =>
    lang === 'es'
      ? 'Tu amigo abandonó (DROPPED) ese anime. Si aún deseas recomendárselo, vuelve a ejecutar `/recomendar` con `confirmar_abandonado: true`.'
      : 'Your friend dropped (DROPPED) that anime. If you still want to recommend it, run `/recomendar` again with `confirmar_abandonado: true`.',
  DUPLICATE_PENDING_RECOMMENDATION: (lang) =>
    lang === 'es'
      ? 'Ya existe una recomendación pendiente de ese anime para ese amigo.'
      : 'A pending recommendation for that anime to that friend already exists.',
  RECOMMENDATION_DAILY_QUOTA_EXCEEDED: (lang) =>
    lang === 'es'
      ? 'Alcanzaste tu cuota diaria de recomendaciones en Amane. Inténtalo más tarde.'
      : 'You have reached your daily recommendation quota in Amane. Please try again later.',
  RECOMMENDATION_PER_FRIEND_QUOTA_EXCEEDED: (lang) =>
    lang === 'es'
      ? 'Tu amigo ya tiene el máximo de recomendaciones pendientes tuyas. Espera a que las revise antes de enviarle más.'
      : 'Your friend already has the maximum number of pending recommendations from you. Wait until they review them before sending more.',
  INVALID_RECOMMENDATION_REASON: (lang) =>
    lang === 'es'
      ? 'El motivo de la recomendación debe tener entre 10 y 280 caracteres.'
      : 'The recommendation reason must be between 10 and 280 characters.',
  RECOMMENDATION_NOT_FOUND: (lang) =>
    lang === 'es'
      ? 'No se encontró esa recomendación en tu buzón.'
      : 'That recommendation was not found in your inbox.',
  RECOMMENDATION_ALREADY_PROCESSED: (lang) =>
    lang === 'es'
      ? 'Esa recomendación ya fue aceptada o descartada anteriormente.'
      : 'That recommendation has already been accepted or dismissed.',
  VALIDATION_ERROR: (lang) =>
    lang === 'es'
      ? 'Alguno de los datos enviados no es válido. Revisa los campos e inténtalo de nuevo.'
      : 'Some of the submitted data is invalid. Check the fields and try again.',
  FORBIDDEN_BOT_HEADER: (lang) =>
    lang === 'es'
      ? 'La petición no está autorizada para actuar en nombre del bot.'
      : 'The request is not authorized to act on behalf of the bot.',
  BOT_ROLE_REQUIRED: (lang) =>
    lang === 'es'
      ? 'El bot no tiene permisos suficientes para completar esta acción.'
      : 'The bot does not have sufficient permissions to complete this action.',
  INTERNAL_SERVER_ERROR: (lang) =>
    lang === 'es'
      ? 'Amane tuvo un problema interno. Inténtalo de nuevo más tarde.'
      : 'Amane encountered an internal problem. Please try again later.',
};

export function formatErrorCode(errorCode: string, lang: BotLang, retryAfter?: number): string {
  const builder = ERROR_MESSAGE_BUILDERS[errorCode];
  if (builder) {
    return builder(lang, retryAfter);
  }
  return FALLBACK_MESSAGE[lang];
}

export function formatUnknownCommand(lang: BotLang): string {
  return UNKNOWN_COMMAND_MESSAGE[lang];
}

interface ApiErrorLike {
  status: number;
  errorCode: string;
  retryAfter?: number;
}

function isApiErrorLike(error: unknown): error is ApiErrorLike {
  if (typeof error !== 'object' || error === null) {
    return false;
  }
  const candidate = error as Record<string, unknown>;
  return typeof candidate.errorCode === 'string' && typeof candidate.status === 'number';
}

/**
 * Translates any error to a friendly localized message without ever exposing
 * stack traces, raw backend details or internal URLs.
 */
export function formatApiError(error: unknown, lang: BotLang): string {
  if (isApiErrorLike(error)) {
    return formatErrorCode(error.errorCode, lang, error.retryAfter);
  }
  return FALLBACK_MESSAGE[lang];
}
