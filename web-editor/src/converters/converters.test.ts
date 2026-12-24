import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { gzipSync, strToU8, zipSync } from 'fflate';
import { describe, expect, it } from 'vitest';
import { decodeObzOrObf, encodeObz, inspectObzDocument } from '../codec/obzCodec';
import { ObzSecurityError } from '../codec/zipGuard';
import { convertExternalAacFile } from './aacConverter';
import {
  formatConversionReportJson,
  formatConversionReportText,
  normalizeExternalHexColor,
} from './converterHelpers';
import { detectBoardFileRoute, isAcceptedBoardFileName } from './formatRouter';
import {
  enrichSnapTreeFromSqlite,
  enrichTouchChatTreeFromSqlite,
  isGzipMagic,
  safeGunzip,
  type SqlJsStaticLike,
} from './sqliteEnricher';
import { normalizeAacTreeToObz, type AacTreeLike } from './treeNormalizer';

// Valid 1x1 transparent PNG
const TINY_PNG = new Uint8Array([
  0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d,
  0x49, 0x48, 0x44, 0x52, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
  0x08, 0x06, 0x00, 0x00, 0x00, 0x1f, 0x15, 0xc4, 0x89, 0x00, 0x00, 0x00,
  0x0a, 0x49, 0x44, 0x41, 0x54, 0x78, 0x9c, 0x63, 0x00, 0x01, 0x00, 0x00,
  0x05, 0x00, 0x01, 0x0d, 0x0a, 0x2d, 0xb4, 0x00, 0x00, 0x00, 0x00, 0x49,
  0x45, 0x4e, 0x44, 0xae, 0x42, 0x60, 0x82,
]);

function buildSyntheticGreekGridsetZip(): Uint8Array {
  const settingsXml = `<?xml version="1.0" encoding="utf-8"?>
<GridSetSettings>
  <StartGrid>Αρχική</StartGrid>
  <Language>el-GR</Language>
</GridSetSettings>`;

  const stylesXml = `<?xml version="1.0" encoding="utf-8"?>
<StyleData>
  <Styles>
    <Style Key="VerbStyle">
      <BackColour>#F48FB1FF</BackColour>
      <BorderColour>#C2185BFF</BorderColour>
    </Style>
  </Styles>
</StyleData>`;

  const homeXml = `<?xml version="1.0" encoding="utf-8"?>
<Grid>
  <GridGuid>11111111-1111-1111-1111-111111111111</GridGuid>
  <ColumnDefinitions><ColumnDefinition /><ColumnDefinition /><ColumnDefinition /></ColumnDefinitions>
  <RowDefinitions><RowDefinition /><RowDefinition /></RowDefinitions>
  <Cells>
    <Cell X="0" Y="0">
      <Content>
        <Style><BasedOnStyle>VerbStyle</BasedOnStyle></Style>
        <CaptionAndImage><Caption>θέλω</Caption></CaptionAndImage>
        <Commands>
          <Command ID="Action.InsertText">
            <Parameter Key="text"><p><s><r>Θέλω νερό</r></s></p></Parameter>
          </Command>
        </Commands>
      </Content>
    </Cell>
    <Cell X="1" Y="0">
      <Content>
        <CaptionAndImage><Caption>Φαγητό</Caption><Image>.png</Image></CaptionAndImage>
        <Commands>
          <Command ID="Jump.To"><Parameter Key="grid">Φαγητό</Parameter></Command>
        </Commands>
      </Content>
    </Cell>
    <Cell X="2" Y="0">
      <Content>
        <CaptionAndImage><Caption>Εκφώνηση</Caption><Image>[GRID3X]speak_all.wmf</Image></CaptionAndImage>
        <Commands>
          <Command ID="Action.Speak" />
        </Commands>
      </Content>
    </Cell>
    <Cell X="0" Y="1">
      <Content>
        <CaptionAndImage><Caption>Πίσω</Caption><Image>[grid3x]go-back.wmf</Image></CaptionAndImage>
        <Commands>
          <Command ID="Jump.Back" />
        </Commands>
      </Content>
    </Cell>
  </Cells>
</Grid>`;

  const foodXml = `<?xml version="1.0" encoding="utf-8"?>
<Grid>
  <GridGuid>22222222-2222-2222-2222-222222222222</GridGuid>
  <ColumnDefinitions><ColumnDefinition /><ColumnDefinition /></ColumnDefinitions>
  <RowDefinitions><RowDefinition /></RowDefinitions>
  <Cells>
    <Cell X="0" Y="0">
      <Content>
        <CaptionAndImage><Caption>νερό</Caption><Image>[widgit]widgit rebus\\w\\water.emf</Image></CaptionAndImage>
        <Commands>
          <Command ID="Action.InsertText"><Parameter Key="text"><p><r>νερό</r></p></Parameter></Command>
        </Commands>
      </Content>
    </Cell>
    <Cell X="1" Y="0">
      <Content>
        <CaptionAndImage><Caption>πεινάω</Caption><Image>[sstix#]1234.emf</Image></CaptionAndImage>
        <Commands>
          <Command ID="Speech.SpeakNow">
            <Parameter Key="text">πεινάω πολύ</Parameter>
          </Command>
        </Commands>
      </Content>
    </Cell>
  </Cells>
</Grid>`;

  return zipSync({
    'Settings0/settings.xml': strToU8(settingsXml),
    'Settings0/Styles/styles.xml': strToU8(stylesXml),
    'Grids/Αρχική/grid.xml': strToU8(homeXml),
    'Grids/Αρχική/1-0.png': TINY_PNG,
    'Grids/Φαγητό/grid.xml': strToU8(foodXml),
  });
}

