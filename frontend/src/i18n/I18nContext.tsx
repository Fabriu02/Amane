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
