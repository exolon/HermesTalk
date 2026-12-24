import { useEffect, useLayoutEffect, useRef, useState, type ReactNode } from 'react';
import { ChevronRight } from 'lucide-react';

export interface ContextMenuActionItem {
  kind: 'item';
  id: string;
  label: string;
  icon?: ReactNode;
  indentLevel?: number;
  danger?: boolean;
  disabled?: boolean;
  onSelect: () => void;
}

export interface ContextMenuSubmenuItem {
  kind: 'submenu';
  id: string;
  label: string;
  icon?: ReactNode;
  disabled?: boolean;
  items: ContextMenuActionItem[];
}

export interface ContextMenuDivider {
  kind: 'divider';
  id: string;
}

export type ContextMenuEntry =
  | ContextMenuActionItem
  | ContextMenuSubmenuItem
  | ContextMenuDivider;

export interface ContextMenuState {
  x: number;
  y: number;
  entries: ContextMenuEntry[];
}

/**
 * Preserves native browser context menus on text inputs, contenteditable nodes, and links.
 */
export function shouldAllowNativeContextMenu(target: EventTarget | null): boolean {
  if (!(target instanceof Element)) return false;
  return Boolean(
    target.closest('input, textarea, [contenteditable="true"], [contenteditable=""], a[href]'),
  );
}

interface ContextMenuProps {
  menu: ContextMenuState | null;
  onClose: () => void;
}

export function ContextMenu({ menu, onClose }: ContextMenuProps) {
  if (!menu) return null;
  return <ContextMenuPanel key={`${menu.x}:${menu.y}`} menu={menu} onClose={onClose} />;
}

