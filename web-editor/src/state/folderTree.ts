import type { ObzDocument } from '../codec/types';

export interface FolderTreeNode {
  boardId: string;
  name: string;
  tileCount: number;
  depth: number;
  parentId: string;
  children: FolderTreeNode[];
  alsoLinkedFrom: string[];
}

export interface UnlinkedFolderItem {
  boardId: string;
  name: string;
  tileCount: number;
}

export interface FolderTreeResult {
  roots: FolderTreeNode[];
  unlinked: UnlinkedFolderItem[];
  parentById: Record<string, string | null>;
  nodesById: Record<string, FolderTreeNode>;
}

export interface FlatBoardOption {
  boardId: string;
  name: string;
  depth: number;
  kind: 'home' | 'core' | 'folder' | 'unlinked';
}

function boardDisplayName(doc: ObzDocument, boardId: string): string {
  return doc.boardsById[boardId]?.name?.trim() || boardId;
}

function collectPinnedCoreIds(doc: ObzDocument): Set<string> {
  const pinned = new Set<string>();
  for (const board of Object.values(doc.boardsById)) {
    if (board.ext_hermes_pinned_core_board_id) {
      pinned.add(board.ext_hermes_pinned_core_board_id);
    }
  }
  return pinned;
}

/**
 * Builds a cycle-safe, single-instance BFS spanning tree of folders from an OBF directed graph.
 * - Seeds BFS from Home first, then pinned Core Words (if present).
 * - Each reachable folder appears once under its shortest-path parent.
 * - Secondary incoming parent links are recorded in `alsoLinkedFrom`.
 * - Non-Home, non-Core folders unreachable from Home/Core are placed in `unlinked`.
 */
export function buildFolderTree(doc: ObzDocument, locale: string = 'el'): FolderTreeResult {
  const rootId = doc.rootBoardId;
  const pinnedCoreIds = collectPinnedCoreIds(doc);
  const rootPinnedCoreId = doc.boardsById[rootId]?.ext_hermes_pinned_core_board_id ?? null;

  const compareByName = (aId: string, bId: string): number =>
    boardDisplayName(doc, aId).localeCompare(boardDisplayName(doc, bId), locale, {
      sensitivity: 'base',
    });

  // Build deduplicated outgoing and incoming adjacency lists for folder targets
  const outgoing = new Map<string, string[]>();
  const incoming = new Map<string, Set<string>>();

  for (const [sourceId, board] of Object.entries(doc.boardsById)) {
    const targets = new Set<string>();
    for (const btn of board.buttons ?? []) {
      const targetId = btn.load_board?.id;
      if (
        !targetId ||
        targetId === sourceId ||
        targetId === rootId ||
        pinnedCoreIds.has(targetId) ||
        !(targetId in doc.boardsById)
      ) {
        continue;
      }
      targets.add(targetId);
      let sources = incoming.get(targetId);
      if (!sources) {
        sources = new Set<string>();
        incoming.set(targetId, sources);
      }
      sources.add(sourceId);
    }
    outgoing.set(sourceId, Array.from(targets).sort(compareByName));
  }

  const visited = new Set<string>([rootId, ...pinnedCoreIds]);
  const parentById: Record<string, string | null> = { [rootId]: null };
  for (const coreId of pinnedCoreIds) {
    parentById[coreId] = null;
  }

  const roots: FolderTreeNode[] = [];
  const nodesById: Record<string, FolderTreeNode> = {};

  const seedIds: string[] = [rootId];
  if (rootPinnedCoreId && rootPinnedCoreId in doc.boardsById && rootPinnedCoreId !== rootId) {
    seedIds.push(rootPinnedCoreId);
  }
  for (const coreId of pinnedCoreIds) {
    if (coreId in doc.boardsById && !seedIds.includes(coreId)) seedIds.push(coreId);
  }

  const queue: Array<{ boardId: string; depth: number }> = seedIds.map((id) => ({
    boardId: id,
    depth: -1,
  }));

  while (queue.length > 0) {
    const current = queue.shift()!;
    for (const childId of outgoing.get(current.boardId) ?? []) {
      if (visited.has(childId)) continue;
      visited.add(childId);

      const alsoLinkedFrom = Array.from(incoming.get(childId) ?? [])
        .filter((srcId) => srcId !== current.boardId)
        .sort(compareByName);

      const node: FolderTreeNode = {
        boardId: childId,
        name: boardDisplayName(doc, childId),
        tileCount: doc.boardsById[childId]?.buttons?.length ?? 0,
        depth: current.depth + 1,
        parentId: current.boardId,
        children: [],
        alsoLinkedFrom,
      };
      nodesById[childId] = node;
      parentById[childId] = current.boardId;

      const parentNode = current.depth >= 0 ? nodesById[current.boardId] : undefined;
      (parentNode ? parentNode.children : roots).push(node);
      queue.push({ boardId: childId, depth: node.depth });
    }
  }

  // Keep top-level roots sorted alphabetically across Home + Core seeds
  roots.sort((a, b) => a.name.localeCompare(b.name, locale, { sensitivity: 'base' }));

  const unlinked: UnlinkedFolderItem[] = Object.keys(doc.boardsById)
    .filter((id) => !visited.has(id) && id !== rootId && !pinnedCoreIds.has(id))
    .sort(compareByName)
    .map((id) => ({
      boardId: id,
      name: boardDisplayName(doc, id),
      tileCount: doc.boardsById[id]?.buttons?.length ?? 0,
    }));

  return { roots, unlinked, parentById, nodesById };
}

