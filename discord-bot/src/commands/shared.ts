import type { AnimeSummary } from '../api/types.js';

export const AMANE_CRIMSON = 0xe11d48;

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function isUuid(value: string): boolean {
  return UUID_PATTERN.test(value);
}

export function isValidHttpUrl(value: string | null | undefined): value is string {
  if (!value) {
    return false;
  }
  try {
    const parsed = new URL(value);
    return parsed.protocol === 'http:' || parsed.protocol === 'https:';
  } catch {
    return false;
  }
}

export function truncateEmbedTitle(text: string, maxLength = 256): string {
  const trimmed = text.trim();
  if (!trimmed) {
    return '—';
  }
  if (trimmed.length <= maxLength) {
    return trimmed;
  }
  return `${trimmed.slice(0, Math.max(0, maxLength - 1))}…`;
}

export function truncateEmbedValue(text: string, maxLength = 1024): string {
  const trimmed = text.trim();
  if (!trimmed) {
    return '—';
  }
  if (trimmed.length <= maxLength) {
    return trimmed;
  }
  return `${trimmed.slice(0, Math.max(0, maxLength - 1))}…`;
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