function ContextMenuPanel({
  menu,
  onClose,
}: {
  menu: ContextMenuState;
  onClose: () => void;
}) {
  const menuRef = useRef<HTMLDivElement | null>(null);
  const submenuRef = useRef<HTMLDivElement | null>(null);
  const [openSubmenuId, setOpenSubmenuId] = useState<string | null>(null);

  useLayoutEffect(() => {
    const el = menuRef.current;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    const pad = 8;
    const clampedLeft = Math.max(pad, Math.min(menu.x, window.innerWidth - rect.width - pad));
    const clampedTop = Math.max(pad, Math.min(menu.y, window.innerHeight - rect.height - pad));
    el.style.left = `${clampedLeft}px`;
    el.style.top = `${clampedTop}px`;
    el.dataset.flipSubmenu = clampedLeft + rect.width + 210 > window.innerWidth - pad ? '1' : '0';
  }, [menu]);

  useEffect(() => {
    const firstBtn = menuRef.current?.querySelector<HTMLButtonElement>(
      'button[role="menuitem"]:not(:disabled)',
    );
    firstBtn?.focus();

    const isInsideMenuOrSubmenu = (target: EventTarget | null): boolean => {
      if (!(target instanceof Node)) return false;
      return Boolean(
        menuRef.current?.contains(target) || submenuRef.current?.contains(target),
      );
    };

    const onOutsidePointer = (event: PointerEvent | MouseEvent) => {
      if (!isInsideMenuOrSubmenu(event.target)) {
        onClose();
      }
    };
    const onScroll = (event: Event) => {
      // Ignore scrolling inside the context menu or its Move-to submenu
      if (isInsideMenuOrSubmenu(event.target)) return;
      onClose();
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        onClose();
      }
    };
    const onResize = () => onClose();

    window.addEventListener('pointerdown', onOutsidePointer, true);
    window.addEventListener('mousedown', onOutsidePointer, true);
    window.addEventListener('scroll', onScroll, true);
    window.addEventListener('keydown', onKeyDown);
    window.addEventListener('resize', onResize);
    return () => {
      window.removeEventListener('pointerdown', onOutsidePointer, true);
      window.removeEventListener('mousedown', onOutsidePointer, true);
      window.removeEventListener('scroll', onScroll, true);
      window.removeEventListener('keydown', onKeyDown);
      window.removeEventListener('resize', onResize);
    };
  }, [onClose]);

  const handleMenuKeyDown = (event: React.KeyboardEvent<HTMLDivElement>) => {
    if (event.key !== 'ArrowDown' && event.key !== 'ArrowUp') return;
    const container = (event.target as HTMLElement | null)?.closest('[role="menu"]');
    if (!container) return;
    const items = Array.from(
      container.querySelectorAll<HTMLButtonElement>(
        ':scope > button[role="menuitem"]:not(:disabled), :scope > .ctx-submenu-wrap > button[role="menuitem"]:not(:disabled)',
      ),
    );
    if (items.length === 0) return;
    const idx = items.indexOf(document.activeElement as HTMLButtonElement);
    event.preventDefault();
    const nextIdx =
      event.key === 'ArrowDown'
        ? (idx + 1 + items.length) % items.length
        : (idx - 1 + items.length) % items.length;
    items[nextIdx]?.focus();
  };

  return (
    <div
      ref={menuRef}
      role="menu"
      className="ctx-menu"
      style={{ left: menu.x, top: menu.y }}
      onKeyDown={handleMenuKeyDown}
      onContextMenu={(e) => e.preventDefault()}
    >
      {menu.entries.map((entry) => {
        if (entry.kind === 'divider') {
          return <hr key={entry.id} className="ctx-divider" role="separator" />;
        }

        if (entry.kind === 'submenu') {
          const isSubOpen = openSubmenuId === entry.id && !entry.disabled;
          return (
            <div
              key={entry.id}
              className="ctx-submenu-wrap"
              onMouseEnter={() => {
                if (!entry.disabled) setOpenSubmenuId(entry.id);
              }}
              onMouseLeave={() => {
                if (openSubmenuId === entry.id) setOpenSubmenuId(null);
              }}
            >
              <button
                type="button"
                role="menuitem"
                aria-haspopup="menu"
                aria-expanded={isSubOpen}
                disabled={entry.disabled}
                className="ctx-item"
                onClick={() => setOpenSubmenuId((prev) => (prev === entry.id ? null : entry.id))}
                onKeyDown={(e) => {
                  if (e.key === 'ArrowRight' && !entry.disabled) {
                    e.preventDefault();
                    setOpenSubmenuId(entry.id);
                  } else if (e.key === 'ArrowLeft' && isSubOpen) {
                    e.preventDefault();
                    setOpenSubmenuId(null);
                  }
                }}
              >
                {entry.icon && (
                  <span className="ctx-icon" aria-hidden="true">
                    {entry.icon}
                  </span>
                )}
                <span className="ctx-label">{entry.label}</span>
                <ChevronRight size={13} aria-hidden="true" className="ctx-chevron" />
              </button>

              {isSubOpen && (
                <div ref={submenuRef} role="menu" className="ctx-submenu">
                  {entry.items.map((sub) => (
                    <button
                      key={sub.id}
                      type="button"
                      role="menuitem"
                      disabled={sub.disabled}
                      className={`ctx-item${sub.danger ? ' is-danger' : ''}`}
                      style={
                        sub.indentLevel && sub.indentLevel > 0
                          ? { paddingLeft: 9 + Math.min(sub.indentLevel, 4) * 12 }
                          : undefined
                      }
                      onClick={() => {
                        onClose();
                        sub.onSelect();
                      }}
                    >
                      {sub.icon && (
                        <span className="ctx-icon" aria-hidden="true">
                          {sub.icon}
                        </span>
                      )}
                      <span className="ctx-label">{sub.label}</span>
                    </button>
                  ))}
                </div>
              )}
            </div>
          );
        }

        return (
          <button
            key={entry.id}
            type="button"
            role="menuitem"
            disabled={entry.disabled}
            className={`ctx-item${entry.danger ? ' is-danger' : ''}`}
            onMouseEnter={() => setOpenSubmenuId(null)}
            onClick={() => {
              onClose();
              entry.onSelect();
            }}
          >
            {entry.icon && (
              <span className="ctx-icon" aria-hidden="true">
                {entry.icon}
              </span>
            )}
            <span className="ctx-label">{entry.label}</span>
          </button>
        );
      })}
    </div>
  );
}
