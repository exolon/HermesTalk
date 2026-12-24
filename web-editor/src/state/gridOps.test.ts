import { describe, expect, it } from 'vitest';
import type { ObfBoard } from '../codec/types';
import {
  addPageToBoard,
  canPruneTrailingEmptyPage,
  countClippedOccupiedCells,
  createNewBoardset,
  getPageSlice,
  pruneTrailingEmptyPage,
  reorderGrid,
  resizeBoardGrid,
} from './gridOps';

function makeSampleBoard(order: Array<Array<string | null>>, pageRows: number | null = null): ObfBoard {
  const buttons = order
    .flat()
    .filter((id): id is string => id !== null)
    .map((id) => ({ id, label: id }));
  return {
    format: 'open-board-0.1',
    id: 'b-main',
    locale: 'el',
    name: 'Αρχική',
    buttons,
    grid: {
      rows: order.length,
      columns: order[0]?.length ?? 0,
      order,
    },
    ext_hermes_page_rows: pageRows,
  };
}

describe('gridOps', () => {
  it('swaps two cells while preserving untouched coordinates and null spacer slots', () => {
    const board = makeSampleBoard([
      ['a', null, 'b'],
      ['c', 'd', null],
    ]);

    const res = reorderGrid(board, { row: 0, col: 0 }, { row: 0, col: 1 }, 'swap');
    expect(res.didChange).toBe(true);
    expect(res.board.grid?.order).toEqual([
      [null, 'a', 'b'],
      ['c', 'd', null],
    ]);

    const swapOccupied = reorderGrid(res.board, { row: 0, col: 1 }, { row: 1, col: 1 }, 'swap');
    expect(swapOccupied.board.grid?.order).toEqual([
      [null, 'd', 'b'],
      ['c', 'a', null],
    ]);
  });

  it('inserts and shifts in reading order, growing by one page on overflow', () => {
    const full = makeSampleBoard(
      [
        ['a', 'b'],
        ['c', 'd'],
      ],
      2,
    );

    // Move 'a' to (0,1) -> 'a' lands at (0,1), pushing 'b'->(1,0), 'c'->(1,1), 'd'->overflows to page 2 (2,0)
    const res = reorderGrid(full, { row: 0, col: 0 }, { row: 0, col: 1 }, 'shift');
    expect(res.didChange).toBe(true);
    expect(res.board.grid?.rows).toBe(4);
    expect(res.board.grid?.order).toEqual([
      [null, 'a'],
      ['b', 'c'],
      ['d', null],
      [null, null],
    ]);
  });

  it('counts clipped occupied cells before shrinking and safely resizes grid', () => {
    const board = makeSampleBoard([
      ['a', 'b', 'c'],
      ['d', null, 'e'],
      [null, 'f', null],
    ]);

    expect(countClippedOccupiedCells(board, 3, 3)).toBe(0);
    expect(countClippedOccupiedCells(board, 2, 2)).toBe(3); // c, e, f

    const shrunk = resizeBoardGrid(board, 2, 2);
    expect(shrunk.grid?.rows).toBe(2);
    expect(shrunk.grid?.columns).toBe(2);
    expect(shrunk.grid?.order).toEqual([
      ['a', 'b'],
      ['d', null],
    ]);
    expect(shrunk.buttons?.map((b) => b.id)).toEqual(['a', 'b', 'd']);
  });

  it('slices pages, adds a page, and prunes trailing empty pages', () => {
    const board = makeSampleBoard(
      [
        ['a', 'b'],
        ['c', null],
      ],
      2,
    );
    expect(canPruneTrailingEmptyPage(board)).toBe(false);

    const { board: twoPages, newPageIndex } = addPageToBoard(board);
    expect(newPageIndex).toBe(1);
    expect(twoPages.grid?.rows).toBe(4);
    expect(canPruneTrailingEmptyPage(twoPages)).toBe(true);

    const slice2 = getPageSlice(twoPages, 1);
    expect(slice2.pageCount).toBe(2);
    expect(slice2.startRow).toBe(2);
    expect(slice2.rows).toEqual([
      [null, null],
      [null, null],
    ]);

    const pruned = pruneTrailingEmptyPage(twoPages);
    expect(pruned.grid?.rows).toBe(2);
  });

  it('creates a valid Greek or English boardset with optional Core Words rail and styles', () => {
    let counter = 0;
    const fakeHex = () => String(++counter).padStart(12, '0');

    const elDoc = createNewBoardset(
      {
        title: 'Πίνακας Σπιτιού',
        locale: 'el',
        rows: 4,
        columns: 5,
        includePinnedCore: true,
        includeSampleTiles: true,
      },
      fakeHex,
    );

    const home = elDoc.boardsById[elDoc.rootBoardId]!;
    expect(home.name).toBe('Πίνακας Σπιτιού');
    expect(home.locale).toBe('el');
    expect(home.grid?.rows).toBe(4);
    expect(home.grid?.columns).toBe(5);
    expect(home.ext_hermes_pinned_core_board_id).toBeTruthy();
    const core = elDoc.boardsById[home.ext_hermes_pinned_core_board_id!]!;
    expect(core.name).toBe('Βασικές λέξεις');
    expect(core.buttons?.length).toBe(6);
    expect(elDoc.styles?.styles?.fitzgerald_verb).toBeDefined();

    const enBlank = createNewBoardset(
      {
        title: 'School Board',
        locale: 'en',
        rows: 3,
        columns: 4,
        includePinnedCore: false,
        includeSampleTiles: false,
      },
      fakeHex,
    );
    const enHome = enBlank.boardsById[enBlank.rootBoardId]!;
    expect(enHome.buttons?.length).toBe(0);
    expect(enHome.ext_hermes_pinned_core_board_id).toBeNull();
  });
});
