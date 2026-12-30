import type { AnimeSummary } from '../api/types.js';

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function isUuid(value: string): boolean {
  return UUID_PATTERN.test(value);
}

export function animeTitleMatches(anime: AnimeSummary, query: string): boolean {
  const normalized = query.trim().toLowerCase();
  if (!normalized) {
    return false;
  }
  const canonical = anime.canonicalTitle.trim().toLowerCase();
  const english = typeof anime.englishTitle === 'string' ? anime.englishTitle.trim().toLowerCase() : '';
  return canonical === normalized || (english.length > 0 && english === normalized);
}
