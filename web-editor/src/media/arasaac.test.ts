import { unzipSync } from 'fflate';
import { describe, expect, it, vi } from 'vitest';
import { decodeObzOrObf, encodeObz } from '../codec/obzCodec';
import { createNewBoardset } from '../state/boardFactory';
import { INITIAL_WORKSPACE_STATE, workspaceReducer } from '../state/workspaceReducer';
import {
  ARASAAC_APPEARANCE_STORAGE_KEY,
  ARASAAC_MAX_EMBED_DIMENSION_PX,
  ArasaacError,
  buildArasaacImageUrl,
  buildArasaacSearchUrl,
  downloadAndEncodeArasaacPictogram,
  normalizeArasaacLocale,
  parseArasaacSearchResponse,
  readArasaacAppearancePrefs,
  saveArasaacAppearancePrefs,
  searchArasaacPictograms,
} from './arasaac';
import { buildPhotoArchiveMetadata, calculateDownscaledSquareSize } from './imagePipeline';

describe('arasaac opt-in symbol search', () => {
  it('encodes Greek and multi-word queries and normalizes locales with safe fallback', () => {
    expect(normalizeArasaacLocale('el')).toBe('el');
    expect(normalizeArasaacLocale('el-GR')).toBe('el');
    expect(normalizeArasaacLocale('en')).toBe('en');
    expect(normalizeArasaacLocale('en-US')).toBe('en');
    expect(normalizeArasaacLocale('fr')).toBe('en');
    expect(normalizeArasaacLocale(undefined)).toBe('en');

    expect(buildArasaacSearchUrl('  νερό  ', 'el')).toBe(
      'https://api.arasaac.org/v1/pictograms/el/search/%CE%BD%CE%B5%CF%81%CF%8C',
    );
    expect(buildArasaacSearchUrl('ice cream', 'en')).toBe(
      'https://api.arasaac.org/v1/pictograms/en/search/ice%20cream',
    );
    expect(buildArasaacImageUrl(2248, 300)).toBe(
      'https://static.arasaac.org/pictograms/2248/2248_300.png',
    );
    expect(buildArasaacImageUrl(2248, 500)).toBe(
      'https://static.arasaac.org/pictograms/2248/2248_500.png',
    );
  });

  it('parses ARASAAC responses, trims keywords, deduplicates IDs, and enforces limit', () => {
    const parsed = parseArasaacSearchResponse(
      [
        { _id: 2248, keywords: [{ keyword: ' νερό ' }] },
        { _id: 2248, keywords: [{ keyword: 'duplicate' }] },
        { _id: 32464, keywords: [] },
        { _id: -5, keywords: [{ keyword: 'bad' }] },
        { _id: 6889, keywords: [{ keyword: 'water' }] },
      ],
      2,
    );

    expect(parsed).toEqual([
      {
        id: 2248,
        label: 'νερό',
        previewUrl: 'https://static.arasaac.org/pictograms/2248/2248_300.png',
        downloadUrl: 'https://static.arasaac.org/pictograms/2248/2248_500.png',
      },
      {
        id: 32464,
        label: '#32464',
        previewUrl: 'https://static.arasaac.org/pictograms/32464/32464_300.png',
        downloadUrl: 'https://static.arasaac.org/pictograms/32464/32464_500.png',
      },
    ]);

    expect(() => parseArasaacSearchResponse({ notAnArray: true })).toThrow(ArasaacError);
  });

  it('makes zero network calls for blank queries and treats ARASAAC 404 as empty results', async () => {
    const fetchSpy = vi.fn<typeof fetch>();
    const blank = await searchArasaacPictograms('   ', 'el', { fetchImpl: fetchSpy });
    expect(blank).toEqual([]);
    expect(fetchSpy).not.toHaveBeenCalled();

    fetchSpy.mockResolvedValueOnce(
      new Response('[]', { status: 404, headers: { 'Content-Type': 'application/json' } }),
    );
    const noHits = await searchArasaacPictograms('zzzznone', 'el', { fetchImpl: fetchSpy });
    expect(noHits).toEqual([]);
    expect(fetchSpy).toHaveBeenCalledOnce();
    const [, init] = fetchSpy.mock.calls[0]!;
    expect(init?.credentials).toBe('omit');
    expect(init?.referrerPolicy).toBe('no-referrer');
  });

  it('returns typed ArasaacError on offline network failure, HTTP 500, and AbortError', async () => {
    const offlineFetch = vi.fn<typeof fetch>().mockRejectedValueOnce(new TypeError('Failed to fetch'));
    await expect(
      searchArasaacPictograms('νερό', 'el', { fetchImpl: offlineFetch }),
    ).rejects.toMatchObject({
      name: 'ArasaacError',
      code: 'NETWORK',
    });

    const serverErrFetch = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(new Response('Server Error', { status: 503 }));
    await expect(
      searchArasaacPictograms('water', 'en', { fetchImpl: serverErrFetch }),
    ).rejects.toMatchObject({
      name: 'ArasaacError',
      code: 'HTTP',
      status: 503,
    });

    const abortErr = new DOMException('Aborted', 'AbortError');
    const abortedFetch = vi.fn<typeof fetch>().mockRejectedValueOnce(abortErr);
    await expect(
      searchArasaacPictograms('water', 'en', { fetchImpl: abortedFetch }),
    ).rejects.toMatchObject({
      name: 'ArasaacError',
      code: 'ABORTED',
    });
  });

  it('embeds mocked ARASAAC Blob via imagePipeline, clears old sym_* override, supports Undo, and survives .obz round-trip', async () => {
    // 1x1 valid PNG bytes
    const pngBytes = new Uint8Array([
      0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52,
    ]);
    const mockFetch = vi.fn<typeof fetch>().mockResolvedValueOnce(
      new Response(pngBytes, { status: 200, headers: { 'Content-Type': 'image/png' } }),
    );

    const encoded = await downloadAndEncodeArasaacPictogram(2248, {
      fetchImpl: mockFetch,
      encodeBlob: async (blob, maxDim) => {
        expect(maxDim).toBe(ARASAAC_MAX_EMBED_DIMENSION_PX);
        const raw = new Uint8Array(await blob.arrayBuffer());
        const outSize = calculateDownscaledSquareSize(500, maxDim);
        const { path, contentType } = await buildPhotoArchiveMetadata(raw, blob.type || 'image/png');
        return { path, contentType, bytes: raw, width: outSize, height: outSize };
      },
    });

    expect(encoded.path).toMatch(/^images\/photo_[0-9a-f]{16}\.png$/);
    expect(encoded.width).toBe(500);
    expect(encoded.height).toBe(500);
    expect(encoded.imageSource).toBe('arasaac');
    expect(encoded.arasaacId).toBe(2248);

    // Start from Greek starter boardset where `νερό` has virtual `drawable/sym_water` + `ext_hermestalk_icon_key`
    const starterDoc = createNewBoardset({
      title: 'Δοκιμή',
      locale: 'el',
      rows: 3,
      columns: 4,
      includePinnedCore: true,
      includeSampleTiles: true,
    });
    const home = starterDoc.boardsById[starterDoc.rootBoardId]!;
    const waterBtnBefore = home.buttons!.find((b) => b.label === 'νερό')!;
    expect(waterBtnBefore.ext_hermestalk_icon_key).toBe('sym_water');

    let state = workspaceReducer(INITIAL_WORKSPACE_STATE, {
      type: 'LOAD_DOCUMENT',
      doc: starterDoc,
    });

    state = workspaceReducer(state, {
      type: 'ASSIGN_TILE_IMAGE',
      boardId: home.id,
      buttonId: waterBtnBefore.id,
      image: encoded,
    });

    const updatedHome = state.doc!.boardsById[home.id]!;
    const updatedWater = updatedHome.buttons!.find((b) => b.id === waterBtnBefore.id)!;
    const assignedImage = updatedHome.images!.find((img) => img.id === updatedWater.image_id)!;
    expect(updatedWater.ext_hermestalk_icon_key).toBeNull();
    expect(updatedWater.ext_hermestalk_symbol_pack).toBeNull();
    expect(updatedWater.ext_hermestalk_symbol_id).toBeNull();
    expect(assignedImage.ext_hermestalk_image_source).toBe('arasaac');
    expect(assignedImage.ext_hermestalk_arasaac_id).toBe(2248);
    expect(state.doc!.binaryEntries[encoded.path]).toEqual(pngBytes);

    // Export and re-decode `.obz` — provenance keys survive round-trip verbatim
    const outZip = encodeObz(state.doc!);
    const rawZip = unzipSync(outZip);
    expect(rawZip[encoded.path]).toBeDefined();
    expect(rawZip['drawable/sym_water']).toBeUndefined();

    const redecoded = decodeObzOrObf(outZip, 'arasaac-roundtrip.obz');
    const redecodedHome = redecoded.boardsById[redecoded.rootBoardId]!;
    const redecodedWater = redecodedHome.buttons!.find((b) => b.id === waterBtnBefore.id)!;
    const redecodedImage = redecodedHome.images!.find((img) => img.id === redecodedWater.image_id)!;
    expect(redecodedWater.ext_hermestalk_icon_key).toBeNull();
    expect(redecodedImage.ext_hermestalk_image_source).toBe('arasaac');
    expect(redecodedImage.ext_hermestalk_arasaac_id).toBe(2248);
    expect(Array.from(redecoded.binaryEntries[encoded.path]!)).toEqual(Array.from(pngBytes));

    // Replacing with a local photo drops ARASAAC provenance cleanly
    const localPhotoBytes = new Uint8Array([0x52, 0x49, 0x46, 0x46, 0x01, 0x02, 0x03, 0x04]);
    const replacedState = workspaceReducer(state, {
      type: 'ASSIGN_TILE_IMAGE',
      boardId: home.id,
      buttonId: waterBtnBefore.id,
      image: {
        path: 'images/photo_1122334455667788.webp',
        contentType: 'image/webp',
        bytes: localPhotoBytes,
        width: 512,
        height: 512,
      },
    });
    const replacedHome = replacedState.doc!.boardsById[home.id]!;
    const replacedWater = replacedHome.buttons!.find((b) => b.id === waterBtnBefore.id)!;
    const replacedImage = replacedHome.images!.find((img) => img.id === replacedWater.image_id)!;
    expect(replacedImage.ext_hermestalk_image_source).toBeUndefined();
    expect(replacedImage.ext_hermestalk_arasaac_id).toBeUndefined();
    expect(
      replacedHome.images!.some((img) => img.ext_hermestalk_image_source === 'arasaac'),
    ).toBe(false);
    expect(replacedState.doc!.binaryEntries[encoded.path]).toBeUndefined();

    // Single Undo step restores the previous virtual sym_water state
    const undone = workspaceReducer(state, { type: 'UNDO' });
    const restoredWater = undone.doc!.boardsById[home.id]!.buttons!.find(
      (b) => b.id === waterBtnBefore.id,
    )!;
    expect(restoredWater.ext_hermestalk_icon_key).toBe('sym_water');
    expect(undone.doc!.binaryEntries[encoded.path]).toBeUndefined();
  });

  it('builds verified skin/hair API URLs, omits defaults, respects capabilities, and persists preferences', () => {
    // Default (no skin/hair) uses fast static CDN URL without query params
    expect(buildArasaacImageUrl(27509, 300, { skin: null, hair: null })).toBe(
      'https://static.arasaac.org/pictograms/27509/27509_300.png',
    );
    expect(buildArasaacImageUrl(27509, 500)).toBe(
      'https://static.arasaac.org/pictograms/27509/27509_500.png',
    );

    // Exact verified OpenAPI spelling (`assian`, `darkBrown`, `resolution=500`, `download=false`)
    expect(buildArasaacImageUrl(27509, 300, { skin: 'assian', hair: 'darkBrown' })).toBe(
      'https://api.arasaac.org/v1/pictograms/27509?resolution=500&download=false&skin=assian&hair=darkBrown',
    );

    // Skin-only / hair-only
    expect(buildArasaacImageUrl(27509, 500, { skin: 'black', hair: null })).toBe(
      'https://api.arasaac.org/v1/pictograms/27509?resolution=500&download=false&skin=black',
    );
    expect(buildArasaacImageUrl(27509, 500, { skin: null, hair: 'darkGray' })).toBe(
      'https://api.arasaac.org/v1/pictograms/27509?resolution=500&download=false&hair=darkGray',
    );

    // Non-person pictogram (`supportsSkin: false, supportsHair: false`) keeps static URL
    expect(
      buildArasaacImageUrl(
        32464,
        300,
        { skin: 'mulatto', hair: 'red' },
        { supportsSkin: false, supportsHair: false },
      ),
    ).toBe('https://static.arasaac.org/pictograms/32464/32464_300.png');

    // Parse preserves supportsSkin / supportsHair flags from API payload
    const parsed = parseArasaacSearchResponse(
      [
        { _id: 27509, keywords: [{ keyword: 'girl' }], skin: true, hair: true },
        { _id: 32464, keywords: [{ keyword: 'water' }], skin: false, hair: false },
      ],
      6,
      { skin: 'aztec', hair: 'blonde' },
    );
    expect(parsed[0]!.previewUrl).toBe(
      'https://api.arasaac.org/v1/pictograms/27509?resolution=500&download=false&skin=aztec&hair=blonde',
    );
    expect(parsed[1]!.previewUrl).toBe(
      'https://static.arasaac.org/pictograms/32464/32464_300.png',
    );

    // Persistence round-trip with mock Storage
    const data = new Map<string, string>();
    const mockStorage = {
      getItem: (key: string) => data.get(key) ?? null,
      setItem: (key: string, value: string) => {
        data.set(key, value);
      },
      removeItem: (key: string) => {
        data.delete(key);
      },
    };
    expect(readArasaacAppearancePrefs(mockStorage)).toEqual({ skin: null, hair: null });
    saveArasaacAppearancePrefs({ skin: 'assian', hair: 'darkBrown' }, mockStorage);
    expect(data.get(ARASAAC_APPEARANCE_STORAGE_KEY)).toBe('{"skin":"assian","hair":"darkBrown"}');
    expect(readArasaacAppearancePrefs(mockStorage)).toEqual({
      skin: 'assian',
      hair: 'darkBrown',
    });

    // Rejects invalid enum values safely
    data.set(ARASAAC_APPEARANCE_STORAGE_KEY, '{"skin":"asian","hair":"neon"}');
    expect(readArasaacAppearancePrefs(mockStorage)).toEqual({ skin: null, hair: null });

    // Reset clears storage key
    saveArasaacAppearancePrefs({ skin: null, hair: null }, mockStorage);
    expect(data.has(ARASAAC_APPEARANCE_STORAGE_KEY)).toBe(false);
  });
});
