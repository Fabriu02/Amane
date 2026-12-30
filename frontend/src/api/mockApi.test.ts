import { describe, expect, it } from 'vitest';
import { api } from './client';
import { mockApi } from './mockApi';

describe('Amane Interactive Mockup API', () => {
  it('enforces RN-040 on airing open-ended anime and allows +1 without cap', async () => {
    const onePieceId = '01940000-0000-7000-8000-000000000003';
    const updated = await mockApi.updateProgress(onePieceId, 'INCREMENT');
    expect(updated.episodesWatched).toBeGreaterThan(1122);
    expect(updated.status).toBe('WATCHING');

    await expect(mockApi.startRewatch(onePieceId)).rejects.toThrow(/RN-035/);
  });

  it('supports rewatch start, cancel (RN-028), and -1 reversion (RN-027)', async () => {
    const frierenId = '01940000-0000-7000-8000-000000000001';
    const started = await mockApi.startRewatch(frierenId);
    expect(started.rewatchActive).toBe(true);
    expect(started.status).toBe('WATCHING');
    expect(started.episodesWatched).toBe(0);

    const cancelled = await mockApi.cancelRewatch(frierenId);
    expect(cancelled.rewatchActive).toBe(false);
    expect(cancelled.status).toBe('COMPLETED');
    expect(cancelled.episodesWatched).toBe(28);

    const reverted = await mockApi.updateProgress(frierenId, 'DECREMENT');
    expect(reverted.status).toBe('WATCHING');
    expect(reverted.episodesWatched).toBe(27);
  });

  it('exports GDPR JSON including externalIds (F-AUTH-006)', async () => {
    const exported = await mockApi.exportUserData();
    expect(exported.profile.username).toBeTruthy();
    expect(exported.list.length).toBeGreaterThan(0);
    expect(exported.list[0].externalIds.anilistId).toBeTruthy();
  });

  it('serves Phase 4 Bayesian Community Top and bilingual ES/EN discovery explanations (ADR-009)', async () => {
    const top = await mockApi.getCommunityTop();
    expect(top.items.length).toBeGreaterThan(0);
    expect(top.items[0].amaneScore).toBeGreaterThanOrEqual(top.items[1].amaneScore ?? 0);

    const enDiscovery = await mockApi.getDiscovery('en');
    expect(enDiscovery.items[0].explanation).toMatch(/Suggested/i);
  });

  it('supports direct numeric episode SET mode and public/private user profile views (RN-024..027)', async () => {
    const steinsGateId = '01940000-0000-7000-8000-000000000002';
    const setMidway = await mockApi.updateProgress(steinsGateId, 'SET', 14);
    expect(setMidway.episodesWatched).toBe(14);
    expect(setMidway.status).toBe('WATCHING');

    const setComplete = await mockApi.updateProgress(steinsGateId, 'SET', 24);
    expect(setComplete.episodesWatched).toBe(24);
    expect(setComplete.status).toBe('COMPLETED');

    const renProfile = await mockApi.getUserProfile('Ren01');
    expect(renProfile.username).toBe('Ren01');
    expect(renProfile.stats.totalEntries).toBe(3);

    // Kaito99 is FRIENDS_ONLY and not accepted yet -> stats zeroed & list 403 LIST_PRIVATE
    const kaitoProfile = await mockApi.getUserProfile('Kaito99');
    expect(kaitoProfile.stats.totalEntries).toBe(0);
    await expect(mockApi.getUserList('Kaito99')).rejects.toThrow(/RN-024/);
  });

  it('keeps method parity between api client and mockApi including suggestAnimes and getCatalogGenres', () => {
    const apiMethods = Object.keys(api).sort();
    const mockMethods = Object.keys(mockApi).sort();
    const networkOnly = new Set(['logout']);

    expect(mockMethods.filter((method) => !apiMethods.includes(method))).toEqual([]);
    expect(apiMethods.filter((method) => !mockMethods.includes(method) && !networkOnly.has(method))).toEqual([]);
    expect(typeof api.suggestAnimes).toBe('function');
    expect(typeof mockApi.suggestAnimes).toBe('function');
    expect(typeof api.getCatalogGenres).toBe('function');
    expect(typeof mockApi.getCatalogGenres).toBe('function');
  });

  it('supports live typeahead from 1-2 chars and flexible multi-title search (F-TRK-001)', async () => {
    const fr = await mockApi.suggestAnimes({ q: 'Fr' });
    expect(fr.items.length).toBeGreaterThan(0);
    expect(fr.items[0].canonicalTitle).toBe('Sousou no Frieren');

    const st = await mockApi.suggestAnimes({ q: 'St' });
    expect(st.items.some((item) => item.canonicalTitle === 'Steins;Gate')).toBe(true);

    const steins = await mockApi.searchAnimes({ q: 'steins gate' });
    expect(steins.content.some((anime) => anime.canonicalTitle === 'Steins;Gate')).toBe(true);

    const cyberpunk = await mockApi.searchAnimes({ q: 'cyberpunk edgerunners' });
    expect(cyberpunk.content[0]?.canonicalTitle).toBe('Cyberpunk: Edgerunners');

    const demonSlayer = await mockApi.searchAnimes({ q: 'Demon Slayer' });
    expect(demonSlayer.content.some((anime) => anime.englishTitle === 'Demon Slayer: Mugen Train')).toBe(true);

    const beyondJourney = await mockApi.searchAnimes({ q: 'Beyond Journey' });
    expect(beyondJourney.content.some((anime) => anime.canonicalTitle === 'Sousou no Frieren')).toBe(true);

    const unordered = await mockApi.searchAnimes({ q: 'frieren sousou' });
    expect(unordered.content.some((anime) => anime.canonicalTitle === 'Sousou no Frieren')).toBe(true);

    const typo = await mockApi.searchAnimes({ q: 'frierne' });
    expect(typo.content.some((anime) => anime.canonicalTitle === 'Sousou no Frieren')).toBe(true);
  });

  it('filters catalog and lists by genre and query while preserving RN-024 privacy', async () => {
    const sciFi = await mockApi.searchAnimes({ genre: 'sci-fi' });
    expect(sciFi.content.length).toBeGreaterThan(0);
    expect(sciFi.content.every((anime) => (anime.genres ?? []).some((g) => g.toLowerCase() === 'sci-fi'))).toBe(true);
    expect(sciFi.content.some((anime) => anime.canonicalTitle === 'Sousou no Frieren')).toBe(false);

    const sciFiMovie = await mockApi.searchAnimes({ genre: 'Action', format: 'MOVIE' });
    expect(sciFiMovie.content.every((anime) => anime.format === 'MOVIE')).toBe(true);

    const suggestions = await mockApi.suggestAnimes({ q: 'e', format: 'ONA', limit: 8 });
    expect(suggestions.items.every((anime) => anime.format === 'ONA')).toBe(true);

    const genres = await mockApi.getCatalogGenres();
    expect(genres.items).toContain('Sci-Fi');
    expect(genres.items).toContain('Mahou Shoujo');
    expect(new Set(genres.items).size).toBe(genres.items.length);
    expect(genres.items).toEqual([...genres.items].sort((a, b) => a.localeCompare(b)));

    const completedSciFi = await mockApi.getMyList('COMPLETED', { genre: 'Sci-Fi' });
    expect(completedSciFi.content.map((entry) => entry.anime.canonicalTitle).sort()).toEqual([
      'Cyberpunk: Edgerunners',
      'Steins;Gate',
    ]);

    const filteredByTitle = await mockApi.getMyList(undefined, { q: 'cyberpunk' });
    expect(filteredByTitle.content.map((entry) => entry.anime.canonicalTitle)).toEqual(['Cyberpunk: Edgerunners']);

    const renMystery = await mockApi.getUserList('Ren01', undefined, { genre: 'Mystery' });
    expect(renMystery.content.map((entry) => entry.anime.canonicalTitle)).toEqual(['Ergo Proxy']);

    const renWatchingSciFi = await mockApi.getUserList('Ren01', 'WATCHING', { genre: 'Sci-Fi' });
    expect(renWatchingSciFi.content.map((entry) => entry.anime.canonicalTitle)).toEqual(['Dandadan']);

    await expect(mockApi.getUserList('Kaito99', undefined, { genre: 'Action' })).rejects.toThrow(/RN-024/);
  });
});