describe('formatRouter — native OBF/OBZ bypass & external format routing', () => {
  it('routes .obf, .obz, .obz.zip, and .zip strictly to native lossless codec', () => {
    expect(detectBoardFileRoute('starter.obz')).toEqual({ route: 'native-obf' });
    expect(detectBoardFileRoute('HOME.OBF')).toEqual({ route: 'native-obf' });
    expect(detectBoardFileRoute('backup.obz.zip')).toEqual({ route: 'native-obf' });
    expect(detectBoardFileRoute('archive.zip')).toEqual({ route: 'native-obf' });
  });

  it('routes .gridset, .sps, .ce as tested and .spb as experimental SQLite format', () => {
    expect(detectBoardFileRoute('CommBoard.gridset')).toEqual({
      route: 'convert',
      format: 'gridset',
      displayName: 'Grid 3 (.gridset)',
      experimental: false,
      requiresSqlite: false,
    });
    expect(detectBoardFileRoute('board.sps')).toMatchObject({
      route: 'convert',
      format: 'snap',
      experimental: false,
      requiresSqlite: true,
    });
    expect(detectBoardFileRoute('board.spb')).toMatchObject({
      route: 'convert',
      format: 'snap',
      experimental: true,
      requiresSqlite: true,
    });
    expect(detectBoardFileRoute('vocab.ce')).toMatchObject({
      route: 'convert',
      format: 'touchchat',
      experimental: false,
      requiresSqlite: true,
    });
  });

  it('rejects encrypted .gridsetx and unknown extensions cleanly', () => {
    expect(detectBoardFileRoute('locked.gridsetx')).toEqual({
      route: 'unsupported-encrypted-gridset',
    });
    expect(detectBoardFileRoute('notes.txt')).toEqual({ route: 'unknown' });
    expect(isAcceptedBoardFileName('notes.txt')).toBe(false);
    expect(isAcceptedBoardFileName('board.gridset')).toBe(true);
  });
});

