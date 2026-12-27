import { describe, expect, it } from 'vitest';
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
});
