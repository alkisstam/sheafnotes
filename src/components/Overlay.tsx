import { MoreHorizontal, X } from 'lucide-react';
import { Fragment, useEffect, useId, useRef, useState, type ReactNode, type RefObject } from 'react';
import { createPortal } from 'react-dom';

export interface MenuItem {
  label: string;
  icon?: ReactNode;
  danger?: boolean;
  checked?: boolean;
  disabled?: boolean;
  /** Starts a new group, with a line above it unless it comes first. */
  group?: boolean;
  run: () => void;
}

/** Shows the dialog while mounted, then gives focus back to whatever opened it. */
export function useModal(ref: RefObject<HTMLDialogElement | null>) {
  useEffect(() => {
    const d = ref.current!;
    const opener = document.activeElement as HTMLElement | null;
    if (!d.open) d.showModal();
    // autoFocus runs while the dialog is still hidden, so the field to start in is marked instead.
    d.querySelector<HTMLElement>('[data-focus]')?.focus();
    return () => {
      d.close();
      // On a touch screen, focusing the note would bring the keyboard up.
      if (!(opener?.isContentEditable && matchMedia('(pointer: coarse)').matches)) opener?.focus({ preventScroll: true });
    };
  }, []);
}

export function Modal({ title, onClose, children, wide }: { title: string; onClose: () => void; children: ReactNode; wide?: boolean }) {
  const ref = useRef<HTMLDialogElement>(null);
  const id = useId();
  useModal(ref);
  return (
    <dialog
      ref={ref}
      className="dialog"
      aria-labelledby={id}
      data-wide={wide}
      onCancel={(e) => {
        // Also reaches here from a dialog opened over this one, and from a file picker inside it.
        if (e.target !== ref.current) return;
        e.preventDefault();
        onClose();
      }}
      onClick={(e) => {
        if (e.target === ref.current) onClose();
      }}
    >
      <div className="dialog-body">
        <header>
          <h2 id={id}>{title}</h2>
          <button type="button" className="icon-btn" aria-label="Close" onClick={onClose}><X size={16} /></button>
        </header>
        {children}
      </div>
    </dialog>
  );
}

/** A small action menu that opens from a button and stays inside the viewport. */
export function Menu({ items, label, trigger, className }: { items: MenuItem[]; label: string; trigger?: ReactNode; className?: string }) {
  const [rect, setRect] = useState<DOMRect | null>(null);
  const btn = useRef<HTMLButtonElement>(null);

  return (
    <>
      <button
        ref={btn}
        type="button"
        className={className ?? 'icon-btn'}
        aria-label={label}
        title={label}
        aria-haspopup="menu"
        aria-expanded={Boolean(rect)}
        onClick={(e) => {
          e.stopPropagation();
          setRect(rect ? null : e.currentTarget.getBoundingClientRect());
        }}
      >
        {trigger ?? <MoreHorizontal size={16} />}
      </button>
      <MenuPopup
        items={items}
        rect={rect}
        anchor={btn.current}
        onClose={() => setRect(null)}
      />
    </>
  );
}

/** The menu itself, placed below `rect` (or above when there is no room). Also used for right-click menus. */
/** `keepFocus` leaves focus (and the selection) where it was, for menus that act on a text field. */
/** `tools` are icon-only actions shown as a row above the items. */
export function MenuPopup({ items, tools, rect, anchor, keepFocus, onClose }: { items: MenuItem[]; tools?: MenuItem[]; rect: DOMRect | null; anchor?: HTMLElement | null; keepFocus?: boolean; onClose: () => void }) {
  const pop = useRef<HTMLDivElement>(null);
  const [pos, setPos] = useState<{ left: number; top: number } | null>(null);
  const closeRef = useRef(onClose);
  closeRef.current = onClose;
  const opener = useRef<HTMLElement | null>(null);
  const closeAndRefocus = () => {
    if (!keepFocus) opener.current?.focus({ preventScroll: true });
    closeRef.current();
  };

  useEffect(() => {
    if (!rect) {
      setPos(null);
      return;
    }
    const el = pop.current!;
    opener.current = anchor ?? (document.activeElement as HTMLElement | null);
    const left = Math.max(8, Math.min(rect.left, innerWidth - el.offsetWidth - 8));
    const below = rect.bottom + 4;
    const top = below + el.offsetHeight > innerHeight - 8 ? Math.max(8, rect.top - el.offsetHeight - 4) : below;
    setPos({ left, top });
    const close = (e: Event) => {
      if (!el.contains(e.target as Node) && !anchor?.contains(e.target as Node)) closeRef.current();
    };
    const key = (e: KeyboardEvent) => {
      if (e.key === 'Escape' || (e.key === 'Tab' && !keepFocus)) closeAndRefocus();
      if (!keepFocus && (e.key === 'ArrowDown' || e.key === 'ArrowUp')) {
        e.preventDefault();
        const all = [...el.querySelectorAll<HTMLButtonElement>('button:not(:disabled)')];
        const i = all.indexOf(document.activeElement as HTMLButtonElement);
        all[(i + (e.key === 'ArrowDown' ? 1 : -1) + all.length) % all.length]?.focus();
      }
    };
    document.addEventListener('pointerdown', close);
    document.addEventListener('keydown', key);
    return () => {
      document.removeEventListener('pointerdown', close);
      document.removeEventListener('keydown', key);
    };
  }, [rect, anchor, keepFocus]);

  // Focus once placed; a hidden element cannot take focus.
  useEffect(() => {
    if (pos && !keepFocus) pop.current?.querySelector<HTMLElement>('button:not(:disabled)')?.focus();
  }, [pos, keepFocus]);

  return (
    rect &&
    createPortal(
      <div ref={pop} className="menu" role="menu" style={pos ?? { visibility: 'hidden', left: 0, top: 0 }}>
        {tools && (
          <div className="menu-tools">
            {tools.map((item) => (
              <button
                key={item.label}
                type="button"
                role="menuitem"
                aria-label={item.label}
                title={item.label}
                disabled={item.disabled}
                onMouseDown={keepFocus ? (e) => e.preventDefault() : undefined}
                onClick={(e) => {
                  e.stopPropagation();
                  closeAndRefocus();
                  item.run();
                }}
              >
                {item.icon}
              </button>
            ))}
          </div>
        )}
        {items.map((item, i) => (
          <Fragment key={item.label}>
            {item.group && i > 0 && <hr />}
            <button
              type="button"
              role="menuitem"
              data-danger={item.danger}
              data-checked={item.checked}
              disabled={item.disabled}
              onMouseDown={keepFocus ? (e) => e.preventDefault() : undefined}
              onClick={(e) => {
                e.stopPropagation();
                closeAndRefocus();
                item.run();
              }}
            >
              {item.icon}
              <span>{item.label}</span>
            </button>
          </Fragment>
        ))}
      </div>,
      document.body,
    )
  );
}
