import { createContext, useContext, useState, type ReactNode } from 'react';
import type { AnimeSummary } from '../api/types';

export type UiLang = 'es' | 'en';
export type TitlePref = 'ROMAJI' | 'ENGLISH';

const LANG_KEY = 'amane.uiLang';
const TITLE_PREF_KEY = 'amane.titlePref';

export function getCurrentUiLang(): UiLang {
  return localStorage.getItem(LANG_KEY) === 'en' ? 'en' : 'es';
}

export function formatMessage(template: string, vars: Record<string, string | number>): string {
  return template.replace(/\{(\w+)\}/g, (_, key: string) =>
    Object.prototype.hasOwnProperty.call(vars, key) ? String(vars[key]) : `{${key}}`,
  );
}

export function translateSeason(season: string | null | undefined, t: UiDictionary): string {
  switch (season?.toUpperCase()) {
    case 'WINTER':
      return t.seasonWinter;
    case 'SPRING':
      return t.seasonSpring;
    case 'SUMMER':
      return t.seasonSummer;
    case 'FALL':
      return t.seasonFall;
    default:
      return season ?? '';
  }
}

const ES_DICTIONARY = {
  explore: 'Explorar',
  myList: 'Mi Lista',
  discoverNav: 'Descubrir',
  communityNav: 'Comunidad',
  inbox: 'Recomendaciones',
  discovery: 'Para vos',
  news: 'Secuelas',
  friends: 'Amigos',
  profile: 'Perfil',
  trendingTitle: 'Tendencias Globales',
  communityTopTitle: 'Mejor valorados en Amane',
  seasonalTitle: 'Temporada Actual',
  searchLabel: 'Buscar en el catálogo',
  searchPlaceholder: 'Escribí un título (ej. Frieren, Steins Gate)...',
  allGenresLabel: 'Todos los géneros',
  genreLabel: 'Género',
  listSearchLabel: 'Buscar en mi lista',
  listSearchPlaceholder: 'Escribí un título (ej. Frieren, Steins Gate)...',
  clearFilters: 'Limpiar filtros',
  discoveryTitle: 'Sugerencias para vos',
  discoverySubtitle: 'Obras afines a tus calificaciones que todavía no agregaste a tu lista.',
  amaneScoreLabel: 'Comunidad Amane',
  representative: 'Muestra sólida',
  calibrating: 'Pocos votos aún',
  cancel: 'Cancelar',
  close: 'Cerrar',
  loading: 'Cargando...',
  processing: 'Procesando...',
  saving: 'Guardando...',
  sending: 'Enviando...',
  generating: 'Generando...',

  // Navbar & Switches
  mainNavAriaLabel: 'Navegación principal',
  mobileNavAriaLabel: 'Navegación móvil',
  breadcrumbAriaLabel: 'Ruta de navegación',
  languagePrefsAriaLabel: 'Preferencias de idioma y títulos',
  uiLanguageSwitchLabel: 'Idioma',
  titleLanguageSwitchLabel: 'Títulos',
  titlePrefRomaji: 'Romaji',
  titlePrefEnglish: 'Inglés',
  switchUiLangTitle: 'Cambiar idioma de la interfaz a inglés',
  switchTitleToEnglishTitle: 'Mostrando títulos originales (Romaji). Clic para inglés',
  switchTitleToRomajiTitle: 'Mostrando títulos en inglés. Clic para original (Romaji)',
  notificationsTitle: 'Notificaciones',
  notificationsUnreadAria: 'Notificaciones ({count} sin leer)',
  settingsAndPrivacy: 'Ajustes y privacidad',
  signOut: 'Cerrar sesión',
  signIn: 'Iniciar sesión',
  demoLabel: 'Demo',
  demoSimulateOnboarding: 'Simular alta inicial',
  demoSimulateDeletion: 'Simular baja programada',
  demoCatalogOffline: 'Catálogo sin conexión',

  // UI Base Controls
  switchEnabled: 'Activado',
  switchDisabled: 'Desactivado',
  closeNotice: 'Cerrar aviso',

  // Watch Statuses (badge + tabs + select)
  watchStatusWatching: 'Viendo',
  watchStatusCompleted: 'Completado',
  watchStatusPlanning: 'Planificado',
  watchStatusOnHold: 'En pausa',
  watchStatusDropped: 'Abandonado',
  statusTabAll: 'Todos',
  statusTabWatching: 'Viendo',
  statusTabPlanning: 'Planificados',
  statusTabCompleted: 'Completados',
  statusTabOnHold: 'En pausa',
  statusTabDropped: 'Abandonados',

  // Anime Card & Catalog Metadata
  airingBadge: 'En emisión',
  airingFinished: 'Finalizado',
  upcoming: 'Próximamente',
  openEndedShort: 'Abierto',
  openEndedEpisodes: 'Episodios abiertos',
  epsShort: 'eps',
  epSingular: 'ep',
  episodesCount: '{count} episodios',
  seasonWinter: 'Invierno',
  seasonSpring: 'Primavera',
  seasonSummer: 'Verano',
  seasonFall: 'Otoño',

  // Explore Page
  formatLabel: 'Formato',
  filterByFormatAria: 'Filtrar por formato',
  formatAll: 'Todos',
  formatMovie: 'Película',
  formatSpecial: 'Especial',
  clearSearch: 'Limpiar búsqueda',
  titleSuggestionsAria: 'Sugerencias de títulos',
  searchingTitles: 'Buscando títulos...',
  noMatchesYet: 'Sin coincidencias todavía.',
  catalogDegradedBanner:
    'El proveedor externo responde con demora. Estás viendo los títulos guardados en Amane mientras se restablece la conexión.',
  resultsTitle: 'Resultados',
  searching: 'Buscando...',
  worksFoundCount: '{count} obras encontradas',
  searchEmptyTitle: 'No encontramos obras con esos criterios.',
  searchEmptyHint: 'Probá con otro título, quitá el filtro de género o el de formato.',
  featuredToday: '#01 DESTACADO HOY',
  viewFullDetails: 'Ver ficha completa',
  guestExploreCta:
    'Llevá tu registro de episodios al día y compartí recomendaciones directas con tus amigos.',
  sortSeasonalAria: 'Ordenar temporada',
  mostPopular: 'Más populares',
  highestRated: 'Mejor nota',

  // My List Page
  personalTrackerEyebrow: 'Seguimiento personal',
  exploreCatalog: 'Explorar catálogo',
  filterByStatusAria: 'Filtrar obras por estado',
  listFilteredEmptyTitle: 'No hay obras que coincidan con estos filtros.',
  listFilteredEmptyHint: 'Probá con otro género o limpiá la búsqueda.',
  listCategoryEmptyTitle: 'No tenés obras en esta categoría.',
  listCategoryEmptyHint: 'Buscá una serie o película en el catálogo para empezar tu registro.',
  rewatchingBadge: 'Repitiendo',
  rewatchSingular: 'repetición',
  rewatchPlural: 'repeticiones',
  filterListByGenreTitle: 'Filtrar mi lista por {genre}',
  episodeControlTitle:
    'Escribí la cantidad de episodios vistos y presioná Enter, o usá los botones - y +',
  alreadyZeroEpisodes: 'Ya estás en 0 episodios vistos',
  subtractEpisode: 'Restar 1 episodio',
  episodesWatchedAria: 'Cantidad de episodios vistos',
  alreadyMaxEpisodes: 'Ya alcanzaste el total de episodios emitidos',
  addEpisode: 'Sumar 1 episodio',
  entryStatusAria: 'Estado de {title}',
  entryScoreAria: 'Calificación de {title}',
  airingSuffix: '(en emisión)',
  unrated: 'Sin nota',
  rewatchButton: 'Repetir',
  rewatchButtonTitle: 'Volver a ver desde el episodio 0 conservando tu historial',
  cancelRewatchButton: 'Cancelar rep.',
  cancelRewatchButtonTitle: 'Cancelar la repetición actual',
  personalNoteAria: 'Nota personal de {title}',
  editPersonalNoteTitle: 'Ver o editar tu nota personal',
  addPersonalNoteTitle: 'Agregar nota personal',
  removeFromListAria: 'Quitar {title} de tu lista',
  removeFromListTitle: 'Quitar de mi lista',
  personalNoteLabel: 'Nota personal',
  personalNotePlaceholder: 'Anotá qué te pareció, por dónde vas o recordatorios personales...',
  personalNoteHint: 'La visibilidad de tus notas se controla desde Ajustes.',
  saveNote: 'Guardar nota',
  removeEntryConfirmTitle: '¿Quitar esta obra de tu lista?',
  removeEntryConfirmDescription:
    'Se eliminarán tu progreso de episodios, calificación y notas personales de "{title}". Podrás volver a agregarla cuando quieras.',
  saveChangeError: 'No pudimos guardar el cambio.',
  progressUpdatedToast: 'Progreso actualizado en "{title}".',
  progressIncrementedToast: '+1 episodio registrado en "{title}".',
  progressSetToast: 'Progreso actualizado a {count} episodios.',
  statusUpdatedToast: 'Estado actualizado en "{title}".',
  scoreSavedToast: 'Calificación ★ {score} guardada.',
  scoreClearedToast: 'Calificación quitada.',
  rewatchStartedToast: 'Iniciaste una nueva repetición de "{title}".',
  rewatchCancelledToast: 'Repetición cancelada.',
  noteSavedToast: 'Nota personal guardada.',
  entryRemovedToast: '"{title}" se quitó de tu lista.',

  // Anime Detail Page
  animeNotFoundTitle: 'No encontramos esta obra en el catálogo.',
  backToExplore: 'Volver a Explorar',
  globalScoreLabel: 'Nota Global',
  votesCount: '({count} votos)',
  rewatchIndexLabel: 'Índice de repetición',
  noRewatchesYet: 'Aún sin repeticiones',
  studioLabel: 'Estudio',
  inYourList: 'En tu lista:',
  editInMyList: 'Editar en Mi Lista →',
  statusInYourList: 'Estado en tu lista',
  notFinishedSuffix: '(no finalizado)',
  saveToMyList: 'Guardar en mi lista',
  recommendToFriend: 'Recomendar a un amigo',
  notFinishedNote: 'Nota: "Completado" se habilitará cuando la obra finalice su emisión.',
  sendDirectRecTitle: 'Enviar recomendación directa',
  sendDirectRecSubtitle:
    'Solo podés enviar recomendaciones a personas que ya estén en tu lista de amigos.',
  friendUsernameLabel: 'Usuario de tu amigo',
  friendUsernamePlaceholder: 'Ej.: Ren01',
  recReasonLabel: '¿Por qué se la recomendás?',
  recReasonPlaceholder: 'Contale qué tiene de especial sin arruinarle la trama...',
  recReasonHint: 'Entre 10 y 280 caracteres.',
  recReasonMinCharsError: 'Contale un poco más: faltan {remaining} caracteres (mínimo 10).',
  sendRecommendation: 'Enviar recomendación',
  sendRecDisabledReason: 'Completá el usuario y un motivo de al menos 10 caracteres',
  addedToListToast: '"{title}" se guardó en tu lista.',
  addToListError: 'No se pudo guardar en tu lista.',
  recSentToast: 'Recomendación enviada a @{username}.',
  recSendError: 'No se pudo enviar la recomendación. Verificá el usuario.',
  sequelsAndRelated: 'Secuelas y obras relacionadas',

  // Discovery & News Pages
  discoverSectionsAria: 'Secciones de Descubrir',
  coldStartStrong: 'Estamos afinando tu perfil:',
  coldStartText:
    'calificá al menos 3 obras con nota 7 o superior en tu lista para recibir sugerencias personalizadas por géneros y estudios.',
  newsTitle: 'Secuelas y nuevas entregas',
  newsSubtitle: 'Continuaciones de obras que ya seguís y que todavía no agregaste a tu lista.',
  newsEmptyTitle: 'Estás al día con tus franquicias.',
  newsEmptyHint:
    'Cuando se publique una nueva temporada o película relacionada con tu lista, aparecerá acá.',
  directSequel: 'Secuela directa',
  continuation: 'Continuación',
  viewDetailsArrow: 'Ver ficha →',

  // Community / Inbox Page
  communitySectionsAria: 'Secciones de Comunidad',
  inboxTitle: 'Buzón de recomendaciones',
  recDirectionAria: 'Dirección de recomendaciones',
  recTabReceived: 'Recibidas',
  recTabSent: 'Enviadas',
  recStatusPending: 'Pendiente',
  recStatusAccepted: 'Aceptada',
  recStatusDismissed: 'Descartada',
  inboxEmptyReceived: 'Todavía no recibiste recomendaciones.',
  inboxEmptySent: 'Todavía no enviaste recomendaciones.',
  inboxEmptyHint: 'Desde la ficha de cualquier anime podés sugerírselo directamente a un amigo.',
  sentBy: 'Enviada por',
  sentByDeletedAccount: 'Enviada por una cuenta dada de baja',
  sentTo: 'Para',
  addToMyList: 'Sumar a mi lista',
  dismiss: 'Descartar',
  recAcceptedToast: '"{title}" se sumó a tu lista como Planificado.',
  recAcceptError: 'No se pudo aceptar.',
  recDismissedToast: 'Recomendación descartada.',
  recDismissError: 'No se pudo descartar.',

  // Friends Page
  friendsTitle: 'Círculo de amigos',
  addFriendLabel: 'Agregar amigo por nombre de usuario',
  addFriendPlaceholder: 'Ej.: Ren01',
  addFriendHint: 'Podés compartir listas privadas y enviarte recomendaciones directas.',
  sendRequest: 'Enviar solicitud',
  sendRequestDisabledReason: 'Ingresá un nombre de usuario válido (3 a 20 letras o números)',
  friendsTabsAria: 'Categorías de amistades',
  friendsTabAccepted: 'Mis amigos',
  friendsTabIncoming: 'Solicitudes recibidas',
  friendsTabOutgoing: 'Solicitudes enviadas',
  friendsTabBlocked: 'Bloqueados',
  noBlockedUsers: 'No tenés usuarios bloqueados.',
  blockedOn: 'Bloqueado el {date}',
  unblock: 'Desbloquear',
  noFriendsYet: 'Todavía no agregaste amigos.',
  noIncomingRequests: 'No tenés solicitudes pendientes por responder.',
  noOutgoingRequests: 'No tenés solicitudes enviadas pendientes.',
  noFriendsHint: 'Enviá una solicitud arriba usando el @usuario de un amigo.',
  accept: 'Aceptar',
  reject: 'Rechazar',
  removeFriend: 'Quitar amigo',
  block: 'Bloquear',
  cancelRequest: 'Cancelar solicitud',
  friendRequestSentToast: 'Solicitud de amistad enviada a @{username}.',
  friendRequestError: 'No pudimos enviar la solicitud. Verificá el nombre de usuario.',
  friendAcceptedToast: 'Ahora vos y @{username} son amigos.',
  friendAcceptError: 'No se pudo aceptar.',
  friendRejectedToast: 'Rechazaste la solicitud de @{username}.',
  friendRemovedToast: 'Quitaste a @{username} de tu lista de amigos.',
  userBlockedToast: 'Bloqueaste a @{username}.',
  unblockedToast: 'Desbloqueaste a @{username}.',
  unblockError: 'No se pudo desbloquear.',
  requestCancelledToast: 'Cancelaste la solicitud a @{username}.',
  requestCancelError: 'No se pudo cancelar.',
  actionError: 'No pudimos completar la acción.',
  rejectModalTitle: '¿Rechazar la solicitud de @{username}?',
  removeModalTitle: '¿Quitar a @{username} de tus amigos?',
  blockModalTitle: '¿Bloquear a @{username}?',
  rejectModalDesc:
    '@{username} no podrá volver a enviarte una nueva solicitud durante las próximas 24 horas.',
  removeModalDesc:
    'Dejarán de ver las listas o notas configuradas como "Solo amigos" y ya no podrán enviarse recomendaciones directas.',
  blockModalDesc:
    'El bloqueo es silencioso: @{username} no recibirá ningún aviso, se disolverá el vínculo actual y dejarán de verse mutuamente.',
  rejectModalConfirm: 'Rechazar solicitud',
  removeModalConfirm: 'Quitar de mis amigos',
  blockModalConfirm: 'Bloquear usuario',

  // Profile Page
  visibilityListPublic: 'Lista pública',
  visibilityListFriendsOnly: 'Visible solo para amigos',
  visibilityListPrivate: 'Lista privada',
  profileNotFound: 'No encontramos el perfil @{username}.',
  profileNotFoundHint: 'Es posible que el nombre de usuario no exista o no esté disponible.',
  memberSince: 'Miembro desde {date}',
  manageMyList: 'Gestionar mi lista',
  metricWorks: 'Obras',
  metricWatching: 'Viendo',
  metricCompleted: 'Completadas',
  metricEpisodes: 'Episodios',
  metricRewatches: 'Repeticiones',
  metricMeanScore: 'Promedio',
  filterProfileListAria: 'Filtrar lista del perfil',
  profilePrivateMessage: '@{username} configuró su lista como {visibility}.',
  profileCategoryEmpty: 'No hay obras registradas en esta categoría.',

  // Settings Page
  profileAndVisibilityTitle: 'Perfil y visibilidad',
  profileAndVisibilitySubtitle:
    'Decidí quién puede consultar tu lista de seguimiento y tus notas personales.',
  bioLabel: 'Biografía',
  bioPlaceholder: 'Contá brevemente qué géneros o directores te gustan...',
  listVisibilityQuestion: '¿Quién puede ver tu lista de anime?',
  visOptionPublic: 'Pública',
  visOptionPublicDesc: 'Cualquier persona con sesión iniciada puede ver tu lista.',
  visOptionFriends: 'Solo amigos',
  visOptionFriendsDesc: 'Visible únicamente para tus amistades aceptadas.',
  visOptionPrivate: 'Privada',
  visOptionPrivateDesc: 'Solo vos podés consultar las obras de tu lista.',
  notesVisibilityQuestion: '¿Quién puede leer tus notas personales?',
  notesVisPrivate: 'Privadas',
  notesVisPrivateDesc: 'Tus comentarios personales quedan ocultos para todos.',
  notesVisFriends: 'Solo amigos',
  notesVisFriendsDesc: 'Tus amigos pueden leer las notas de tu lista.',
  notesVisPublic: 'Públicas',
  notesVisPublicDesc: 'Visibles junto a tu lista cuando tu perfil es público.',
  saveProfileChanges: 'Guardar cambios de perfil',
  profileSavedToast: 'Perfil y opciones de privacidad guardados.',
  profileSaveError: 'No se pudo guardar tu perfil.',
  emailAlertsTitle: 'Avisos por correo electrónico',
  emailAlertsSubtitle:
    'Cada interruptor se guarda al instante. Solo enviamos correos de los avisos que actives.',
  emailRecsLabel: 'Recomendaciones recibidas',
  emailRecsDesc: 'Recibí un aviso cuando un amigo te sugiera una serie o película.',
  emailFriendsLabel: 'Solicitudes de amistad',
  emailFriendsDesc: 'Enterate cuando alguien quiera sumarte a su círculo.',
  emailSequelsLabel: 'Nuevas temporadas y secuelas',
  emailSequelsDesc: 'Avisos cuando se anuncie una continuación de obras que ya viste.',
  emailAlertEnabledToast: 'Aviso por correo activado.',
  emailAlertDisabledToast: 'Aviso por correo desactivado.',
  emailAlertUpdateError: 'No pudimos actualizar esa preferencia.',
  downloadDataTitle: 'Descargar copia de tus datos',
  downloadDataSubtitle:
    'Exportá tu perfil, calificaciones, progreso y notas en un archivo JSON portable.',
  downloadJson: 'Descargar JSON',
  jsonDownloadStartedToast: 'Descarga iniciada en formato JSON.',
  jsonDownloadError: 'No pudimos generar el archivo.',
  deleteAccountTitle: 'Eliminar cuenta',
  deleteAccountSubtitle:
    'Tu cuenta entrará en un período de gracia de 30 días durante el cual podrás recuperarla iniciando sesión. Pasado ese plazo, tus datos personales se borrarán de forma irreversible.',
  deleteConfirmInputLabel: 'Escribí "{username}" para habilitar la baja',
  scheduleDeletionButton: 'Programar baja',
  scheduleDeletionDisabledReason:
    'Escribí tu nombre de usuario exacto en el campo anterior para continuar',
  deleteModalTitle: '¿Programar la eliminación de tu cuenta?',
  deleteModalDesc:
    'Se cerrará tu sesión activa y @{username} quedará oculto de inmediato. Si cambiás de opinión, tenés 30 días para iniciar sesión y cancelar la baja sin perder tu lista.',
  deleteModalConfirm: 'Sí, programar eliminación',
  deleteScheduleError: 'No se pudo programar la eliminación.',

  // Notifications Page
  activityUnreadLabel: 'Actividad · {count} sin leer',
  configureEmailAlertsLink: 'Configurar avisos por correo →',
  noNotifications: 'No tenés notificaciones nuevas.',
  newBadge: 'Nueva',
  markRead: 'Marcar leída',
  notificationReadToast: 'Notificación marcada como leída.',
  notificationReadError: 'No pudimos actualizar la notificación.',

  // Onboarding Page
  onboardingEyebrow: 'Paso único · Alta inicial',
  onboardingTitle: 'Elegí tu nombre de usuario',
  onboardingSubtitle:
    'Tu `@usuario` será tu dirección pública para compartir tu lista y recibir recomendaciones de amigos.',
  usernameLabel: 'Nombre de usuario',
  usernamePlaceholder: 'Ej.: Sakura01',
  usernameHint: 'Entre 3 y 20 letras o números, sin espacios.',
  usernameMinError: 'Debe tener al menos 3 caracteres.',
  usernameMaxError: 'No puede superar los 20 caracteres.',
  usernameCharsError: 'Usá únicamente letras (A-Z) y números (0-9), sin espacios ni símbolos.',
  onboardingEmailTitle: 'Avisos opcionales por correo electrónico',
  onboardingEmailSubtitle: 'Están desactivados por defecto. Podés cambiarlos cuando quieras.',
  onboardingEmailRecs: 'Recomendaciones directas',
  onboardingEmailFriends: 'Solicitudes de amistad',
  onboardingEmailSequels: 'Secuelas y nuevas temporadas',
  activateAccount: 'Activar cuenta',
  activating: 'Activando...',
  onboardingDisabledReason: 'Ingresá un nombre de usuario válido (3 a 20 letras o números)',
  onboardingWelcomeToast: '¡Bienvenido a Amane, @{username}!',
  onboardingError: 'No pudimos activar tu cuenta. Probá con otro usuario.',

  // Pending Deletion Page
  gracePeriodEyebrow: 'Período de gracia · 30 días',
  pendingDeletionTitle: 'Cuenta con baja programada',
  pendingDeletionPrefix: 'La cuenta',
  pendingDeletionMiddle: 'se eliminará definitivamente el',
  pendingDeletionSuffix: 'Podés cancelar la baja ahora mismo y recuperar tu historial completo.',
  recoverAccount: 'Recuperar mi cuenta',
  reactivating: 'Reactivando...',
  accountReactivatedToast: 'Tu cuenta fue reactivada. Tu lista sigue intacta.',
  accountReactivateError: 'No pudimos reactivar tu cuenta.',

  // Auth Callback Page
  authMissingCodeError: 'No recibimos la confirmación de inicio de sesión. Intentá ingresar nuevamente.',
  authValidationError: 'No pudimos validar tu sesión. Volvé a intentarlo.',
  authCallbackErrorTitle: 'No pudimos iniciar tu sesión',
  backToHome: 'Volver al inicio',
  signingInProgress: 'Iniciando tu sesión...',

  // Discord Link
  discordTitle: 'Integración con Discord',
  discordSubtitle:
    'Vinculá tu cuenta para usar /viendo, /recomendar y /novedades desde el bot oficial de Amane.',
  discordLinkedBadge: 'Vinculado',
  discordNotLinkedBadge: 'No vinculado',
  discordNotLinkedDescription:
    'Todavía no vinculaste una cuenta de Discord. Generá un código efímero y canjealo en Discord con /vincular.',
  discordIdentityGuardNote:
    'Si Discord es tu único método de acceso, por seguridad no podrás desvincularlo.',
  discordGenerateButton: 'Generar código de vinculación',
  discordRegenerateButton: 'Regenerar código',
  discordGenerating: 'Generando código...',
  discordGenerateSuccess: 'Código de vinculación generado. Vence en 10 minutos.',
  discordGenerateError: 'No pudimos generar el código de vinculación.',
  discordCodeTitle: 'Código de vinculación',
  discordCodeExpiry: 'Válido por 10 minutos y de un solo uso.',
  discordCodeExpiresAt: 'Vence',
  discordCommandLabel: 'Ejecutá este comando en Discord',
  discordCopyCommand: 'Copiar comando',
  discordCopied: 'Comando copiado al portapapeles.',
  discordCopyError: 'No pudimos copiar el comando. Copialo manualmente.',
  discordIdLabel: 'ID de Discord',
  discordLinkedAtLabel: 'Vinculado el',
  discordUnlinkButton: 'Desvincular Discord',
  discordUnlinkConfirmTitle: '¿Desvincular tu cuenta de Discord?',
  discordUnlinkConfirmDescription:
    'El bot dejará de reconocer tu cuenta de inmediato. Podrás volver a vincularla cuando quieras generando un código nuevo.',
  discordUnlinkConfirmLabel: 'Sí, desvincular',
  discordUnlinkSuccess: 'Cuenta de Discord desvinculada.',
  discordUnlinkError: 'No pudimos desvincular tu cuenta de Discord.',

  // MAL Import/Export
  malTransferOpen: 'Importar / Exportar MAL',
  malTransferSettingsAction: 'Migración MyAnimeList XML / JSON',
  malTransferTitle: 'Importar y exportar lista',
  malTransferSubtitle:
    'Migrá tu historial desde MyAnimeList o respaldá tu lista en formatos abiertos.',
  malExportSectionTitle: 'Exportar lista',
  malExportSectionDescription:
    'Descargá tu lista actual en formato compatible con MyAnimeList o en JSON portable.',
  malExportXml: 'Exportar XML (MAL)',
  malExportJson: 'Exportar JSON',
  malExportXmlSuccess: 'Descarga XML iniciada.',
  malExportJsonSuccess: 'Descarga JSON iniciada.',
  malExportError: 'No pudimos exportar tu lista.',
  malImportSectionTitle: 'Importar lista',
  malImportSectionDescription:
    'Acepta archivos .xml, .xml.gz o .json de hasta 5 MB y 2.500 entradas.',
  malImportChooseFile: 'Elegí un archivo',
  malImportNoFile: 'Todavía no seleccionaste ningún archivo.',
  malImportFileTooLarge: 'El archivo supera el límite de 5 MB.',
  malImportConflictLabel: '¿Qué hacemos con las obras que ya tenés en tu lista?',
  malImportConflictSkipLabel: 'Conservar mis entradas actuales',
  malImportConflictSkipDescription:
    'Las obras repetidas se omiten y tu progreso actual queda intacto (SKIP).',
  malImportConflictOverwriteLabel: 'Sobrescribir entradas repetidas',
  malImportConflictOverwriteDescription:
    'Las obras repetidas se actualizan con los datos del archivo (OVERWRITE).',
  malImportSubmit: 'Importar lista',
  malImportImporting: 'Importando lista...',
  malImportSuccess: 'Importación finalizada.',
  malImportError: 'No pudimos importar el archivo.',
  malReportTitle: 'Resultado de la importación',
  malReportProcessed: 'Procesadas',
  malReportImported: 'Importadas',
  malReportUpdated: 'Actualizadas',
  malReportSkipped: 'Omitidas',
  malReportAdjusted: 'Ajustadas por reglas',
  malReportUnlinked: 'Fichas UNLINKED',
  malReportAdjustments: 'Ajustes de dominio',
  malReportErrors: 'Filas con error',
  malReportRow: 'Fila',
} as const;

