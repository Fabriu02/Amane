import { describe, expect, it } from 'vitest';
import { getWatchStatusLabel } from '../components/ui/Navigation';
import { DICTIONARY, formatMessage, translateSeason } from './I18nContext';

describe('I18nContext dictionary & helpers (ADR-009)', () => {
  it('maintains 1:1 key parity between DICTIONARY.es and DICTIONARY.en with no empty strings', () => {
    const esKeys = Object.keys(DICTIONARY.es).sort();
    const enKeys = Object.keys(DICTIONARY.en).sort();

    expect(esKeys).toEqual(enKeys);
    expect(esKeys.length).toBeGreaterThan(100);

    for (const key of esKeys) {
      const typedKey = key as keyof typeof DICTIONARY.es;
      expect(typeof DICTIONARY.es[typedKey]).toBe('string');
      expect(typeof DICTIONARY.en[typedKey]).toBe('string');
      expect(DICTIONARY.es[typedKey].trim().length, `Empty ES key: ${key}`).toBeGreaterThan(0);
      expect(DICTIONARY.en[typedKey].trim().length, `Empty EN key: ${key}`).toBeGreaterThan(0);
    }
  });

  it('provides representative labels for language and title switches in ES and EN', () => {
    expect(DICTIONARY.es.uiLanguageSwitchLabel).toBe('Idioma');
    expect(DICTIONARY.en.uiLanguageSwitchLabel).toBe('Language');

    expect(DICTIONARY.es.titleLanguageSwitchLabel).toBe('Títulos');
    expect(DICTIONARY.en.titleLanguageSwitchLabel).toBe('Titles');

    expect(DICTIONARY.es.titlePrefRomaji).toBe('Romaji');
    expect(DICTIONARY.en.titlePrefRomaji).toBe('Romaji');

    expect(DICTIONARY.es.titlePrefEnglish).toBe('Inglés');
    expect(DICTIONARY.en.titlePrefEnglish).toBe('English');
  });

  it('translates WatchStatus labels cleanly in both ES and EN', () => {
    expect(getWatchStatusLabel('WATCHING', DICTIONARY.es)).toBe('Viendo');
    expect(getWatchStatusLabel('WATCHING', DICTIONARY.en)).toBe('Watching');

    expect(getWatchStatusLabel('COMPLETED', DICTIONARY.es)).toBe('Completado');
    expect(getWatchStatusLabel('COMPLETED', DICTIONARY.en)).toBe('Completed');

    expect(getWatchStatusLabel('PLANNING', DICTIONARY.es)).toBe('Planificado');
    expect(getWatchStatusLabel('PLANNING', DICTIONARY.en)).toBe('Plan to Watch');

    expect(getWatchStatusLabel('ON_HOLD', DICTIONARY.es)).toBe('En pausa');
    expect(getWatchStatusLabel('ON_HOLD', DICTIONARY.en)).toBe('On Hold');

    expect(getWatchStatusLabel('DROPPED', DICTIONARY.es)).toBe('Abandonado');
    expect(getWatchStatusLabel('DROPPED', DICTIONARY.en)).toBe('Dropped');
  });

  it('interpolates templates and translates seasons correctly', () => {
    expect(formatMessage(DICTIONARY.es.worksFoundCount, { count: 12 })).toBe('12 obras encontradas');
    expect(formatMessage(DICTIONARY.en.worksFoundCount, { count: 12 })).toBe('12 works found');

    expect(translateSeason('FALL', DICTIONARY.es)).toBe('Otoño');
    expect(translateSeason('FALL', DICTIONARY.en)).toBe('Fall');
    expect(translateSeason('SPRING', DICTIONARY.es)).toBe('Primavera');
    expect(translateSeason('SPRING', DICTIONARY.en)).toBe('Spring');
  });
});
