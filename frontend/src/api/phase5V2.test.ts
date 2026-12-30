import { describe, expect, it } from 'vitest';
import { api } from './client';
import { mockApi, redeemMockDiscordLinkToken, setMockOnlyDiscordIdentity } from './mockApi';

interface MalXmlEntryInput {
  malId: string;
  title: string;
  seriesType?: string;
  episodes?: number;
  status: string;
  watched?: number;
  score?: number;
  timesWatched?: number;
  comments?: string;
}

function cdata(value: string): string {
  return `<![CDATA[${value}]]>`;
}

function buildMalXml(entries: MalXmlEntryInput[]): string {
  const animeXml = entries
    .map(
      (entry) => `  <anime>
    <series_animedb_id>${entry.malId}</series_animedb_id>
    <series_title>${cdata(entry.title)}</series_title>
    <series_type>${entry.seriesType ?? 'TV'}</series_type>
    <series_episodes>${entry.episodes ?? 0}</series_episodes>
    <my_watched_episodes>${entry.watched ?? 0}</my_watched_episodes>
    <my_score>${entry.score ?? 0}</my_score>
    <my_status>${entry.status}</my_status>
    <my_times_watched>${entry.timesWatched ?? 0}</my_times_watched>
    <my_comments>${cdata(entry.comments ?? '')}</my_comments>
    <update_on_import>1</update_on_import>
  </anime>`,
    )
    .join('\n');
  return `<?xml version="1.0" encoding="UTF-8"?>\n<myanimelist>\n${animeXml}\n</myanimelist>\n`;
}

async function gzipText(text: string): Promise<Uint8Array> {
  const stream = new Blob([text]).stream().pipeThrough(new CompressionStream('gzip'));
  return new Uint8Array(await new Response(stream).arrayBuffer());
}