export type UiDictionary = { [K in keyof typeof ES_DICTIONARY]: string };

export const DICTIONARY: Record<UiLang, UiDictionary> = {
  es: ES_DICTIONARY,
  en: {
    explore: 'Explore',
    myList: 'My List',
    discoverNav: 'Discover',
    communityNav: 'Community',
    inbox: 'Recommendations',
    discovery: 'For you',
    news: 'Sequels',
    friends: 'Friends',
    profile: 'Profile',
    trendingTitle: 'Global Trending',
    communityTopTitle: 'Top Rated on Amane',
    seasonalTitle: 'Current Season',
    searchLabel: 'Search catalog',
    searchPlaceholder: 'Type a title (e.g. Frieren, Steins Gate)...',
    allGenresLabel: 'All genres',
    genreLabel: 'Genre',
    listSearchLabel: 'Search my list',
    listSearchPlaceholder: 'Type a title (e.g. Frieren, Steins Gate)...',
    clearFilters: 'Clear filters',
    discoveryTitle: 'Picked for you',
    discoverySubtitle: 'Works matching your ratings that are not in your list yet.',
    amaneScoreLabel: 'Amane Community',
    representative: 'Solid sample',
    calibrating: 'Few votes yet',
    cancel: 'Cancel',
    close: 'Close',
    loading: 'Loading...',
    processing: 'Processing...',
    saving: 'Saving...',
    sending: 'Sending...',
    generating: 'Generating...',

    // Navbar & Switches
    mainNavAriaLabel: 'Main navigation',
    mobileNavAriaLabel: 'Mobile navigation',
    breadcrumbAriaLabel: 'Breadcrumb',
    languagePrefsAriaLabel: 'Language and title preferences',
    uiLanguageSwitchLabel: 'Language',
    titleLanguageSwitchLabel: 'Titles',
    titlePrefRomaji: 'Romaji',
    titlePrefEnglish: 'English',
    switchUiLangTitle: 'Switch interface language to Spanish',
    switchTitleToEnglishTitle: 'Showing original titles (Romaji). Click for English',
    switchTitleToRomajiTitle: 'Showing English titles. Click for original (Romaji)',
    notificationsTitle: 'Notifications',
    notificationsUnreadAria: 'Notifications ({count} unread)',
    settingsAndPrivacy: 'Settings & privacy',
    signOut: 'Sign out',
    signIn: 'Sign in',
    demoLabel: 'Demo',
    demoSimulateOnboarding: 'Simulate onboarding',
    demoSimulateDeletion: 'Simulate scheduled deletion',
    demoCatalogOffline: 'Offline catalog',

    // UI Base Controls
    switchEnabled: 'Enabled',
    switchDisabled: 'Disabled',
    closeNotice: 'Close notice',

    // Watch Statuses
    watchStatusWatching: 'Watching',
    watchStatusCompleted: 'Completed',
    watchStatusPlanning: 'Plan to Watch',
    watchStatusOnHold: 'On Hold',
    watchStatusDropped: 'Dropped',
    statusTabAll: 'All',
    statusTabWatching: 'Watching',
    statusTabPlanning: 'Plan to Watch',
    statusTabCompleted: 'Completed',
    statusTabOnHold: 'On Hold',
    statusTabDropped: 'Dropped',

    // Anime Card & Catalog Metadata
    airingBadge: 'Airing',
    airingFinished: 'Finished',
    upcoming: 'Upcoming',
    openEndedShort: 'Ongoing',
    openEndedEpisodes: 'Open-ended episodes',
    epsShort: 'eps',
    epSingular: 'ep',
    episodesCount: '{count} episodes',
    seasonWinter: 'Winter',
    seasonSpring: 'Spring',
    seasonSummer: 'Summer',
    seasonFall: 'Fall',

    // Explore Page
    formatLabel: 'Format',
    filterByFormatAria: 'Filter by format',
    formatAll: 'All',
    formatMovie: 'Movie',
    formatSpecial: 'Special',
    clearSearch: 'Clear search',
    titleSuggestionsAria: 'Title suggestions',
    searchingTitles: 'Searching titles...',
    noMatchesYet: 'No matches yet.',
    catalogDegradedBanner:
      'The external catalog provider is responding slowly. You are viewing titles cached in Amane while the connection recovers.',
    resultsTitle: 'Results',
    searching: 'Searching...',
    worksFoundCount: '{count} works found',
    searchEmptyTitle: 'No works matched your filters.',
    searchEmptyHint: 'Try a different title, or clear the genre or format filter.',
    featuredToday: '#01 FEATURED TODAY',
    viewFullDetails: 'View full details',
    guestExploreCta:
      'Keep your episode progress up to date and share direct recommendations with your friends.',
    sortSeasonalAria: 'Sort season',
    mostPopular: 'Most popular',
    highestRated: 'Highest rated',

    // My List Page
    personalTrackerEyebrow: 'Personal tracker',
    exploreCatalog: 'Explore catalog',
    filterByStatusAria: 'Filter works by status',
    listFilteredEmptyTitle: 'No works match these filters.',
    listFilteredEmptyHint: 'Try another genre or clear your search.',
    listCategoryEmptyTitle: 'You have no works in this category.',
    listCategoryEmptyHint: 'Search for a series or movie in the catalog to start tracking.',
    rewatchingBadge: 'Rewatching',
    rewatchSingular: 'rewatch',
    rewatchPlural: 'rewatches',
    filterListByGenreTitle: 'Filter my list by {genre}',
    episodeControlTitle:
      'Type the watched episode count and press Enter, or use the - and + buttons',
    alreadyZeroEpisodes: 'Already at 0 watched episodes',
    subtractEpisode: 'Subtract 1 episode',
    episodesWatchedAria: 'Watched episodes count',
    alreadyMaxEpisodes: 'Already reached total aired episodes',
    addEpisode: 'Add 1 episode',
    entryStatusAria: 'Status of {title}',
    entryScoreAria: 'Score of {title}',
    airingSuffix: '(airing)',
    unrated: 'Unrated',
    rewatchButton: 'Rewatch',
    rewatchButtonTitle: 'Watch again from episode 0 while preserving your history',
    cancelRewatchButton: 'Cancel rewatch',
    cancelRewatchButtonTitle: 'Cancel current rewatch',
    personalNoteAria: 'Personal note for {title}',
    editPersonalNoteTitle: 'View or edit your personal note',
    addPersonalNoteTitle: 'Add personal note',
    removeFromListAria: 'Remove {title} from your list',
    removeFromListTitle: 'Remove from my list',
    personalNoteLabel: 'Personal note',
    personalNotePlaceholder: 'Write down your thoughts, current arc, or personal reminders...',
    personalNoteHint: 'Visibility of your notes is controlled from Settings.',
    saveNote: 'Save note',
    removeEntryConfirmTitle: 'Remove this work from your list?',
    removeEntryConfirmDescription:
      'Your episode progress, score, and personal notes for "{title}" will be removed. You can add it back anytime.',
    saveChangeError: 'We could not save the change.',
    progressUpdatedToast: 'Progress updated for "{title}".',
    progressIncrementedToast: '+1 episode logged for "{title}".',
    progressSetToast: 'Progress updated to {count} episodes.',
    statusUpdatedToast: 'Status updated for "{title}".',
    scoreSavedToast: 'Rating ★ {score} saved.',
    scoreClearedToast: 'Rating removed.',
    rewatchStartedToast: 'Started a new rewatch of "{title}".',
    rewatchCancelledToast: 'Rewatch cancelled.',
    noteSavedToast: 'Personal note saved.',
    entryRemovedToast: '"{title}" was removed from your list.',

    // Anime Detail Page
    animeNotFoundTitle: 'We could not find this work in the catalog.',
    backToExplore: 'Back to Explore',
    globalScoreLabel: 'Global Score',
    votesCount: '({count} votes)',
    rewatchIndexLabel: 'Rewatch index',
    noRewatchesYet: 'No rewatches yet',
    studioLabel: 'Studio',
    inYourList: 'In your list:',
    editInMyList: 'Edit in My List →',
    statusInYourList: 'Status in your list',
    notFinishedSuffix: '(not finished)',
    saveToMyList: 'Save to my list',
    recommendToFriend: 'Recommend to a friend',
    notFinishedNote: 'Note: "Completed" will be enabled once the anime finishes airing.',
    sendDirectRecTitle: 'Send direct recommendation',
    sendDirectRecSubtitle:
      'You can only send recommendations to people who are already in your friends list.',
    friendUsernameLabel: "Friend's username",
    friendUsernamePlaceholder: 'e.g. Ren01',
    recReasonLabel: 'Why do you recommend it?',
    recReasonPlaceholder: 'Tell them what makes it special without spoiling the plot...',
    recReasonHint: 'Between 10 and 280 characters.',
    recReasonMinCharsError: 'Add a bit more detail: {remaining} more characters needed (minimum 10).',
    sendRecommendation: 'Send recommendation',
    sendRecDisabledReason: 'Enter a username and a reason of at least 10 characters',
    addedToListToast: '"{title}" was saved to your list.',
    addToListError: 'Could not save to your list.',
    recSentToast: 'Recommendation sent to @{username}.',
    recSendError: 'Could not send recommendation. Check the username.',
    sequelsAndRelated: 'Sequels & related works',

    // Discovery & News Pages
    discoverSectionsAria: 'Discover sections',
    coldStartStrong: 'Fine-tuning your profile:',
    coldStartText:
      'rate at least 3 works with a score of 7 or higher in your list to unlock personalized genre and studio suggestions.',
    newsTitle: 'Sequels & new releases',
    newsSubtitle: 'Continuations of works you already follow that are not in your list yet.',
    newsEmptyTitle: 'You are up to date with your franchises.',
    newsEmptyHint:
      'When a new season or movie related to your list is released, it will appear here.',
    directSequel: 'Direct sequel',
    continuation: 'Continuation',
    viewDetailsArrow: 'View details →',

    // Community / Inbox Page
    communitySectionsAria: 'Community sections',
    inboxTitle: 'Recommendations inbox',
    recDirectionAria: 'Recommendation direction',
    recTabReceived: 'Received',
    recTabSent: 'Sent',
    recStatusPending: 'Pending',
    recStatusAccepted: 'Accepted',
    recStatusDismissed: 'Dismissed',
    inboxEmptyReceived: 'You have not received any recommendations yet.',
    inboxEmptySent: 'You have not sent any recommendations yet.',
    inboxEmptyHint: 'From any anime page you can recommend it directly to a friend.',
    sentBy: 'Sent by',
    sentByDeletedAccount: 'Sent by a deleted account',
    sentTo: 'To',
    addToMyList: 'Add to my list',
    dismiss: 'Dismiss',
    recAcceptedToast: '"{title}" was added to your list as Plan to Watch.',
    recAcceptError: 'Could not accept.',
    recDismissedToast: 'Recommendation dismissed.',
    recDismissError: 'Could not dismiss.',

    // Friends Page
    friendsTitle: 'Friends circle',
    addFriendLabel: 'Add friend by username',
    addFriendPlaceholder: 'e.g. Ren01',
    addFriendHint: 'You can share private lists and send direct recommendations.',
    sendRequest: 'Send request',
    sendRequestDisabledReason: 'Enter a valid username (3 to 20 letters or numbers)',
    friendsTabsAria: 'Friendship categories',
    friendsTabAccepted: 'My friends',
    friendsTabIncoming: 'Incoming requests',
    friendsTabOutgoing: 'Sent requests',
    friendsTabBlocked: 'Blocked',
    noBlockedUsers: 'You have no blocked users.',
    blockedOn: 'Blocked on {date}',
    unblock: 'Unblock',
    noFriendsYet: 'You have not added any friends yet.',
    noIncomingRequests: 'You have no pending incoming requests.',
    noOutgoingRequests: 'You have no pending sent requests.',
    noFriendsHint: 'Send a request above using a friend’s @username.',
    accept: 'Accept',
    reject: 'Reject',
    removeFriend: 'Remove friend',
    block: 'Block',
    cancelRequest: 'Cancel request',
    friendRequestSentToast: 'Friend request sent to @{username}.',
    friendRequestError: 'We could not send the request. Check the username.',
    friendAcceptedToast: 'You and @{username} are now friends.',
    friendAcceptError: 'Could not accept.',
    friendRejectedToast: 'You rejected @{username}’s request.',
    friendRemovedToast: 'Removed @{username} from your friends list.',
    userBlockedToast: 'Blocked @{username}.',
    unblockedToast: 'Unblocked @{username}.',
    unblockError: 'Could not unblock.',
    requestCancelledToast: 'Cancelled the request to @{username}.',
    requestCancelError: 'Could not cancel.',
    actionError: 'We could not complete the action.',
    rejectModalTitle: 'Reject @{username}’s request?',
    removeModalTitle: 'Remove @{username} from your friends?',
    blockModalTitle: 'Block @{username}?',
    rejectModalDesc:
      '@{username} will not be able to send you a new request for the next 24 hours.',
    removeModalDesc:
      'You will no longer see lists or notes set to "Friends only" and cannot send direct recommendations.',
    blockModalDesc:
      'Blocking is silent: @{username} will not be notified, your friendship will end, and neither of you will see the other.',
    rejectModalConfirm: 'Reject request',
    removeModalConfirm: 'Remove friend',
    blockModalConfirm: 'Block user',

    // Profile Page
    visibilityListPublic: 'Public list',
    visibilityListFriendsOnly: 'Friends only',
    visibilityListPrivate: 'Private list',
    profileNotFound: 'We could not find profile @{username}.',
    profileNotFoundHint: 'The username may not exist or may be unavailable.',
    memberSince: 'Member since {date}',
    manageMyList: 'Manage my list',
    metricWorks: 'Works',
    metricWatching: 'Watching',
    metricCompleted: 'Completed',
    metricEpisodes: 'Episodes',
    metricRewatches: 'Rewatches',
    metricMeanScore: 'Mean score',
    filterProfileListAria: 'Filter profile list',
    profilePrivateMessage: '@{username} set their list to {visibility}.',
    profileCategoryEmpty: 'No works recorded in this category.',

    // Settings Page
    profileAndVisibilityTitle: 'Profile & visibility',
    profileAndVisibilitySubtitle:
      'Choose who can view your watchlist and read your personal notes.',
    bioLabel: 'Bio',
    bioPlaceholder: 'Briefly share which genres or directors you enjoy...',
    listVisibilityQuestion: 'Who can see your anime list?',
    visOptionPublic: 'Public',
    visOptionPublicDesc: 'Any signed-in user can view your list.',
    visOptionFriends: 'Friends only',
    visOptionFriendsDesc: 'Visible only to your accepted friends.',
    visOptionPrivate: 'Private',
    visOptionPrivateDesc: 'Only you can view the entries in your list.',
    notesVisibilityQuestion: 'Who can read your personal notes?',
    notesVisPrivate: 'Private',
    notesVisPrivateDesc: 'Your personal notes remain hidden from everyone.',
    notesVisFriends: 'Friends only',
    notesVisFriendsDesc: 'Your friends can read the notes on your list.',
    notesVisPublic: 'Public',
    notesVisPublicDesc: 'Visible alongside your list when your profile is public.',
    saveProfileChanges: 'Save profile changes',
    profileSavedToast: 'Profile and privacy settings saved.',
    profileSaveError: 'Could not save your profile.',
    emailAlertsTitle: 'Email notifications',
    emailAlertsSubtitle:
      'Each toggle saves immediately. We only send emails for the alerts you enable.',
    emailRecsLabel: 'Received recommendations',
    emailRecsDesc: 'Receive an alert when a friend recommends a series or movie.',
    emailFriendsLabel: 'Friend requests',
    emailFriendsDesc: 'Find out when someone wants to add you to their circle.',
    emailSequelsLabel: 'New seasons & sequels',
    emailSequelsDesc: 'Alerts when a continuation of a work you watched is announced.',
    emailAlertEnabledToast: 'Email alert enabled.',
    emailAlertDisabledToast: 'Email alert disabled.',
    emailAlertUpdateError: 'We could not update that preference.',
    downloadDataTitle: 'Download a copy of your data',
    downloadDataSubtitle:
      'Export your profile, ratings, progress, and notes in a portable JSON file.',
    downloadJson: 'Download JSON',
    jsonDownloadStartedToast: 'JSON download started.',
    jsonDownloadError: 'We could not generate the file.',
    deleteAccountTitle: 'Delete account',
    deleteAccountSubtitle:
      'Your account will enter a 30-day grace period during which you can recover it by signing in. After that period, your personal data will be permanently deleted.',
    deleteConfirmInputLabel: 'Type "{username}" to enable deletion',
    scheduleDeletionButton: 'Schedule deletion',
    scheduleDeletionDisabledReason:
      'Type your exact username in the field above to continue',
    deleteModalTitle: 'Schedule deletion of your account?',
    deleteModalDesc:
      'Your active session will end and @{username} will be hidden immediately. If you change your mind, you have 30 days to sign in and cancel deletion without losing your list.',
    deleteModalConfirm: 'Yes, schedule deletion',
    deleteScheduleError: 'Could not schedule deletion.',

    // Notifications Page
    activityUnreadLabel: 'Activity · {count} unread',
    configureEmailAlertsLink: 'Configure email alerts →',
    noNotifications: 'You have no new notifications.',
    newBadge: 'New',
    markRead: 'Mark read',
    notificationReadToast: 'Notification marked as read.',
    notificationReadError: 'We could not update the notification.',

    // Onboarding Page
    onboardingEyebrow: 'Single step · Initial setup',
    onboardingTitle: 'Choose your username',
    onboardingSubtitle:
      'Your `@username` will be your public handle for sharing your list and receiving recommendations from friends.',
    usernameLabel: 'Username',
    usernamePlaceholder: 'e.g. Sakura01',
    usernameHint: '3 to 20 letters or numbers, no spaces.',
    usernameMinError: 'Must be at least 3 characters.',
    usernameMaxError: 'Cannot exceed 20 characters.',
    usernameCharsError: 'Use only letters (A-Z) and numbers (0-9), with no spaces or symbols.',
    onboardingEmailTitle: 'Optional email alerts',
    onboardingEmailSubtitle: 'Disabled by default. You can change them anytime.',
    onboardingEmailRecs: 'Direct recommendations',
    onboardingEmailFriends: 'Friend requests',
    onboardingEmailSequels: 'Sequels & new seasons',
    activateAccount: 'Activate account',
    activating: 'Activating...',
    onboardingDisabledReason: 'Enter a valid username (3 to 20 letters or numbers)',
    onboardingWelcomeToast: 'Welcome to Amane, @{username}!',
    onboardingError: 'We could not activate your account. Try a different username.',

    // Pending Deletion Page
    gracePeriodEyebrow: 'Grace period · 30 days',
    pendingDeletionTitle: 'Account scheduled for deletion',
    pendingDeletionPrefix: 'The account',
    pendingDeletionMiddle: 'will be permanently deleted on',
    pendingDeletionSuffix: 'You can cancel the deletion right now and restore your full history.',
    recoverAccount: 'Recover my account',
    reactivating: 'Reactivating...',
    accountReactivatedToast: 'Your account has been reactivated. Your list is intact.',
    accountReactivateError: 'We could not reactivate your account.',

    // Auth Callback Page
    authMissingCodeError: 'We did not receive the sign-in confirmation. Please try signing in again.',
    authValidationError: 'We could not validate your session. Please try again.',
    authCallbackErrorTitle: 'We could not sign you in',
    backToHome: 'Back to home',
    signingInProgress: 'Signing you in...',

    // Discord Link
    discordTitle: 'Discord integration',
    discordSubtitle:
      'Link your account to use /viendo, /recomendar and /novedades from the official Amane bot.',
    discordLinkedBadge: 'Linked',
    discordNotLinkedBadge: 'Not linked',
    discordNotLinkedDescription:
      'You have not linked a Discord account yet. Generate an ephemeral code and redeem it in Discord with /vincular.',
    discordIdentityGuardNote:
      'If Discord is your only sign-in method, you cannot unlink it for security reasons.',
    discordGenerateButton: 'Generate link code',
    discordRegenerateButton: 'Regenerate code',
    discordGenerating: 'Generating code...',
    discordGenerateSuccess: 'Link code generated. It expires in 10 minutes.',
    discordGenerateError: 'We could not generate the link code.',
    discordCodeTitle: 'Link code',
    discordCodeExpiry: 'Valid for 10 minutes and single-use.',
    discordCodeExpiresAt: 'Expires',
    discordCommandLabel: 'Run this command in Discord',
    discordCopyCommand: 'Copy command',
    discordCopied: 'Command copied to clipboard.',
    discordCopyError: 'We could not copy the command. Copy it manually.',
    discordIdLabel: 'Discord ID',
    discordLinkedAtLabel: 'Linked on',
    discordUnlinkButton: 'Unlink Discord',
    discordUnlinkConfirmTitle: 'Unlink your Discord account?',
    discordUnlinkConfirmDescription:
      'The bot will stop recognizing your account immediately. You can link it again anytime by generating a new code.',
    discordUnlinkConfirmLabel: 'Yes, unlink',
    discordUnlinkSuccess: 'Discord account unlinked.',
    discordUnlinkError: 'We could not unlink your Discord account.',

    // MAL Import/Export
    malTransferOpen: 'Import / Export MAL',
    malTransferSettingsAction: 'MyAnimeList XML / JSON migration',
    malTransferTitle: 'Import and export list',
    malTransferSubtitle:
      'Migrate your history from MyAnimeList or back up your list in open formats.',
    malExportSectionTitle: 'Export list',
    malExportSectionDescription:
      'Download your current list in a MyAnimeList-compatible format or as portable JSON.',
    malExportXml: 'Export XML (MAL)',
    malExportJson: 'Export JSON',
    malExportXmlSuccess: 'XML download started.',
    malExportJsonSuccess: 'JSON download started.',
    malExportError: 'We could not export your list.',
    malImportSectionTitle: 'Import list',
    malImportSectionDescription:
      'Accepts .xml, .xml.gz or .json files up to 5 MB and 2,500 entries.',
    malImportChooseFile: 'Choose a file',
    malImportNoFile: 'No file selected yet.',
    malImportFileTooLarge: 'The file exceeds the 5 MB limit.',
    malImportConflictLabel: 'What should we do with entries already in your list?',
    malImportConflictSkipLabel: 'Keep my current entries',
    malImportConflictSkipDescription:
      'Duplicate entries are skipped and your current progress stays intact (SKIP).',
    malImportConflictOverwriteLabel: 'Overwrite duplicate entries',
    malImportConflictOverwriteDescription:
      'Duplicate entries are updated with the file data (OVERWRITE).',
    malImportSubmit: 'Import list',
    malImportImporting: 'Importing list...',
    malImportSuccess: 'Import finished.',
    malImportError: 'We could not import the file.',
    malReportTitle: 'Import result',
    malReportProcessed: 'Processed',
    malReportImported: 'Imported',
    malReportUpdated: 'Updated',
    malReportSkipped: 'Skipped',
    malReportAdjusted: 'Adjusted by rules',
    malReportUnlinked: 'UNLINKED stubs',
    malReportAdjustments: 'Domain adjustments',
    malReportErrors: 'Row errors',
    malReportRow: 'Row',
  },
};

