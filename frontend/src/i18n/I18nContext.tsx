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
    inbox: 'Buzón',
    discovery: 'Afinidad',
    news: 'Novedades',
    friends: 'Amigos',
    profile: 'Perfil',
    trendingTitle: 'Tendencias Globales',
    communityTopTitle: 'Top Comunitario de Amane (Bayesiano)',
    seasonalTitle: 'Temporada Actual',
    searchPlaceholder: 'Buscar anime por título, género o estudio (mín. 3 caracteres)...',
    discoveryTitle: 'Descubrimiento por Afinidad',
    discoverySubtitle: 'Sugerencias personalizadas excluyendo obras ya registradas en tu lista (RN-010, RN-036..038).',
    amaneScoreLabel: 'Comunidad Amane (Bayesiano C=10)',
    representative: 'Muestra representativa',
    calibrating: 'En calibración',
  },
  en: {
    explore: 'Explore',
    myList: 'My List',
    inbox: 'Inbox',
    discovery: 'Discovery',
    news: 'Sequels',
    friends: 'Friends',
    profile: 'Profile',
    trendingTitle: 'Global Trending',
    communityTopTitle: 'Amane Community Top (Bayesian)',
    seasonalTitle: 'Current Season',
    searchPlaceholder: 'Search anime by title, genre, or studio (min. 3 chars)...',
    discoveryTitle: 'Affinity Discovery',
    discoverySubtitle: 'Personalized suggestions excluding works already in your list (RN-010, RN-036..038).',
    amaneScoreLabel: 'Amane Community (Bayesian C=10)',
    representative: 'Representative sample',
    calibrating: 'Calibrating',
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