/**
 * Returns ancestor folder IDs from nearest parent up to top-level folder (excluding Home/Core and self).
 */
export function getAncestorIds(tree: FolderTreeResult, boardId: string): string[] {
  const ancestors: string[] = [];
  const seen = new Set<string>([boardId]);
  let cursor = tree.parentById[boardId] ?? null;

  while (cursor && !seen.has(cursor)) {
    seen.add(cursor);
    if (cursor in tree.nodesById) {
      ancestors.push(cursor);
    }
    cursor = tree.parentById[cursor] ?? null;
  }

  return ancestors;
}

/**
 * Returns a flat, depth-annotated list of boards mirroring the sidebar hierarchy
 * (Home -> Core Words -> DFS folder tree -> Unlinked folders) for Move-to menus.
 */
export function flattenBoardsForMoveMenu(
  doc: ObzDocument,
  tree: FolderTreeResult,
  excludeBoardId: string,
  homeLabel: string,
  coreLabel: string,
): FlatBoardOption[] {
  const result: FlatBoardOption[] = [];

  if (doc.rootBoardId !== excludeBoardId && doc.rootBoardId in doc.boardsById) {
    result.push({
      boardId: doc.rootBoardId,
      name: homeLabel,
      depth: 0,
      kind: 'home',
    });
  }

  const pinnedCoreId = doc.boardsById[doc.rootBoardId]?.ext_hermes_pinned_core_board_id ?? null;
  if (pinnedCoreId && pinnedCoreId !== excludeBoardId && pinnedCoreId in doc.boardsById) {
    result.push({
      boardId: pinnedCoreId,
      name: coreLabel,
      depth: 0,
      kind: 'core',
    });
  }

  const walk = (nodes: FolderTreeNode[]) => {
    for (const node of nodes) {
      if (node.boardId !== excludeBoardId) {
        result.push({
          boardId: node.boardId,
          name: node.name,
          depth: node.depth,
          kind: 'folder',
        });
      }
      if (node.children.length > 0) {
        walk(node.children);
      }
    }
  };
  walk(tree.roots);

  for (const item of tree.unlinked) {
    if (item.boardId !== excludeBoardId) {
      result.push({
        boardId: item.boardId,
        name: item.name,
        depth: 0,
        kind: 'unlinked',
      });
    }
  }

  return result;
}
