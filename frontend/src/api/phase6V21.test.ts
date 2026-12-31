import { describe, expect, it } from 'vitest';
import { api } from './client';
import { mockApi } from './mockApi';

const FRIEREN_ID = '01940000-0000-7000-8000-000000000001';
const STEINS_GATE_ID = '01940000-0000-7000-8000-000000000002';
const ONE_PIECE_ID = '01940000-0000-7000-8000-000000000003';
const KIMETSU_ID = '01940000-0000-7000-8000-000000000004';
const ERGO_PROXY_ID = '01940000-0000-7000-8000-000000000005';
const DANDADAN_ID = '01940000-0000-7000-8000-000000000006';
const EDGERUNNERS_ID = '01940000-0000-7000-8000-000000000007';
const FRIEREN_S2_ID = '01940000-0000-7000-8000-000000000008';

describe('Phase 6 V2.1 — Episode Heatmap, Favorites Showcase & Enriched Profile (T-043)', () => {
  it('exposes the five Phase 6 V2.1 methods on both api and mockApi', () => {
    expect(typeof api.getAnimeEpisodes).toBe('function');
    expect(typeof api.rateAnimeEpisode).toBe('function');
    expect(typeof api.deleteAnimeEpisodeRating).toBe('function');
    expect(typeof api.getMyFavoriteAnimes).toBe('function');
    expect(typeof api.updateMyFavoriteAnimes).toBe('function');

    expect(typeof mockApi.getAnimeEpisodes).toBe('function');
    expect(typeof mockApi.rateAnimeEpisode).toBe('function');
    expect(typeof mockApi.deleteAnimeEpisodeRating).toBe('function');
    expect(typeof mockApi.getMyFavoriteAnimes).toBe('function');
    expect(typeof mockApi.updateMyFavoriteAnimes).toBe('function');
  });

  it('loads paginated episodes, applies live Bayesian (C=5) updates on rating/deletion, and rejects NOT_YET_AIRED (RN-044, ADR-012)', async () => {
    // Pagination + filler/recap metadata on One Piece (30 episodes -> 2 pages of 25)
    const page0 = await mockApi.getAnimeEpisodes(ONE_PIECE_ID, 0, 25);
    expect(page0.page.size).toBe(25);
    expect(page0.page.totalElements).toBe(30);
    expect(page0.page.totalPages).toBe(2);
    expect(page0.page.content).toHaveLength(25);
    expect(page0.heatmap).toHaveLength(30);
    expect(page0.heatmap.some((cell) => cell.isFiller)).toBe(true);
    expect(page0.heatmap.some((cell) => cell.isRecap)).toBe(true);
    expect(page0.summary.highestRatedEpisodeNumber).toBe(30);

    const page1 = await mockApi.getAnimeEpisodes(ONE_PIECE_ID, 1, 25);
    expect(page1.page.page).toBe(1);
    expect(page1.page.content).toHaveLength(5);
    expect(page1.page.content[0].episodeNumber).toBe(26);

    // Live Bayesian C=5 update on Frieren episode 1 (prior = amaneScore 9.35, voteCount >= 10)
    const beforeOverview = await mockApi.getAnimeEpisodes(FRIEREN_ID, 0, 25);
    const ep1Before = beforeOverview.page.content[0];
    expect(ep1Before.episodeNumber).toBe(1);
    expect(ep1Before.userScore).toBeNull();
    const originalVotes = ep1Before.voteCount;
    const originalScore = ep1Before.communityScore!;

    // Vote 1 -> Bayesian C=5 pulls score strictly down and updates heatmap, page and summary
    const ratedLow = await mockApi.rateAnimeEpisode(FRIEREN_ID, 1, 1);
    expect(ratedLow.userScore).toBe(1);
    expect(ratedLow.voteCount).toBe(originalVotes + 1);
    expect(ratedLow.communityScore).toBeLessThan(originalScore);

    // Verify exact C=5 Bayesian consistency between rating 1 and rating 10:
    // deltaScore = (10 - 1) / (originalVotes + 1 + 5)
    const ratedHigh = await mockApi.rateAnimeEpisode(FRIEREN_ID, 1, 10);
    expect(ratedHigh.userScore).toBe(10);
    expect(ratedHigh.voteCount).toBe(originalVotes + 1);
    const expectedDelta = 9 / (originalVotes + 1 + 5);
    const observedDelta = ratedHigh.communityScore! - ratedLow.communityScore!;
    expect(Math.abs(observedDelta - expectedDelta)).toBeLessThanOrEqual(0.02);

    const afterRateOverview = await mockApi.getAnimeEpisodes(FRIEREN_ID, 0, 25);
    expect(afterRateOverview.heatmap[0].userScore).toBe(10);
    expect(afterRateOverview.heatmap[0].communityScore).toBe(ratedHigh.communityScore);
    expect(afterRateOverview.page.content[0].userScore).toBe(10);
    expect(afterRateOverview.page.content[0].communityScore).toBe(ratedHigh.communityScore);
    expect(afterRateOverview.summary.ratedEpisodesCount).toBe(beforeOverview.summary.ratedEpisodesCount);

    // Delete vote restores original Bayesian communityScore and clears userScore
    const deleted = await mockApi.deleteAnimeEpisodeRating(FRIEREN_ID, 1);
    expect(deleted.userScore).toBeNull();
    expect(deleted.voteCount).toBe(originalVotes);
    expect(deleted.communityScore).toBe(originalScore);

    const afterDeleteOverview = await mockApi.getAnimeEpisodes(FRIEREN_ID, 0, 25);
    expect(afterDeleteOverview.heatmap[0].userScore).toBeNull();
    expect(afterDeleteOverview.heatmap[0].communityScore).toBe(originalScore);

    // NOT_YET_AIRED anime has empty episodes and rejects rating with 422 EPISODE_NOT_YET_AIRED
    const upcomingOverview = await mockApi.getAnimeEpisodes(FRIEREN_S2_ID, 0, 25);
    expect(upcomingOverview.summary.knownEpisodesCount).toBe(0);
    expect(upcomingOverview.heatmap).toEqual([]);
    expect(upcomingOverview.page.content).toEqual([]);

    await expect(mockApi.rateAnimeEpisode(FRIEREN_S2_ID, 1, 9)).rejects.toMatchObject({
      status: 422,
      errorCode: 'EPISODE_NOT_YET_AIRED',
    });
  });

  it('manages favorite animes showcase: ordered 1..5, rejects >5 and duplicates (RN-046, ADR-013)', async () => {
    const initial = await mockApi.getMyFavoriteAnimes();
    const initialIds = initial.items.map((item) => item.id);

    try {
      const fiveOrderedIds = [
        DANDADAN_ID,
        STEINS_GATE_ID,
        FRIEREN_ID,
        EDGERUNNERS_ID,
        ERGO_PROXY_ID,
      ];
      const updated = await mockApi.updateMyFavoriteAnimes(fiveOrderedIds);
      expect(updated.items.map((item) => item.id)).toEqual(fiveOrderedIds);

      const fetched = await mockApi.getMyFavoriteAnimes();
      expect(fetched.items.map((item) => item.id)).toEqual(fiveOrderedIds);

      await expect(
        mockApi.updateMyFavoriteAnimes([...fiveOrderedIds, KIMETSU_ID]),
      ).rejects.toMatchObject({
        status: 422,
        errorCode: 'FAVORITES_LIMIT_EXCEEDED',
      });

      await expect(
        mockApi.updateMyFavoriteAnimes([FRIEREN_ID, FRIEREN_ID]),
      ).rejects.toMatchObject({
        status: 422,
        errorCode: 'DUPLICATE_FAVORITE_ANIME',
      });
    } finally {
      await mockApi.updateMyFavoriteAnimes(initialIds);
    }
  });

  it('returns enriched public profile stats/favorites/compatibility, hides PRIVATE content (RN-024..025), and exports favorites + episodeRatings', async () => {
    // Public friend profile (Ren01)
    const ren = await mockApi.getUserProfile('Ren01');
    expect(ren.canViewContent).toBe(true);
    expect(ren.stats.totalMinutesWatched).toBeGreaterThan(0);
    expect(ren.stats.scoreDistribution).toHaveLength(10);
    expect(ren.stats.topGenres?.length).toBeGreaterThan(0);
    expect(ren.favorites?.length).toBeGreaterThan(0);
    expect(ren.recentActivity?.length).toBeGreaterThan(0);
    for (const activity of ren.recentActivity ?? []) {
      expect('notes' in activity).toBe(false);
    }
    expect(ren.socialContext?.relationship).toBe('FRIENDS');
    expect(typeof ren.socialContext?.compatibilityPercent).toBe('number');
    expect(ren.socialContext?.compatibilityPercent).toBeGreaterThanOrEqual(0);
    expect(ren.socialContext?.compatibilityPercent).toBeLessThanOrEqual(100);

    // Private profile (Hana02) -> RN-024 total concealment
    const hana = await mockApi.getUserProfile('Hana02');
    expect(hana.listVisibility).toBe('PRIVATE');
    expect(hana.canViewContent).toBe(false);
    expect(hana.stats.totalEntries).toBe(0);
    expect(hana.stats.totalMinutesWatched).toBe(0);
    expect(hana.stats.scoreDistribution).toEqual([]);
    expect(hana.stats.topGenres).toEqual([]);
    expect(hana.favorites).toEqual([]);
    expect(hana.recentActivity).toEqual([]);
    expect(hana.socialContext?.compatibilityPercent).toBeNull();
    expect(hana.socialContext?.sharedAnimesCount).toBe(0);

    // GDPR export includes favorites and episodeRatings
    await mockApi.rateAnimeEpisode(DANDADAN_ID, 2, 9);
    try {
      const exported = await mockApi.exportUserData();
      expect(exported.favorites?.length).toBeGreaterThan(0);
      expect(exported.favorites?.[0].displayOrder).toBe(1);
      expect(exported.favorites?.[0].externalIds).toBeDefined();

      const ratedExport = exported.episodeRatings?.find(
        (rating) => rating.animeId === DANDADAN_ID && rating.episodeNumber === 2,
      );
      expect(ratedExport).toBeDefined();
      expect(ratedExport?.score).toBe(9);
      expect(ratedExport?.canonicalTitle).toBe('Dandadan');
      expect(ratedExport?.updatedAt).toBeTruthy();
    } finally {
      await mockApi.deleteAnimeEpisodeRating(DANDADAN_ID, 2);
    }
  });

  it('exposes socialContext transitions (SELF, FRIENDS, PENDING_INCOMING, NONE <-> PENDING_OUTGOING) and full analytics breakdowns (RN-024, RN-047)', async () => {
    // Own profile (Sakura01) -> SELF + full analytics breakdowns
    const selfProfile = await mockApi.getUserProfile('Sakura01');
    expect(selfProfile.canViewContent).toBe(true);
    expect(selfProfile.socialContext?.relationship).toBe('SELF');
    expect(selfProfile.stats.topStudios?.length).toBeGreaterThan(0);
    expect(selfProfile.stats.formatBreakdown?.length).toBeGreaterThan(0);
    expect(selfProfile.stats.releaseYearBreakdown?.length).toBeGreaterThan(0);
    expect(selfProfile.stats.completionRatePercent).toBeGreaterThan(0);

    // Incoming request from Kaito99 (FRIENDS_ONLY -> hidden until accepted)
    const kaito = await mockApi.getUserProfile('Kaito99');
    expect(kaito.canViewContent).toBe(false);
    expect(kaito.socialContext?.relationship).toBe('PENDING_INCOMING');
    expect(kaito.socialContext?.friendshipId).toBeTruthy();
    expect(kaito.socialContext?.compatibilityPercent).toBeNull();

    // Hana02: NONE -> sendFriendRequest -> PENDING_OUTGOING (still PRIVATE so content hidden) -> cancel -> NONE
    const hanaBefore = await mockApi.getUserProfile('Hana02');
    expect(hanaBefore.socialContext?.relationship).toBe('NONE');
    expect(hanaBefore.socialContext?.friendshipId).toBeNull();

    const sent = await mockApi.sendFriendRequest('Hana02');
    try {
      const hanaPending = await mockApi.getUserProfile('Hana02');
      expect(hanaPending.canViewContent).toBe(false);
      expect(hanaPending.socialContext?.relationship).toBe('PENDING_OUTGOING');
      expect(hanaPending.socialContext?.friendshipId).toBe(sent.id);
      expect(hanaPending.socialContext?.compatibilityPercent).toBeNull();
    } finally {
      await mockApi.dissolveFriendship(sent.id);
    }

    const hanaAfter = await mockApi.getUserProfile('Hana02');
    expect(hanaAfter.socialContext?.relationship).toBe('NONE');
    expect(hanaAfter.socialContext?.friendshipId).toBeNull();
  });
});
