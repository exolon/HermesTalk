import { createElement } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it } from 'vitest';
import type { ObfBoard, ObfButton, ObzDocument } from '../codec/types';
import { getUiStrings } from '../i18n';
import { buildFolderTree } from '../state/folderTree';
import { Inspector } from './Inspector';

function makeDocWithButton(button: ObfButton): { doc: ObzDocument; board: ObfBoard } {
  const board: ObfBoard = {
    format: 'open-board-0.1',
    id: 'home',
    locale: 'el',
    name: 'Αρχική',
    buttons: [button],
    grid: { rows: 1, columns: 1, order: [[button.id]] },
    images: button.image_id
      ? [
          {
            id: button.image_id,
            path: 'images/sample.webp',
            content_type: 'image/webp',
            width: 512,
            height: 512,
          },
        ]
      : [],
    sounds: [],
  };

  const doc: ObzDocument = {
    sourceKind: 'obz',
    sourceFileName: 'test.obz',
    manifest: {
      format: 'open-board-manifest-0.1',
      root: 'boards/home.obf',
      paths: { boards: { home: 'boards/home.obf' } },
      ext_hermes_boardset: { default_locale: 'el' },
    },
    styles: null,
    hasManifestInSource: true,
    hasStylesInSource: false,
    rootBoardId: 'home',
    boardsById: { home: board },
    boardPathsById: { home: 'boards/home.obf' },
    binaryEntries: button.image_id ? { 'images/sample.webp': new Uint8Array([1, 2, 3]) } : {},
  };

  return { doc, board };
}

function renderInspectorHtml(button: ObfButton, locale: 'en' | 'el' = 'en'): string {
  const { doc, board } = makeDocWithButton(button);
  const strings = getUiStrings(locale);
  const folderTree = buildFolderTree(doc);
  const noop = () => undefined;

  return renderToStaticMarkup(
    createElement(Inspector, {
      doc,
      folderTree,
      activeBoard: board,
      selectedBoard: board,
      selectedButton: button,
      selectedRow: 0,
      selectedCol: 0,
      blobUrls: button.image_id ? { 'images/sample.webp': 'blob:sample' } : {},
      strings,
      onClearSelection: noop,
      onUpdateTile: noop,
      onPickTileImage: noop,
      onApplyTileSymbol: noop,
      onRemoveTileImage: noop,
      onCreateAndLinkFolder: noop,
      onMoveTileToBoard: noop,
      onDeleteTile: noop,
      onUpdateBoardMeta: noop,
      onRequestResizeBoard: noop,
    }),
  );
}

describe('Inspector image section visibility for text_only tiles', () => {
  const en = getUiStrings('en');
  const el = getUiStrings('el');

  it('shows the image and symbol picker for visible and hidden_slot tiles', () => {
    for (const visibility of ['visible', 'hidden_slot'] as const) {
      const html = renderInspectorHtml({
        id: 'btn_1',
        label: 'water',
        ext_hermes_visibility: visibility,
        ext_hermestalk_hidden: visibility === 'hidden_slot',
      });
      expect(html).toContain(en.pickImageBtn);
      expect(html).toContain(en.arasaacSearchBtn);
      expect(html).not.toContain(en.textOnlyImageHiddenHint);
    }
  });

  it('hides the image/symbol picker cleanly when text_only has no image reference', () => {
    const html = renderInspectorHtml({
      id: 'btn_2',
      label: 'yes',
      ext_hermes_visibility: 'text_only',
      ext_hermestalk_hidden: false,
    });
    expect(html).not.toContain(en.pickImageBtn);
    expect(html).not.toContain(en.arasaacSearchBtn);
    expect(html).not.toContain(en.textOnlyImageHiddenHint);
    expect(html).not.toContain(en.removeImageBtn);
  });

  it('shows compact muted hint and Remove button when text_only tile has a saved image_id or icon key', () => {
    const htmlWithImage = renderInspectorHtml(
      {
        id: 'btn_3',
        label: 'water',
        image_id: 'img_water',
        ext_hermes_visibility: 'text_only',
        ext_hermestalk_hidden: false,
      },
      'en',
    );
    expect(htmlWithImage).not.toContain(en.pickImageBtn);
    expect(htmlWithImage).not.toContain(en.arasaacSearchBtn);
    expect(htmlWithImage).toContain(en.textOnlyImageHiddenHint);
    expect(htmlWithImage).toContain(en.removeImageBtn);

    const htmlWithIconKeyEl = renderInspectorHtml(
      {
        id: 'btn_4',
        label: 'νερό',
        ext_hermestalk_icon_key: 'sym_water',
        ext_hermes_visibility: 'text_only',
        ext_hermestalk_hidden: false,
      },
      'el',
    );
    expect(htmlWithIconKeyEl).not.toContain(el.pickImageBtn);
    expect(htmlWithIconKeyEl).not.toContain(el.arasaacSearchBtn);
    expect(htmlWithIconKeyEl).toContain(el.textOnlyImageHiddenHint);
    expect(htmlWithIconKeyEl).toContain(el.removeImageBtn);
  });
});
