import { describe, expect, it } from 'vitest';
import type { ObfBoard, ObzDocument } from '../codec/types';
import { buildFolderTree, flattenBoardsForMoveMenu, getAncestorIds } from './folderTree';

function makeBoard(
  id: string,
  name: string,
  linksTo: string[] = [],
  pinnedCoreId: string | null = null,
): ObfBoard {
  return {
    format: 'open-board-0.1',
    id,
    locale: 'el',
    name,
    ext_hermes_pinned_core_board_id: pinnedCoreId,
    buttons: linksTo.map((targetId, idx) => ({
      id: `btn_${id}_${idx}`,
      label: targetId,
      load_board: { id: targetId, path: `boards/${targetId}.obf` },
    })),
    grid: { rows: 2, columns: 2, order: [[null, null], [null, null]] },
  };
}

function makeDoc(boards: ObfBoard[], rootId = 'home'): ObzDocument {
  const boardsById: Record<string, ObfBoard> = {};
  const boardPathsById: Record<string, string> = {};
  for (const b of boards) {
    boardsById[b.id] = b;
    boardPathsById[b.id] = `boards/${b.id}.obf`;
  }
  return {
    sourceKind: 'obz',
    sourceFileName: 'tree-test.obz',
    manifest: {
      format: 'open-board-manifest-0.1',
      root: `boards/${rootId}.obf`,
      paths: { boards: { ...boardPathsById } },
    },
    hasManifestInSource: true,
    styles: null,
    hasStylesInSource: false,
    boardsById,
    boardPathsById,
    rootBoardId: rootId,
    binaryEntries: {},
  };
}

describe('folderTree (BFS spanning tree)', () => {
  it('builds sorted flat folders from Home and Core Words without marking Core-linked folders as orphans', () => {
    const doc = makeDoc([
      makeBoard('home', 'Αρχική', ['f_food', 'f_animals'], 'core'),
      makeBoard('core', 'Βασικές λέξεις', ['f_feelings']),
      makeBoard('f_food', 'Φαγητό'),
      makeBoard('f_animals', 'Ζώα'),
      makeBoard('f_feelings', 'Συναισθήματα'),
    ]);

    const tree = buildFolderTree(doc, 'el');
    expect(tree.roots.map((n) => n.name)).toEqual(['Ζώα', 'Συναισθήματα', 'Φαγητό']);
    expect(tree.roots.every((n) => n.depth === 0)).toBe(true);
    expect(tree.unlinked).toEqual([]);
  });

  it('nests multi-level folders (Home -> τεστ -> Νέος φάκελος) and computes getAncestorIds', () => {
    const doc = makeDoc([
      makeBoard('home', 'Αρχική', ['f_test']),
      makeBoard('f_test', 'τεστ', ['f_nested']),
      makeBoard('f_nested', 'Νέος φάκελος', ['f_deep']),
      makeBoard('f_deep', 'Βαθύς'),
    ]);

    const tree = buildFolderTree(doc, 'el');
    expect(tree.roots).toHaveLength(1);
    const testNode = tree.roots[0]!;
    expect(testNode.name).toBe('τεστ');
    expect(testNode.depth).toBe(0);
    expect(testNode.children).toHaveLength(1);

    const nestedNode = testNode.children[0]!;
    expect(nestedNode.name).toBe('Νέος φάκελος');
    expect(nestedNode.depth).toBe(1);
    expect(nestedNode.children[0]?.boardId).toBe('f_deep');
    expect(nestedNode.children[0]?.depth).toBe(2);

    expect(getAncestorIds(tree, 'f_deep')).toEqual(['f_nested', 'f_test']);
    expect(getAncestorIds(tree, 'f_nested')).toEqual(['f_test']);
    expect(getAncestorIds(tree, 'f_test')).toEqual([]);
    expect(getAncestorIds(tree, 'home')).toEqual([]);
  });

  it('is immune to cycles (A -> B -> A, A -> Home, self-links) and renders each folder once', () => {
    const doc = makeDoc([
      makeBoard('home', 'Αρχική', ['f_a']),
      makeBoard('f_a', 'Άλφα', ['f_b', 'home', 'f_a']),
      makeBoard('f_b', 'Βήτα', ['f_a', 'home']),
    ]);

    const tree = buildFolderTree(doc, 'el');
    expect(tree.roots).toHaveLength(1);
    expect(tree.roots[0]?.boardId).toBe('f_a');
    expect(tree.roots[0]?.children.map((c) => c.boardId)).toEqual(['f_b']);
    expect(tree.roots[0]?.children[0]?.children).toEqual([]);
    // f_a has secondary incoming link from f_b recorded cleanly
    expect(tree.roots[0]?.alsoLinkedFrom).toEqual(['f_b']);
    expect(Object.keys(tree.nodesById)).toHaveLength(2);
    expect(tree.unlinked).toEqual([]);
  });

  it('attaches shared folders under shortest-path BFS parent with alsoLinkedFrom metadata', () => {
    const doc = makeDoc([
      makeBoard('home', 'Αρχική', ['f_parent', 'f_shared']),
      makeBoard('f_parent', 'Γονέας', ['f_shared']),
      makeBoard('f_shared', 'Κοινός'),
    ]);

    const tree = buildFolderTree(doc, 'el');
    // Both f_parent and f_shared are depth 0 under Home; f_shared is NOT duplicated under f_parent
    expect(tree.roots.map((n) => n.boardId)).toEqual(['f_parent', 'f_shared']);
    expect(tree.nodesById['f_parent']?.children).toEqual([]);
    expect(tree.nodesById['f_shared']?.depth).toBe(0);
    expect(tree.nodesById['f_shared']?.parentId).toBe('home');
    expect(tree.nodesById['f_shared']?.alsoLinkedFrom).toEqual(['f_parent']);
  });

  it('separates unlinked orphans cleanly and flattens hierarchy for Move-to menu', () => {
    const doc = makeDoc([
      makeBoard('home', 'Αρχική', ['f_food'], 'core'),
      makeBoard('core', 'Βασικές λέξεις'),
      makeBoard('f_food', 'Φαγητό', ['f_fruit']),
      makeBoard('f_fruit', 'Φρούτα'),
      makeBoard('f_orphan_b', 'Ορφανός Β'),
      makeBoard('f_orphan_a', 'Ορφανός Α'),
    ]);

    const tree = buildFolderTree(doc, 'el');
    expect(tree.unlinked.map((u) => u.name)).toEqual(['Ορφανός Α', 'Ορφανός Β']);

    const flat = flattenBoardsForMoveMenu(doc, tree, 'f_food', 'Αρχική', 'Βασικές λέξεις');
    expect(flat).toEqual([
      { boardId: 'home', name: 'Αρχική', depth: 0, kind: 'home' },
      { boardId: 'core', name: 'Βασικές λέξεις', depth: 0, kind: 'core' },
      { boardId: 'f_fruit', name: 'Φρούτα', depth: 1, kind: 'folder' },
      { boardId: 'f_orphan_a', name: 'Ορφανός Α', depth: 0, kind: 'unlinked' },
      { boardId: 'f_orphan_b', name: 'Ορφανός Β', depth: 0, kind: 'unlinked' },
    ]);
  });
});