describe('Grid 3 (.gridset) synthetic Greek conversion & round-trip', () => {
  it('preserves Greek UTF-8, folder links, colors, embedded PNG, and groups missing symbols vs unmapped actions', async () => {
    const gridsetZip = buildSyntheticGreekGridsetZip();
    const { doc, report } = await convertExternalAacFile(gridsetZip, 'greek-demo.gridset');

    expect(report.sourceFormat).toBe('gridset');
    expect(report.experimental).toBe(false);
    expect(report.detectedLocale).toBe('el');
    expect(report.stats.boardsImported).toBe(2);
    expect(report.stats.tilesImported).toBe(6);
    expect(report.stats.folderLinksResolved).toBe(1);
    expect(report.stats.embeddedImagesPreserved).toBe(1);

    // Proprietary symbols (Widgit, SymbolStix, Grid 3x) are never bundled and are cleanly flagged
    expect(report.stats.missingSymbolsFlagged).toBe(4);
    const libs = new Set(report.missingSymbols.map((m) => m.symbolLibrary));
    expect(libs.has('Widgit')).toBe(true);
    expect(libs.has('SymbolStix')).toBe(true);
    expect(libs.has('Grid 3')).toBe(true);

    // Action.Speak & Jump.Back are flagged; Speech.SpeakNow & Action.InsertText are NOT
    expect(report.stats.unmappedActionsSkipped).toBe(2);
    const actionNames = report.unmappedActions.map((a) => a.actionName);
    expect(actionNames).toContain('Action.Speak');
    expect(actionNames).toContain('Jump.Back');

    // Verify Greek UTF-8 board names, labels, vocalizations, folder link, and normalized #RRGGBB color
    const rootBoard = doc.boardsById[doc.rootBoardId]!;
    expect(rootBoard.name).toBe('Αρχική');
    const wantTile = rootBoard.buttons?.find((b) => b.label === 'θέλω');
    expect(wantTile).toBeDefined();
    expect(wantTile?.vocalization).toBe('Θέλω νερό');
    expect(wantTile?.border_color).toBe('#C2185B');

    const foodLinkTile = rootBoard.buttons?.find((b) => b.label === 'Φαγητό');
    expect(foodLinkTile?.load_board?.id).toBeTruthy();
    expect(foodLinkTile?.image_id).toBeTruthy();
    const foodBoard = doc.boardsById[foodLinkTile!.load_board!.id!]!;
    expect(foodBoard.name).toBe('Φαγητό');

    const waterTile = foodBoard.buttons?.find((b) => b.label === 'νερό');
    expect(waterTile?.image_id).toBeNull();
    expect(waterTile?.ext_hermes_visibility).toBe('visible');

    const hungryTile = foodBoard.buttons?.find((b) => b.label === 'πεινάω');
    expect(hungryTile).toBeDefined();
    expect(hungryTile?.image_id).toBeNull();
    expect(report.unmappedActions.some((a) => a.label === 'πεινάω')).toBe(false);

    // Round-trip through HermesTalk's lossless OBZ encoder/decoder & inspector
    const obzBytes = encodeObz(doc);
    const roundTripped = decodeObzOrObf(obzBytes, 'greek-demo.obz');
    const summary = inspectObzDocument(roundTripped);
    expect(summary.boardCount).toBe(2);
    expect(summary.tileCount).toBe(6);
    expect(summary.imageEntryCount).toBe(1);
    expect(summary.locale).toBe('el');
  });

  it('enforces ZipSecurityGuard path traversal checks before inflating .gridset archives', async () => {
    const evilZip = zipSync({
      '../escape.xml': strToU8('<Grid />'),
    });
    await expect(convertExternalAacFile(evilZip, 'evil.gridset')).rejects.toThrow(ObzSecurityError);
  });
});

