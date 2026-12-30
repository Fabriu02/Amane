import { createContext, useContext, useState, type ReactNode } from 'react';
import type { AnimeSummary } from '../api/types';

export type UiLang = 'es' | 'en';
export type TitlePref = 'ROMAJI' | 'ENGLISH';

const LANG_KEY = 'amane.uiLang';
const TITLE_PREF_KEY = 'amane.titlePref';

export function getCurrentUiLang(): UiLang {
  return localStorage.getItem(LANG_KEY) === 'en' ? 'en' : 'es';
}

const DICTIONARY = {
  es: {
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
    discordTitle: 'Integración con Discord',
    discordSubtitle: 'Vinculá tu cuenta para usar /viendo, /recomendar y /novedades desde el bot oficial de Amane.',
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
    malTransferOpen: 'Importar / Exportar MAL',
    malTransferSettingsAction: 'Migración MyAnimeList XML / JSON',
    malTransferTitle: 'Importar y exportar lista',
    malTransferSubtitle: 'Migrá tu historial desde MyAnimeList o respaldá tu lista en formatos abiertos.',
    malExportSectionTitle: 'Exportar lista',
    malExportSectionDescription:
      'Descargá tu lista actual en formato compatible con MyAnimeList o en JSON portable.',
    malExportXml: 'Exportar XML (MAL)',
    malExportJson: 'Exportar JSON',
    malExportXmlSuccess: 'Descarga XML iniciada.',
    malExportJsonSuccess: 'Descarga JSON iniciada.',
    malExportError: 'No pudimos exportar tu lista.',
    malImportSectionTitle: 'Importar lista',
    malImportSectionDescription: 'Acepta archivos .xml, .xml.gz o .json de hasta 5 MB y 2.500 entradas.',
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
  },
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
    discordTitle: 'Discord integration',
    discordSubtitle: 'Link your account to use /viendo, /recomendar and /novedades from the official Amane bot.',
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
    malTransferOpen: 'Import / Export MAL',
    malTransferSettingsAction: 'MyAnimeList XML / JSON migration',
    malTransferTitle: 'Import and export list',
    malTransferSubtitle: 'Migrate your history from MyAnimeList or back up your list in open formats.',
    malExportSectionTitle: 'Export list',
    malExportSectionDescription:
      'Download your current list in a MyAnimeList-compatible format or as portable JSON.',
    malExportXml: 'Export XML (MAL)',
    malExportJson: 'Export JSON',
    malExportXmlSuccess: 'XML download started.',
    malExportJsonSuccess: 'JSON download started.',
    malExportError: 'We could not export your list.',
    malImportSectionTitle: 'Import list',
    malImportSectionDescription: 'Accepts .xml, .xml.gz or .json files up to 5 MB and 2,500 entries.',
    malImportChooseFile: 'Choose a file',
    malImportNoFile: 'No file selected yet.',
    malImportFileTooLarge: 'The file exceeds the 5 MB limit.',
    malImportConflictLabel: 'What should we do with entries already in your list?',
    malImportConflictSkipLabel: 'Keep my current entries',
    malImportConflictSkipDescription: 'Duplicate entries are skipped and your current progress stays intact (SKIP).',
    malImportConflictOverwriteLabel: 'Overwrite duplicate entries',
    malImportConflictOverwriteDescription: 'Duplicate entries are updated with the file data (OVERWRITE).',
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
} as const;

interface I18nContextValue {
  lang: UiLang;
  setLang: (lang: UiLang) => void;
  titlePref: TitlePref;
  setTitlePref: (pref: TitlePref) => void;
  t: (typeof DICTIONARY)['es'] | (typeof DICTIONARY)['en'];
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
