import { describe, expect, it } from 'vitest';
import { formatGenreLabel, normalizeSearchText, scoreFlexibleAnimeMatch } from './animeSearch';

const frieren = {
  canonicalTitle: 'Sousou no Frieren',
  englishTitle: "Frieren: Beyond Journey's End",
  genres: ['Adventure', 'Drama', 'Fantasy'],
};

const steinsGate = {
  canonicalTitle: 'Steins;Gate',
  englishTitle: 'Steins;Gate',
  genres: ['Sci-Fi', 'Thriller', 'Drama'],
};

describe('animeSearch utilities (F-TRK-001, RN-041)', () => {
  it('translates canonical genres to Spanish and keeps English labels', () => {
    expect(formatGenreLabel('Action', 'es')).toBe('Acción');
    expect(formatGenreLabel('Adventure', 'es')).toBe('Aventura');
    expect(formatGenreLabel('Fantasy', 'es')).toBe('Fantasía');
    expect(formatGenreLabel('Sci-Fi', 'es')).toBe('Ciencia Ficción');
    expect(formatGenreLabel('Slice of Life', 'es')).toBe('Recuentos de la vida');
    expect(formatGenreLabel('Thriller', 'es')).toBe('Suspenso');
    expect(formatGenreLabel('sci-fi', 'es')).toBe('Ciencia Ficción');
    expect(formatGenreLabel('Action', 'en')).toBe('Action');
    expect(formatGenreLabel('Unknown Genre', 'es')).toBe('Unknown Genre');
  });

  it('normalizes diacritics, punctuation and whitespace', () => {
    expect(normalizeSearchText('Steins;Gate')).toBe('steins gate');
    expect(normalizeSearchText("Frieren: Beyond Journey's End")).toBe('frieren beyond journey s end');
    expect(normalizeSearchText('  Pokémon   ×  Café  ')).toBe('pokemon cafe');
    expect(normalizeSearchText('Kimetsu-no-Yaiba')).toBe('kimetsu no yaiba');
  });

  it('scores exact, prefix, word-prefix, unordered, fuzzy typo matches and non-matches', () => {
    expect(scoreFlexibleAnimeMatch(frieren, 'sousou no frieren', 'es')).toBe(100);
    expect(scoreFlexibleAnimeMatch(frieren, 'frieren', 'es')).toBe(85);
    expect(scoreFlexibleAnimeMatch(frieren, 'jour', 'es')).toBe(70);
    expect(scoreFlexibleAnimeMatch(frieren, 'frieren sousou', 'es')).toBe(55);
    expect(scoreFlexibleAnimeMatch(frieren, 'frierne', 'es')).toBe(35);
    expect(scoreFlexibleAnimeMatch(steinsGate, 'stains gate', 'es')).toBe(35);
    expect(scoreFlexibleAnimeMatch(frieren, 'zzzzqqq', 'es')).toBe(0);
  });

  it('matches translated genre labels and punctuation-free queries', () => {
    expect(scoreFlexibleAnimeMatch(frieren, 'fantasia', 'es')).toBeGreaterThan(0);
    expect(scoreFlexibleAnimeMatch(steinsGate, 'sci fi', 'es')).toBeGreaterThan(0);
    expect(scoreFlexibleAnimeMatch(steinsGate, 'steins gate', 'en')).toBe(100);
  });
});