interface I18nContextValue {
  lang: UiLang;
  setLang: (lang: UiLang) => void;
  titlePref: TitlePref;
  setTitlePref: (pref: TitlePref) => void;
  t: UiDictionary;
  formatTitle: (anime: Pick<AnimeSummary, 'canonicalTitle' | 'englishTitle'>) => string;
}

const I18nContext = createContext<I18nContextValue | null>(null);

export function I18nProvider({ children }: { children: ReactNode }) {
  const [lang, setLangState] = useState<UiLang>(getCurrentUiLang());
  const [titlePref, setTitlePrefState] = useState<TitlePref>(
    localStorage.getItem(TITLE_PREF_KEY) === 'ENGLISH' ? 'ENGLISH' : 'ROMAJI',
  );

  function setLang(next: UiLang) {
    localStorage.setItem(LANG_KEY, next);
    setLangState(next);
  }

  function setTitlePref(next: TitlePref) {
    localStorage.setItem(TITLE_PREF_KEY, next);
    setTitlePrefState(next);
  }

  function formatTitle(anime: Pick<AnimeSummary, 'canonicalTitle' | 'englishTitle'>): string {
    if (titlePref === 'ENGLISH' && anime.englishTitle) {
      return anime.englishTitle;
    }
    return anime.canonicalTitle;
  }

  return (
    <I18nContext.Provider value={{ lang, setLang, titlePref, setTitlePref, t: DICTIONARY[lang], formatTitle }}>
      {children}
    </I18nContext.Provider>
  );
}

export function useI18n(): I18nContextValue {
  const ctx = useContext(I18nContext);
  if (!ctx) throw new Error('useI18n must be used within I18nProvider');
  return ctx;
}
