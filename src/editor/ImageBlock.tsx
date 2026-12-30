import { Node, mergeAttributes } from '@tiptap/core';
import { Selection } from '@tiptap/pm/state';
import { NodeViewWrapper, ReactNodeViewRenderer, type NodeViewProps } from '@tiptap/react';
import { useLiveQuery } from 'dexie-react-hooks';
import { AlignEndVertical, AlignStartVertical, Download, ImageOff, Maximize2, Rows2, Trash2, Type, X } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { useModal } from '../components/Overlay';
import { db, getMeta } from '../lib/db';
import { saveBlob } from '../lib/files';
import { store } from '../lib/store';
import type { NoteImage } from '../lib/types';

/** With folder sync, a note can arrive before its attachments. */
export function Missing({ what }: { what: 'image' | 'file' }) {
  const syncing = useLiveQuery(() => getMeta('folderHandle').then(Boolean), []);
  return <>This {what} {syncing ? 'has not arrived yet' : 'is no longer on this device'}</>;
}

const MIN_WIDTH = 15;
const SIZES = [
  { label: 'S', name: 'Small', width: 33 },
  { label: 'M', name: 'Medium', width: 60 },
  { label: 'L', name: 'Full width', width: 100 },
];
const ALIGNS = [
  { align: 'left', name: 'Left, text beside it', icon: AlignStartVertical },
  { align: null, name: 'On its own line', icon: Rows2 },
  { align: 'right', name: 'Right, text beside it', icon: AlignEndVertical },
];
// Two images beside each other still fit on one line at this width.
const SIDE_WIDTH = 45;

export function useObjectUrl(blob?: Blob) {
  const [url, setUrl] = useState<string | null>(null);
  useEffect(() => {
    if (!blob) return;
    const next = URL.createObjectURL(blob);
    setUrl(next);
    return () => URL.revokeObjectURL(next);
  }, [blob]);
  return url;
}

/** Hosts hear when an image opens full screen, as the Android app does to hide its bars, and may close it. */
export const viewerHooks = { onChange: null as ((open: boolean) => void) | null, close: null as (() => void) | null };

/** Wheel steps as big as the PDF viewer's zoom buttons at most; trackpad pinches send small ones. */
const wheelFactor = (deltaY: number) => Math.exp(-Math.max(-20, Math.min(20, deltaY)) * 0.01);