describe('treeNormalizer & report formatting helpers', () => {
  it('skips Workspace cells without duplicating grid slots and formats EL/EN reports', async () => {
    const tree: AacTreeLike = {
      rootId: 'home',
      pages: {
        home: {
          id: 'home',
          name: 'Αρχική',
          buttons: [
            {
              id: 'ws',
              label: '',
              contentType: 'Workspace',
              x: 0,
              y: 0,
              columnSpan: 4,
            },
            {
              id: 'b1',
              label: 'νερό',
              message: 'νερό',
              symbolLibrary: 'widgit',
              symbolPath: 'water.emf',
              x: 0,
              y: 1,
            },
          ],
        },
      },
    };

    const { doc, report } = await normalizeAacTreeToObz(tree, {
      sourceFileName: 'sample.gridset',
      sourceFormat: 'gridset',
      formatDisplayName: 'Grid 3 (.gridset)',
      experimental: false,
    });

    const board = doc.boardsById[doc.rootBoardId]!;
    expect(board.buttons).toHaveLength(1);
    expect(board.grid?.order[0]?.[0]).toBeNull();
    expect(report.unmappedActions).toHaveLength(1);
    expect(report.unmappedActions[0]?.skippedTile).toBe(true);
    expect(report.missingSymbols).toHaveLength(1);

    const elTxt = formatConversionReportText(report, 'el');
    const enTxt = formatConversionReportText(report, 'en');
    const jsonTxt = formatConversionReportJson(report);

    expect(elTxt).toContain('Αναφορά μετατροπής HermesTalk');
    expect(elTxt).toContain('νερό');
    expect(enTxt).toContain('HermesTalk Conversion Report');
    expect(enTxt).toContain('Widgit');
    expect(JSON.parse(jsonTxt).stats.missingSymbolsFlagged).toBe(1);
  });

  it('normalizes #RRGGBBAA, #RRGGBB, #RGB, rgb(), and TD Snap negative hex colors cleanly', () => {
    expect(normalizeExternalHexColor('#F48FB1FF')).toBe('#F48FB1');
    expect(normalizeExternalHexColor('#12345600')).toBeNull();
    expect(normalizeExternalHexColor('#0f8b8d')).toBe('#0F8B8D');
    expect(normalizeExternalHexColor('#abc')).toBe('#AABBCC');
    expect(normalizeExternalHexColor('rgb(15, 139, 141)')).toBe('#0F8B8D');
    // Signed 32-bit ARGB negative integer hex emitted by SnapProcessor
    expect(normalizeExternalHexColor('#-ee37df')).toMatch(/^#[0-9A-F]{6}$/);
    expect(normalizeExternalHexColor('#-1000000')).toBe('#000000');
  });

  it('decompresses gzipped .sps payloads safely and blocks gzip bombs', () => {
    const payload = strToU8('SQLite format 3\0synthetic-payload');
    const gz = gzipSync(payload);
    expect(isGzipMagic(gz)).toBe(true);
    expect(isGzipMagic(payload)).toBe(false);
    expect(safeGunzip(gz)).toEqual(payload);
    expect(() => safeGunzip(gz, 8)).toThrow(ObzSecurityError);
  });

  it('enriches synthetic TD Snap & TouchChat trees from SQLite (proprietary symbols vs custom c4s photos) and preserves F50-safe image paths', async () => {
    // Fake lightweight SqlJsStaticLike (no real sample files, zero WASM needed in unit test)
    const fakeSnapSql: SqlJsStaticLike = {
      Database: class {
        exec(sql: string) {
          if (sql.includes('PageSetProperties')) {
            return [{ columns: ['Language'], values: [['el_GR']] }];
          }
          if (sql.includes('LibrarySymbolId')) {
            return [{ columns: ['Id', 'LibrarySymbolId'], values: [[501, 9001]] }];
          }
          return [];
        }
        close() {}
      },
    };

    const snapTree: AacTreeLike = {
      rootId: 'home',
      pages: {
        home: {
          id: 'home',
          name: 'Αρχική',
          buttons: [
            { id: '501', label: 'νερό', x: 0, y: 0, style: { borderColor: '#-ee37df' } },
            { id: '502', label: 'κλίση', x: 1, y: 0, contentType: 'Inflector' },
          ],
        },
      },
    };
    enrichSnapTreeFromSqlite(snapTree, fakeSnapSql, new Uint8Array([1]));
    const snapResult = await normalizeAacTreeToObz(snapTree, {
      sourceFileName: 'synthetic.sps',
      sourceFormat: 'snap',
      formatDisplayName: 'TD Snap (.sps)',
      experimental: false,
    });
    expect(snapResult.report.detectedLocale).toBe('el');
    expect(snapResult.report.stats.missingSymbolsFlagged).toBe(1);
    expect(snapResult.report.missingSymbols[0]?.symbolLibrary).toBe('PCS');
    expect(snapResult.report.stats.unmappedActionsSkipped).toBe(1);
    expect(snapResult.report.unmappedActions[0]?.actionName).toBe('Inflector cell');

    // Synthetic TouchChat (.ce) with both a proprietary SymbolStix link AND a custom Images.c4s PNG
    const fakeTcSql: SqlJsStaticLike = {
      Database: class {
        private data: Uint8Array;
        constructor(data: Uint8Array) {
          this.data = data;
        }
        exec(sql: string) {
          if (this.data[0] === 2) {
            return [{ columns: ['rid', 'data'], values: [['rid-photo', TINY_PNG]] }];
          }
          if (sql.includes('variables')) {
            return [{ columns: ['value'], values: [['en']] }];
          }
          if (sql.includes('symbol_links')) {
            return [
              {
                columns: ['id', 'rid', 'feature'],
                values: [
                  [10, 'rid-prop', 14],
                  [11, 'rid-photo', 14],
                ],
              },
            ];
          }
          return [];
        }
        close() {}
      },
    };

    const tcTree: AacTreeLike = {
      rootId: 'p1',
      pages: {
        p1: {
          id: 'p1',
          name: 'Home',
          buttons: [
            { id: '10', label: 'water', x: 0, y: 0 },
            { id: '11', label: 'mom', x: 1, y: 0 },
          ],
        },
      },
    };
    enrichTouchChatTreeFromSqlite(
      tcTree,
      fakeTcSql,
      new Uint8Array([1]),
      'WordPower SS.c4v',
      new Uint8Array([2]),
    );
    const tcResult = await normalizeAacTreeToObz(tcTree, {
      sourceFileName: 'synthetic.ce',
      sourceFormat: 'touchchat',
      formatDisplayName: 'TouchChat (.ce)',
      experimental: false,
    });
    expect(tcResult.report.detectedLocale).toBe('en');
    expect(tcResult.report.stats.missingSymbolsFlagged).toBe(1);
    expect(tcResult.report.missingSymbols[0]?.symbolLibrary).toBe('SymbolStix');
    expect(tcResult.report.stats.embeddedImagesPreserved).toBe(1);

    // Verify exported custom photo matches Android F50 preservation rule (non-drawable path, no symbol_pack)
    const rootBoard = tcResult.doc.boardsById[tcResult.doc.rootBoardId]!;
    const momBtn = rootBoard.buttons?.find((b) => b.label === 'mom');
    const momImg = rootBoard.images?.find((i) => i.id === momBtn?.image_id);
    expect(momImg?.path).toMatch(/^images\/photo_[0-9a-f]{16}\.png$/);
    expect(momBtn?.ext_hermestalk_symbol_pack).toBeUndefined();
  });

  it('keeps @willwade/aac-processors strictly isolated from App.tsx and formatRouter.ts', () => {
    const appSrc = readFileSync(resolve(import.meta.dirname, '../App.tsx'), 'utf8');
    const routerSrc = readFileSync(resolve(import.meta.dirname, './formatRouter.ts'), 'utf8');

    expect(appSrc).not.toMatch(/from\s+['"]@willwade\/aac-processors/);
    expect(appSrc).not.toMatch(/from\s+['"]\.\/converters\/aacConverter/);
    expect(appSrc).toMatch(/import\(\s*['"]\.\/converters\/aacConverter['"]\s*\)/);
    expect(routerSrc).not.toMatch(/@willwade\/aac-processors/);
    expect(routerSrc).not.toMatch(/sql\.js/);
  });
});