describe('Phase 5 V2.0 — Discord link & MAL import/export (T-036)', () => {
  it('exposes the five Phase 5 methods on both api and mockApi', () => {
    expect(typeof api.getDiscordLinkStatus).toBe('function');
    expect(typeof api.generateDiscordLinkToken).toBe('function');
    expect(typeof api.unlinkDiscordAccount).toBe('function');
    expect(typeof api.importMalAnimeList).toBe('function');
    expect(typeof api.exportMyAnimeList).toBe('function');

    expect(typeof mockApi.getDiscordLinkStatus).toBe('function');
    expect(typeof mockApi.generateDiscordLinkToken).toBe('function');
    expect(typeof mockApi.unlinkDiscordAccount).toBe('function');
    expect(typeof mockApi.importMalAnimeList).toBe('function');
    expect(typeof mockApi.exportMyAnimeList).toBe('function');
  });

  it('completes the Discord link lifecycle: token invalidation, redemption, last-identity guard and unlink (F-BOT-001, ADR-010)', async () => {
    const initial = await mockApi.getDiscordLinkStatus();
    expect(initial.linked).toBe(false);
    expect(initial.discordUserId ?? null).toBeNull();

    const first = await mockApi.generateDiscordLinkToken();
    expect(first.code).toMatch(/^AMN-[A-Z0-9]{6}$/);
    expect(first.ttlSeconds).toBe(600);
    expect(new Date(first.expiresAt).getTime()).toBeGreaterThan(Date.now());

    const second = await mockApi.generateDiscordLinkToken();
    expect(second.code).toMatch(/^AMN-[A-Z0-9]{6}$/);
    expect(second.code).not.toBe(first.code);

    const snowflake = '123456789012345678';
    await expect(redeemMockDiscordLinkToken(first.code, snowflake)).rejects.toMatchObject({
      status: 422,
      errorCode: 'INVALID_OR_EXPIRED_LINK_CODE',
    });

    const redeemed = await redeemMockDiscordLinkToken(second.code, snowflake);
    expect(redeemed.discordUserId).toBe(snowflake);
    expect(redeemed.linkedAt).toBeTruthy();

    const linked = await mockApi.getDiscordLinkStatus();
    expect(linked.linked).toBe(true);
    expect(linked.discordUserId).toBe(snowflake);
    expect(linked.linkedAt).toBeTruthy();

    // Single-use code cannot be redeemed twice
    await expect(redeemMockDiscordLinkToken(second.code, snowflake)).rejects.toMatchObject({
      errorCode: 'INVALID_OR_EXPIRED_LINK_CODE',
    });

    // Discord as the only sign-in method is refused (422)
    setMockOnlyDiscordIdentity(true);
    await expect(mockApi.unlinkDiscordAccount()).rejects.toMatchObject({
      status: 422,
      errorCode: 'CANNOT_UNLINK_LAST_IDENTITY',
    });
    expect((await mockApi.getDiscordLinkStatus()).linked).toBe(true);

    // With another identity present, unlink succeeds
    setMockOnlyDiscordIdentity(false);
    await mockApi.unlinkDiscordAccount();
    const unlinked = await mockApi.getDiscordLinkStatus();
    expect(unlinked.linked).toBe(false);
    expect(unlinked.discordUserId ?? null).toBeNull();

    // Unlinking without an active link yields 404
    await expect(mockApi.unlinkDiscordAccount()).rejects.toMatchObject({
      status: 404,
      errorCode: 'DISCORD_LINK_NOT_FOUND',
    });
  });

  it('imports MAL XML with SKIP keeping existing entries intact (F-IMP-001, RN-001)', async () => {
    const xml = buildMalXml([
      {
        malId: '52991',
        title: 'Sousou no Frieren',
        seriesType: 'TV',
        episodes: 28,
        status: 'Completed',
        watched: 28,
        score: 9,
        comments: 'No debería sobrescribirse',
      },
    ]);

    const report = await mockApi.importMalAnimeList(
      new File([xml], 'mal.xml', { type: 'application/xml' }),
      'SKIP',
    );

    expect(report.totalProcessed).toBe(1);
    expect(report.imported).toBe(0);
    expect(report.updated).toBe(0);
    expect(report.skippedExisting).toBe(1);
    expect(report.errors).toEqual([]);

    const list = await mockApi.getMyList();
    const frieren = list.content.find((entry) => entry.anime.canonicalTitle === 'Sousou no Frieren');
    expect(frieren).toBeTruthy();
    expect(frieren?.score).toBe(10);
    expect(frieren?.notes).toContain('banda sonora');
  });

  it('imports MAL XML with OVERWRITE: score 0 -> null, RN-040 auto-adjustment and UNLINKED stub fallback (ADR-011)', async () => {
    const xml = buildMalXml([
      {
        malId: '52991',
        title: 'Sousou no Frieren',
        seriesType: 'TV',
        episodes: 28,
        status: 'Completed',
        watched: 28,
        score: 0,
        timesWatched: 1,
        comments: 'Frieren importada desde MAL',
      },
      {
        malId: '21',
        title: 'One Piece',
        seriesType: 'TV',
        episodes: 0,
        status: 'Completed',
        watched: 1100,
        score: 8,
        timesWatched: 2,
        comments: 'One Piece en emisión',
      },
      {
        malId: '999001',
        title: 'Lost Legacy',
        seriesType: 'TV',
        episodes: 12,
        status: 'On-Hold',
        watched: 5,
        score: 7,
        comments: '',
      },
    ]);

    const report = await mockApi.importMalAnimeList(
      new File([xml], 'mal-overwrite.xml', { type: 'application/xml' }),
      'OVERWRITE',
    );

    expect(report.totalProcessed).toBe(3);
    expect(report.updated).toBe(2);
    expect(report.imported).toBe(1);
    expect(report.skippedExisting).toBe(0);
    expect(report.unlinkedStubsCreated).toBe(1);
    expect(report.errors).toEqual([]);
    expect(report.adjustedByDomainRules).toBe(1);

    const rn040 = report.adjustments.filter((adjustment) => adjustment.ruleCode === 'RN-040');
    expect(rn040).toHaveLength(1);
    expect(rn040[0].malId).toBe('21');
    expect(rn040[0].title).toBe('One Piece');

    const list = await mockApi.getMyList();

    const frieren = list.content.find((entry) => entry.anime.canonicalTitle === 'Sousou no Frieren');
    expect(frieren?.score).toBeNull();
    expect(frieren?.status).toBe('COMPLETED');
    expect(frieren?.episodesWatched).toBe(28);
    expect(frieren?.rewatchCount).toBe(1);
    expect(frieren?.notes).toBe('Frieren importada desde MAL');

    const onePiece = list.content.find((entry) => entry.anime.canonicalTitle === 'One Piece');
    expect(onePiece?.status).toBe('WATCHING');
    expect(onePiece?.episodesWatched).toBe(1100);
    expect(onePiece?.score).toBe(8);
    expect(onePiece?.rewatchCount).toBe(0);

    const stub = list.content.find((entry) => entry.anime.canonicalTitle === 'Lost Legacy');
    expect(stub).toBeTruthy();
    expect(stub?.status).toBe('ON_HOLD');
    expect(stub?.episodesWatched).toBe(5);
    expect(stub?.score).toBe(7);
    expect(stub?.notes).toBeNull();

    const stubDetail = await mockApi.getAnimeById(stub!.anime.id);
    expect(stubDetail.canonicalTitle).toBe('Lost Legacy');
    expect(stubDetail.externalIds.malId).toBe('999001');

    const gdprExport = await mockApi.exportUserData();
    const exportedStub = gdprExport.list.find((item) => item.canonicalTitle === 'Lost Legacy');
    expect(exportedStub?.externalIds.malId).toBe('999001');
  });

  it('decompresses .xml.gz, rejects XXE payloads and enforces the 2500 entry limit (ADR-011)', async () => {
    const xml = buildMalXml([
      {
        malId: '40456',
        title: 'Kimetsu no Yaiba: Mugen Ressha-hen',
        seriesType: 'Movie',
        episodes: 1,
        status: 'Completed',
        watched: 1,
        score: 9,
        comments: 'Película importada desde GZIP',
      },
    ]);
    const gz = await gzipText(xml);
    const report = await mockApi.importMalAnimeList(
      new File([gz], 'animelist.xml.gz', { type: 'application/gzip' }),
      'SKIP',
    );

    expect(report.errors).toEqual([]);
    expect(report.totalProcessed).toBe(1);
    expect(report.imported).toBe(1);

    const list = await mockApi.getMyList();
    const movie = list.content.find((entry) => entry.anime.canonicalTitle === 'Kimetsu no Yaiba: Mugen Ressha-hen');
    expect(movie?.status).toBe('COMPLETED');
    expect(movie?.episodesWatched).toBe(1);
    expect(movie?.score).toBe(9);
    expect(movie?.notes).toBe('Película importada desde GZIP');

    const xxeXml = `<?xml version="1.0"?>
<!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
<myanimelist><anime><series_animedb_id>1</series_animedb_id><series_title>&xxe;</series_title></anime></myanimelist>`;
    await expect(
      mockApi.importMalAnimeList(new File([xxeXml], 'evil.xml', { type: 'application/xml' })),
    ).rejects.toMatchObject({ status: 400, errorCode: 'INVALID_IMPORT_FORMAT' });

    const tooMany = Array.from({ length: 2501 }, (_, index) => ({
      malId: String(index + 1),
      title: `Anime ${index + 1}`,
      status: 'Watching',
    }));
    await expect(
      mockApi.importMalAnimeList(
        new File([JSON.stringify(tooMany)], 'huge.json', { type: 'application/json' }),
      ),
    ).rejects.toMatchObject({ status: 422, errorCode: 'IMPORT_LIMIT_EXCEEDED' });
  });

  it('exports mal-xml and mal-json and re-imports both with a clean round-trip (F-IMP-002)', async () => {
    const xmlFile = await mockApi.exportMyAnimeList('mal-xml');
    expect(xmlFile.filename).toBe('amane-animelist.xml');
    expect(xmlFile.contentType).toBe('application/xml');
    expect(xmlFile.content).toContain('<myanimelist>');
    expect(xmlFile.content).toContain('<myinfo>');
    expect(xmlFile.content).toContain('<series_title><![CDATA[Sousou no Frieren]]></series_title>');
    expect(xmlFile.content).toContain('<my_score>0</my_score>');

    const jsonFile = await mockApi.exportMyAnimeList('mal-json');
    expect(jsonFile.filename).toBe('amane-animelist.json');
    expect(jsonFile.contentType).toBe('application/json');
    const payload = JSON.parse(jsonFile.content) as {
      exportedAt: string;
      username: string;
      totalEntries: number;
      items: Array<{
        canonicalTitle: string;
        externalIds: { anilistId: string | null; malId: string | null };
        score: number | null;
        status: string;
      }>;
    };
    expect(payload.exportedAt).toBeTruthy();
    expect(payload.username).toBe('Sakura01');
    expect(payload.totalEntries).toBe(payload.items.length);
    expect(payload.totalEntries).toBeGreaterThanOrEqual(6);
    const frierenItem = payload.items.find((item) => item.canonicalTitle === 'Sousou no Frieren');
    expect(frierenItem?.externalIds.malId).toBe('52991');
    expect(frierenItem?.status).toBe('COMPLETED');
    expect(frierenItem?.score).toBeNull();

    const xmlRoundTrip = await mockApi.importMalAnimeList(
      new File([xmlFile.content], xmlFile.filename, { type: xmlFile.contentType }),
      'OVERWRITE',
    );
    expect(xmlRoundTrip.errors).toEqual([]);
    expect(xmlRoundTrip.totalProcessed).toBe(payload.totalEntries);
    expect(xmlRoundTrip.imported).toBe(0);
    expect(xmlRoundTrip.updated).toBe(payload.totalEntries);
    expect(xmlRoundTrip.skippedExisting).toBe(0);
    expect(xmlRoundTrip.unlinkedStubsCreated).toBe(0);

    const jsonRoundTrip = await mockApi.importMalAnimeList(
      new File([jsonFile.content], jsonFile.filename, { type: jsonFile.contentType }),
      'OVERWRITE',
    );
    expect(jsonRoundTrip.errors).toEqual([]);
    expect(jsonRoundTrip.totalProcessed).toBe(payload.totalEntries);
    expect(jsonRoundTrip.imported).toBe(0);
    expect(jsonRoundTrip.updated).toBe(payload.totalEntries);
    expect(jsonRoundTrip.skippedExisting).toBe(0);
  });
});