export function Lightbox({ src, alt, close }: { src: string; alt: string; close: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const img = useRef<HTMLImageElement>(null);
  const view = useRef({ s: 1, x: 0, y: 0 });
  const closing = useRef<number | undefined>(undefined);
  useModal(ref);

  /** Scales to `to`, keeping the screen point (px, py) where it is. */
  const zoomAt = (to: number, px: number, py: number) => {
    const v = view.current;
    const r = img.current!.getBoundingClientRect();
    // Scaling is around the image's middle, which only the translation moves.
    const cx = r.left + r.width / 2 - v.x;
    const cy = r.top + r.height / 2 - v.y;
    const s = Math.max(1, Math.min(5, to));
    const k = s / v.s;
    v.x = s === 1 ? 0 : px - cx - k * (px - cx - v.x);
    v.y = s === 1 ? 0 : py - cy - k * (py - cy - v.y);
    v.s = s;
    img.current!.style.transform = `translate(${v.x}px, ${v.y}px) scale(${s})`;
  };

  useEffect(() => {
    const d = ref.current!;
    viewerHooks.onChange?.(true);
    viewerHooks.close = close;
    const wheel = (e: WheelEvent) => {
      if (!e.ctrlKey) return;
      e.preventDefault();
      zoomAt(view.current.s * wheelFactor(e.deltaY), e.clientX, e.clientY);
    };
    d.addEventListener('wheel', wheel, { passive: false });
    return () => {
      d.removeEventListener('wheel', wheel);
      clearTimeout(closing.current);
      viewerHooks.close = null;
      viewerHooks.onChange?.(false);
    };
  }, []);

  // Two fingers pinch around their middle; one drags a zoomed image. Either keeps the tap from closing.
  const points = useRef(new Map<number, { x: number; y: number }>());
  const moved = useRef(false);
  const start = useRef({ x: 0, y: 0 });
  const lastTap = useRef({ t: 0, x: 0, y: 0 });
  const onPointerMove = (e: React.PointerEvent) => {
    const pts = points.current;
    const prev = pts.get(e.pointerId);
    if (!prev) return;
    const [a, b] = [...pts.values()];
    const before = pts.size === 2 ? { d: Math.hypot(a.x - b.x, a.y - b.y), x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 } : null;
    pts.set(e.pointerId, { x: e.clientX, y: e.clientY });
    const v = view.current;
    if (before) {
      const [c, d] = [...pts.values()];
      const mid = { x: (c.x + d.x) / 2, y: (c.y + d.y) / 2 };
      v.x += mid.x - before.x;
      v.y += mid.y - before.y;
      zoomAt(v.s * (Math.hypot(c.x - d.x, c.y - d.y) / (before.d || 1)), mid.x, mid.y);
      moved.current = true;
    } else if (v.s > 1) {
      v.x += e.clientX - prev.x;
      v.y += e.clientY - prev.y;
      zoomAt(v.s, 0, 0);
      if (Math.hypot(e.clientX - start.current.x, e.clientY - start.current.y) > 8) moved.current = true;
    }
  };
  const onPointerUp = (e: React.PointerEvent) => points.current.delete(e.pointerId);

  return (
    <dialog
      ref={ref}
      className="lightbox"
      aria-label={alt || 'Image'}
      contentEditable={false}
      onCancel={(e) => {
        e.preventDefault();
        close();
      }}
      onPointerDown={(e) => {
        if (!points.current.size) {
          moved.current = false;
          start.current = { x: e.clientX, y: e.clientY };
        }
        points.current.set(e.pointerId, { x: e.clientX, y: e.clientY });
      }}
      onPointerMove={onPointerMove}
      onPointerUp={onPointerUp}
      onPointerCancel={onPointerUp}
      onClick={(e) => {
        if (moved.current) return;
        // A second tap soon after the first, near it, zooms instead of closing.
        const tap = { t: e.timeStamp, x: e.clientX, y: e.clientY };
        const prev = lastTap.current;
        lastTap.current = tap;
        if (tap.t - prev.t < 300 && Math.hypot(tap.x - prev.x, tap.y - prev.y) < 24) {
          clearTimeout(closing.current);
          lastTap.current = { t: 0, x: 0, y: 0 };
          zoomAt(view.current.s > 1 ? 1 : 2.5, tap.x, tap.y);
          return;
        }
        closing.current = window.setTimeout(close, 300);
      }}
    >
      <img ref={img} src={src} alt={alt} draggable={false} />
      {/* No autoFocus: it runs before showModal and scrolls the note to the dialog. showModal focuses this button itself. */}
      <button
        type="button"
        className="lightbox-close"
        aria-label="Close image"
        onPointerDown={(e) => e.stopPropagation()}
        onClick={(e) => {
          e.stopPropagation();
          close();
        }}
      >
        <X size={18} />
      </button>
    </dialog>
  );
}

function ImageView({ node, selected, editor, getPos, updateAttributes, deleteNode }: NodeViewProps) {
  const imageId: string = node.attrs.imageId;
  const alt: string = node.attrs.alt ?? '';
  const image = useLiveQuery(() => db.images.get(imageId), [imageId], null as NoteImage | null | undefined);
  const src = useObjectUrl(image?.blob);
  const [viewing, setViewing] = useState(false);
  const wrap = useRef<HTMLDivElement>(null);
  const width: number = node.attrs.width ?? 100;
  const align: 'left' | 'right' | null = node.attrs.align ?? null;
  const editable = editor.isEditable;

  // A tap outside the note's text drops the image's selection, and with it the toolbar, as a tap inside the text already does.
  useEffect(() => {
    if (!selected || !editable) return;
    const down = (ev: PointerEvent) => {
      if (editor.view.dom.contains(ev.target as Element)) return;
      const pos = getPos();
      if (typeof pos !== 'number') return;
      const { state } = editor.view;
      const $after = state.doc.resolve(pos + node.nodeSize);
      const next = Selection.findFrom($after, 1, true) ?? Selection.findFrom($after, -1, true);
      if (next) editor.view.dispatch(state.tr.setSelection(next));
    };
    document.addEventListener('pointerdown', down, true);
    return () => document.removeEventListener('pointerdown', down, true);
  }, [selected, editable, editor, getPos, node]);

  const startResize = (e: React.PointerEvent<HTMLElement>) => {
    e.preventDefault();
    e.stopPropagation();
    const handle = e.currentTarget;
    handle.setPointerCapture(e.pointerId);
    // Width is a share of the column. A right-floated image grows to the left.
    const column = editor.view.dom.getBoundingClientRect().width;
    const frame = handle.parentElement!.getBoundingClientRect();
    const outer = wrap.current!.parentElement!;
    let next = width;
    const move = (ev: PointerEvent) => {
      const px = align === 'right' ? frame.right - ev.clientX : ev.clientX - frame.left;
      next = Math.round(Math.max(MIN_WIDTH, Math.min(100, (px / column) * 100)));
      outer.style.setProperty('--w', `${next}%`);
    };
    const up = () => {
      handle.removeEventListener('pointermove', move);
      handle.removeEventListener('pointerup', up);
      handle.removeEventListener('pointercancel', up);
      updateAttributes({ width: next });
    };
    handle.addEventListener('pointermove', move);
    handle.addEventListener('pointerup', up);
    handle.addEventListener('pointercancel', up);
  };

  if (image === undefined) {
    return (
      <NodeViewWrapper className="image-node" data-drag-handle>
        <div className="image-missing" contentEditable={false}>
          <ImageOff size={16} /> <Missing what="image" />
        </div>
      </NodeViewWrapper>
    );
  }

  return (
    <NodeViewWrapper className="image-node" ref={wrap}>
      <figure
        className="image-frame"
        data-selected={selected && editable}
        contentEditable={false}
        data-drag-handle
        style={{ aspectRatio: image?.width && image.height ? `${image.width} / ${image.height}` : undefined }}
        onDoubleClick={() => setViewing(true)}
        onClick={() => {
          if (!editable) setViewing(true);
        }}
      >
        {src && <img src={src} alt={alt} draggable={false} />}
        {selected && editable && (
          <>
            <div className="image-tools" role="toolbar" aria-label="Image options">
              {SIZES.map((s) => (
                <button
                  key={s.label}
                  type="button"
                  className="image-size"
                  title={s.name}
                  aria-label={s.name}
                  aria-pressed={width === s.width}
                  onClick={() => updateAttributes({ width: s.width })}
                >
                  {s.label}
                </button>
              ))}
              <span className="format-sep" />
              {ALIGNS.map((a) => (
                <button
                  key={a.name}
                  type="button"
                  title={a.name}
                  aria-label={a.name}
                  aria-pressed={align === a.align}
                  onClick={() => updateAttributes({ align: a.align, ...(a.align && width > SIDE_WIDTH ? { width: SIDE_WIDTH } : {}) })}
                >
                  <a.icon size={15} />
                </button>
              ))}
              <span className="format-sep" />
              <button
                type="button"
                title="Describe image"
                aria-label="Describe image"
                data-active={Boolean(alt)}
                onClick={() =>
                  store.getState().setDialog({
                    kind: 'prompt',
                    title: 'Describe this image',
                    label: 'Description',
                    value: alt,
                    allowEmpty: true,
                    confirm: 'Save',
                    hint: 'Read aloud by screen readers, and included in search.',
                    onConfirm: (v) => updateAttributes({ alt: v.trim() }),
                  })
                }
              >
                <Type size={15} />
              </button>
              <button type="button" title="View full size" aria-label="View full size" onClick={() => setViewing(true)}>
                <Maximize2 size={15} />
              </button>
              <button
                type="button"
                title="Download"
                aria-label="Download image"
                onClick={() => image && saveBlob(image.blob, image.name)}
              >
                <Download size={15} />
              </button>
              <button type="button" title="Delete" aria-label="Delete image" onClick={deleteNode}>
                <Trash2 size={15} />
              </button>
            </div>
            <span className="image-handle" aria-hidden onPointerDown={startResize} />
          </>
        )}
      </figure>
      {viewing && src && <Lightbox src={src} alt={alt} close={() => setViewing(false)} />}
    </NodeViewWrapper>
  );
}

export const ImageBlock = Node.create({
  name: 'noteImage',
  group: 'block',
  atom: true,
  draggable: true,
  selectable: true,
  addAttributes() {
    return {
      imageId: { default: null, parseHTML: (el) => el.getAttribute('data-image-id') },
      alt: { default: '', parseHTML: (el) => el.getAttribute('data-alt') ?? '' },
      width: { default: 100, parseHTML: (el) => Number(el.getAttribute('data-width')) || 100 },
      align: { default: null, parseHTML: (el) => el.getAttribute('data-align') },
    };
  },
  parseHTML() {
    return [{ tag: 'div[data-note-image]' }];
  },
  renderHTML({ node, HTMLAttributes }) {
    return [
      'div',
      mergeAttributes(HTMLAttributes, {
        'data-note-image': '',
        'data-image-id': node.attrs.imageId,
        'data-alt': node.attrs.alt,
        'data-width': node.attrs.width,
        'data-align': node.attrs.align,
      }),
    ];
  },
  addNodeView() {
    return ReactNodeViewRenderer(ImageView, {
      // Set on the outer element, because a floated image must be a direct child of the text.
      attrs: ({ node }) => ({ 'data-align': node.attrs.align ?? 'none', style: `--w: ${node.attrs.width ?? 100}%` }),
      // The toolbar, handle and full-size view handle their own events.
      stopEvent: ({ event }) => {
        const t = event.target as HTMLElement | null;
        return Boolean(t?.closest?.('.image-tools, .image-handle, .lightbox'));
      },
    });
  },
});
