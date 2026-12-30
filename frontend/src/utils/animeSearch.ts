import type { AnimeSummary } from '../api/types';

export const CANONICAL_GENRES = [
  'Action',
  'Adventure',
  'Comedy',
  'Drama',
  'Ecchi',
  'Fantasy',
  'Horror',
  'Mahou Shoujo',
  'Mecha',
  'Music',
  'Mystery',
  'Psychological',
  'Romance',
  'Sci-Fi',
  'Slice of Life',
  'Sports',
  'Supernatural',
  'Thriller',
] as const;

const GENRE_LABELS_ES: Record<string, string> = {
  Action: 'Acción',
  Adventure: 'Aventura',
  Comedy: 'Comedia',
  Drama: 'Drama',
  Ecchi: 'Ecchi',
  Fantasy: 'Fantasía',
  Horror: 'Terror',
  'Mahou Shoujo': 'Mahou Shoujo',
  Mecha: 'Mecha',
  Music: 'Música',
  Mystery: 'Misterio',
  Psychological: 'Psicológico',
  Romance: 'Romance',
  'Sci-Fi': 'Ciencia Ficción',
  'Slice of Life': 'Recuentos de la vida',
  Sports: 'Deportes',
  Supernatural: 'Sobrenatural',
  Thriller: 'Suspenso',
};

/**
 * Traduce etiquetas de géneros canónicos al español cuando lang === 'es'.
 * En inglés mantiene el nombre canónico. Fallback al valor original.
 */
export function formatGenreLabel(genre: string, lang: 'es' | 'en'): string {
  if (lang === 'en') return genre;
  const trimmed = genre.trim();
  if (GENRE_LABELS_ES[trimmed]) return GENRE_LABELS_ES[trimmed];
  const match = Object.keys(GENRE_LABELS_ES).find((key) => key.toLowerCase() === trimmed.toLowerCase());
  return match ? GENRE_LABELS_ES[match] : genre;
}

/**
 * Normaliza texto para búsqueda flexible: quita diacríticos, minúsculas,
 * reemplaza puntuación/símbolos por espacios simples y colapsa espacios.
 */
export function normalizeSearchText(input: string): string {
  return input
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim();
}

function damerauLevenshtein(a: string, b: string): number {
  const m = a.length;
  const n = b.length;
  if (m === 0) return n;
  if (n === 0) return m;

  const d: number[][] = Array.from({ length: m + 1 }, () => new Array<number>(n + 1).fill(0));
  for (let i = 0; i <= m; i++) d[i][0] = i;
  for (let j = 0; j <= n; j++) d[0][j] = j;

  for (let i = 1; i <= m; i++) {
    for (let j = 1; j <= n; j++) {
      const cost = a[i - 1] === b[j - 1] ? 0 : 1;
      d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost);
      if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) {
        d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
      }
    }
  }
  return d[m][n];
}

function trigrams(value: string): string[] {
  const compact = value.replace(/\s+/g, '');
  if (compact.length < 3) return compact ? [compact] : [];
  const out: string[] = [];
  for (let i = 0; i <= compact.length - 3; i++) {
    out.push(compact.slice(i, i + 3));
  }
  return out;
}

/**
 * Puntaje de coincidencia flexible (F-TRK-001, RN-041):
 * - 100: título exacto normalizado
 * - 85: prefijo de título
 * - 70: prefijo de palabra (o prefijo de género canónico/traducido)
 * - 55: todos los tokens presentes en cualquier orden (títulos/géneros)
 * - 35: distancia de edición (Damerau-Levenshtein <= 1) o similitud de trigramas
 * - 0: sin coincidencia
 */
export function scoreFlexibleAnimeMatch(
  anime: Pick<AnimeSummary, 'canonicalTitle' | 'englishTitle' | 'genres'>,
  rawQuery: string,
  lang: 'es' | 'en' = 'es',
): number {
  const query = normalizeSearchText(rawQuery);
  if (!query) return 0;

  const titles = [normalizeSearchText(anime.canonicalTitle), normalizeSearchText(anime.englishTitle ?? '')].filter(
    Boolean,
  );

  const genreVariants: string[] = [];
  for (const genre of anime.genres ?? []) {
    genreVariants.push(normalizeSearchText(genre));
    genreVariants.push(normalizeSearchText(formatGenreLabel(genre, 'es')));
    genreVariants.push(normalizeSearchText(formatGenreLabel(genre, 'en')));
    genreVariants.push(normalizeSearchText(formatGenreLabel(genre, lang)));
  }
  const genres = Array.from(new Set(genreVariants.filter(Boolean)));

  const allParts = [...titles, ...genres];
  const haystack = allParts.join(' ');
  const queryTokens = query.split(' ').filter(Boolean);
  const words = allParts.flatMap((part) => part.split(' ')).filter(Boolean);

  if (titles.includes(query)) return 100;
  if (genres.includes(query)) return 80;

  if (titles.some((title) => title.startsWith(query))) return 85;
  if (genres.some((genre) => genre.startsWith(query))) return 70;

  if (queryTokens.length === 1 && words.some((word) => word.startsWith(query))) return 70;

  if (queryTokens.every((token) => haystack.includes(token))) return 55;

  const fuzzyTokens = queryTokens.every((token) => {
    if (token.length < 3) return false;
    if (haystack.includes(token)) return true;
    return words.some(
      (word) => Math.abs(word.length - token.length) <= 1 && damerauLevenshtein(token, word) <= 1,
    );
  });
  if (fuzzyTokens) return 35;

  if (query.length >= 4) {
    const queryTrigrams = trigrams(query);
    if (queryTrigrams.length > 0) {
      for (const title of titles) {
        const titleTrigrams = new Set(trigrams(title));
        const matched = queryTrigrams.filter((tri) => titleTrigrams.has(tri)).length;
        if (matched / queryTrigrams.length >= 0.6) return 35;
      }
    }
  }

  return 0;
}
