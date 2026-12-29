import { ArrowLeft, CalendarDays, CalendarRange, ChevronLeft, ChevronRight, Repeat } from 'lucide-react';
import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { patchNote, quickAddTask, saveReminder, setTaskAttrs, tickReminder } from '../lib/actions';
import { addDays, dateKey, firstDayOfWeek, longDate, parseKey, shortDate, weekDays } from '../lib/dates';
import { askToNotify } from '../lib/notify';
import { formatAt, laneItems, nextRepeat, parseAt, reminderItems, type ReminderItem } from '../lib/reminders';
import { store, useStore } from '../lib/store';
import { extractTasks } from '../lib/tasks';
import type { Note, TaskRef } from '../lib/types';
import { confirmReminder, isPast, PastTimeWarning } from './Reminders';

const SLOT_PX = 24;
const HOUR_PX = SLOT_PX * 2;
const SLOTS = Array.from({ length: 48 }, (_, i) => `${String(Math.floor(i / 2)).padStart(2, '0')}:${i % 2 ? '30' : '00'}`);
const HOURS = Array.from({ length: 24 }, (_, h) => h);
const HOLD_MS = 400;

type Mode = 'day' | 'week';
type Add = { day: string; time: string | null; minutes?: number; rect: DOMRect };
/** A pointer drag on the grid: moving or resizing an item, or sweeping out a new one. Times are minutes from midnight. */
type Drag = { kind: 'move' | 'resize' | 'create'; r?: ReminderItem; day: string; start: number; minutes: number; x0: number; y0: number; moved: boolean };

const readMode = (): Mode => {
  try {
    return localStorage.getItem('cn.agendaMode') === 'week' ? 'week' : 'day';
  } catch {
    return 'day';
  }
};

const minutes = (d: Date) => d.getHours() * 60 + d.getMinutes();
const timeLabel = (d: Date) => d.toLocaleTimeString(undefined, { hour: 'numeric', minute: '2-digit' });
const pad = (n: number) => String(n).padStart(2, '0');
const hhmm = (m: number) => `${pad(Math.floor(m / 60))}:${pad(m % 60)}`;
const snap = (m: number) => Math.round(m / 15) * 15;
const clamp = (n: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, n));
const hourLabel = (h: number) => new Date(2000, 0, 1, h).toLocaleTimeString(undefined, { hour: 'numeric' });

function useNarrow() {
  const [narrow, setNarrow] = useState(() => matchMedia('(max-width: 767px)').matches);
  useEffect(() => {
    const mq = matchMedia('(max-width: 767px)');
    const on = () => setNarrow(mq.matches);
    mq.addEventListener('change', on);
    return () => mq.removeEventListener('change', on);
  }, []);
  return narrow;
}

function openItem(r: ReminderItem) {
  const s = store.getState();
  if (r.taskId) s.editReminder({ task: { noteId: r.noteId, taskId: r.taskId } });
  else if (r.kind === 'reminder') s.editReminder({ id: r.noteId });
  else s.openNote(r.noteId);
}

/** Today's third column: a day or week time grid; clicking an empty slot adds a reminder or to-do there. */
export function Agenda({ notes }: { notes: Note[] }) {
  const day = useStore((s) => s.dailyDate);
  const [mode, setModeState] = useState<Mode>(readMode);
  const [add, setAdd] = useState<Add | null>(null);
  const [now, setNow] = useState(() => new Date());
  const scroll = useRef<HTMLDivElement>(null);
  const grid = useRef<HTMLDivElement>(null);
  const [drag, setDrag] = useState<Drag | null>(null);
  const dragged = useRef(false);
  /** A finger resting on an item: it picks the item up after HOLD_MS, unless it moves or lifts first. */
  const hold = useRef<{ timer: number; x: number; y: number } | null>(null);
  const lifted = useRef(false);
  /** The one empty slot Tab stops at; the arrow keys move it. */
  const [slot, setSlot] = useState(18);
  const narrow = useNarrow();
  const shown: Mode = narrow ? 'day' : mode;
  const weekStart = useMemo(firstDayOfWeek, []);
  const days = useMemo(() => (shown === 'week' ? weekDays(day, weekStart) : [day]), [shown, day, weekStart]);
  const today = dateKey(now);

  const setMode = (m: Mode) => {
    setModeState(m);
    try {
      localStorage.setItem('cn.agendaMode', m);
    } catch {
      /* Remembered for this session only. */
    }
  };

  const timed = useMemo(() => {
    const by = new Map<string, ReminderItem[]>();
    for (const r of reminderItems(notes)) {
      if (r.allDay) continue;
      const k = dateKey(r.at);
      if (days.includes(k)) by.set(k, [...(by.get(k) ?? []), r]);
    }
    return by;
  }, [notes, days]);

  const allDay = useMemo(() => {
    const by = new Map<string, TaskRef[]>();
    for (const n of notes) {
      if (n.trashedAt || n.archivedAt) continue;
      for (const t of extractTasks(n)) {
        if (t.due && !t.remind && days.includes(t.due)) by.set(t.due, [...(by.get(t.due) ?? []), t]);
      }
    }
    return by;
  }, [notes, days]);

  useEffect(() => {
    const id = setInterval(() => setNow(new Date()), 60_000);
    return () => clearInterval(id);
  }, []);

  useLayoutEffect(() => {
    const el = scroll.current;
    if (el) el.scrollTop = Math.max(0, (days.includes(today) ? new Date().getHours() - 1 : 8) * HOUR_PX);
    // Only when the view changes, so ticking the clock or adding an item keeps the scroll.
  }, [shown]);

  useEffect(() => {
    const el = grid.current!;
    // Once an item is picked up, the finger moves it instead of scrolling. React's own touch listeners are passive.
    const still = (e: TouchEvent) => lifted.current && e.cancelable && e.preventDefault();
    el.addEventListener('touchmove', still, { passive: false });
    return () => {
      el.removeEventListener('touchmove', still);
      if (hold.current) clearTimeout(hold.current.timer);
    };
  }, []);

  const moveSlot = (e: React.KeyboardEvent) => {
    const by = { ArrowUp: -1, ArrowDown: 1, ArrowLeft: -SLOTS.length, ArrowRight: SLOTS.length }[e.key];
    if (!by || !(e.target as HTMLElement).matches('.agenda-slot')) return;
    e.preventDefault();
    const all = [...grid.current!.querySelectorAll<HTMLElement>('.agenda-slot')];
    all[all.indexOf(e.target as HTMLElement) + by]?.focus();
  };
  const pointMinute = (y: number) => ((y - grid.current!.getBoundingClientRect().top) * 60) / HOUR_PX;
  const pointDay = (x: number) => {
    const rect = grid.current!.getBoundingClientRect();
    const gutter = (grid.current!.firstElementChild as HTMLElement).offsetWidth;
    return days[clamp(Math.floor(((x - rect.left - gutter) * days.length) / (rect.width - gutter)), 0, days.length - 1)];
  };
  const letGo = () => {
    if (hold.current) clearTimeout(hold.current.timer);
    hold.current = null;
    lifted.current = false;
  };
  const abort = () => {
    letGo();
    setDrag(null);
  };
  const begin = (e: React.PointerEvent, d: Drag) => {
    if (e.button !== 0) return;
    e.stopPropagation();
    if (e.pointerType === 'touch') {
      letGo();
      dragged.current = false;
      const timer = window.setTimeout(() => {
        hold.current = null;
        lifted.current = true;
        setDrag(d);
      }, HOLD_MS);
      hold.current = { timer, x: e.clientX, y: e.clientY };
      return;
    }
    e.currentTarget.setPointerCapture(e.pointerId);
    dragged.current = false;
    setDrag(d);
  };
  const follow = (e: React.PointerEvent) => {
    if (hold.current && Math.hypot(e.clientX - hold.current.x, e.clientY - hold.current.y) > 8) letGo();
    if (!drag) return;
    const moved = drag.moved || Math.abs(e.clientX - drag.x0) > 4 || Math.abs(e.clientY - drag.y0) > 4;
    if (!moved) return;
    const dm = pointMinute(e.clientY) - pointMinute(drag.y0);
    const r = drag.r;
    if (drag.kind === 'move' && r) {
      const start = clamp(snap(minutes(r.at) + dm), 0, 1440 - Math.min(r.minutes, 1440 - 15));
      setDrag({ ...drag, moved, start, day: shown === 'week' ? pointDay(e.clientX) : drag.day });
    } else if (drag.kind === 'resize' && r) {
      setDrag({ ...drag, moved, minutes: clamp(snap(r.minutes + dm), 15, 1440 - drag.start) });
    } else if (drag.kind === 'create') {
      setDrag({ ...drag, moved, minutes: clamp(Math.ceil(pointMinute(e.clientY) / 15) * 15 - drag.start, 30, 1440 - drag.start) });
    }
  };
  const finish = (e: React.PointerEvent) => {
    const d = drag;
    abort();
    if (!d) return;
    // Pointer capture keeps the click from reaching the slot or item, so a plain click is handled here.
    if (!d.moved) {
      if (d.kind === 'move' && d.r) openItem(d.r);
      if (d.kind === 'create') {
        const col = e.currentTarget.getBoundingClientRect();
        const top = grid.current!.getBoundingClientRect().top + (d.start * HOUR_PX) / 60;
        setAdd({ day: d.day, time: hhmm(d.start), rect: new DOMRect(col.left, top, col.width, SLOT_PX) });
      }
      return;
    }
    dragged.current = true;
    const r = d.r;
    if (d.kind === 'create') {
      setAdd({ day: d.day, time: hhmm(d.start), minutes: d.minutes, rect: new DOMRect(e.clientX, e.clientY, 0, 0) });
    } else if (r && d.kind === 'move') {
      const at = parseAt(`${d.day}T${hhmm(d.start)}`)!;
      const late = !r.done && isPast(at);
      const rings = late && r.repeat ? nextRepeat(at, r.repeat, new Date()) : at;
      if (r.taskId) void setTaskAttrs(r.noteId, r.taskId, { due: d.day, remind: hhmm(d.start) });
      else void patchNote(r.noteId, { remindAt: formatAt(rings) });
      if (late) confirmReminder(rings);
    } else if (r) {
      if (r.taskId) void setTaskAttrs(r.noteId, r.taskId, { minutes: d.minutes });
      else void patchNote(r.noteId, { minutes: d.minutes });
    }
  };
  /** A column's items, with the one being dragged shown where it would land. Its first column keeps it too: the finger's events go there. */
  const columnItems = (d: string) => {
    const list = (timed.get(d) ?? []).filter((r) => !(drag?.moved && drag.r?.key === r.key && drag.day === d));
    if (drag?.moved && drag.r && drag.day === d) {
      const at = parseKey(d);
      at.setMinutes(drag.start);
      list.push({ ...drag.r, at, minutes: drag.minutes });
    }
    return list;
  };

  const shift = (by: number) => store.getState().setDailyDate(addDays(day, by * (shown === 'week' ? 7 : 1)));
  const range = shown === 'week' ? `${shortDate(days[0])} – ${shortDate(days[6])}` : longDate(day);

  return (
    <>
      <header className="doc-bar agenda-bar">
        <button type="button" className="icon-btn phone-only" aria-label="Back to list" onClick={() => store.getState().setPane('list')}>
          <ArrowLeft size={18} />
        </button>
        <button type="button" className="icon-btn" aria-label={`Previous ${shown}`} onClick={() => shift(-1)}><ChevronLeft size={16} /></button>
        <button type="button" className="icon-btn" aria-label={`Next ${shown}`} onClick={() => shift(1)}><ChevronRight size={16} /></button>
        <strong className="agenda-range">{range}</strong>
        {!days.includes(today) && <button type="button" className="link-btn" onClick={() => store.getState().setDailyDate(today)}>Today</button>}
        <span className="doc-spacer" />
        {!narrow && (
          <button
            type="button"
            className="icon-btn"
            aria-label={shown === 'day' ? 'Week view' : 'Day view'}
            title={shown === 'day' ? 'Week view' : 'Day view'}
            onClick={() => setMode(shown === 'day' ? 'week' : 'day')}
          >
            {shown === 'day' ? <CalendarRange size={16} /> : <CalendarDays size={16} />}
          </button>
        )}
      </header>
      <div className="agenda" data-mode={shown} style={{ '--days': days.length } as React.CSSProperties}>
        {shown === 'week' && (
          <div className="agenda-row agenda-heads">
            <span className="agenda-gutter" />
            {days.map((d) => (
              <button
                key={d}
                type="button"
                className="agenda-head"
                data-today={d === today}
                aria-label={`Show ${longDate(d)}`}
                onClick={() => {
                  store.getState().setDailyDate(d);
                  setMode('day');
                }}
              >
                <small>{parseKey(d).toLocaleDateString(undefined, { weekday: 'short' })}</small>
                <strong>{parseKey(d).getDate()}</strong>
              </button>
            ))}
          </div>
        )}
        <div className="agenda-row agenda-allday">
          <span className="agenda-gutter">All day</span>
          {days.map((d) => (
            <div key={d} className="agenda-allday-cell">
              <button
                type="button"
                className="agenda-allday-add"
                aria-label={`Add to-do on ${longDate(d)}`}
                onClick={(e) => setAdd({ day: d, time: null, rect: e.currentTarget.getBoundingClientRect() })}
              />
              {(allDay.get(d) ?? []).map((t) => (
                <div key={t.noteId + t.id} className="agenda-item" data-done={t.done}>
                  <label className="task-check round">
                    <input type="checkbox" checked={t.done} aria-label={`Mark "${t.text}" ${t.done ? 'not done' : 'done'}`} onChange={() => void setTaskAttrs(t.noteId, t.id, { checked: !t.done })} />
                    <span className="task-box" />
                  </label>
                  <button type="button" title={t.text} onClick={() => store.getState().editReminder({ task: { noteId: t.noteId, taskId: t.id } })}><span>{t.text || 'Untitled'}</span></button>
                </div>
              ))}
            </div>
          ))}
        </div>
        <div ref={scroll} className="agenda-scroll">
          <div ref={grid} className="agenda-row agenda-grid" data-dragging={Boolean(drag?.moved)} onKeyDown={moveSlot}>
            <div className="agenda-gutter agenda-hours">
              {HOURS.map((h) => <span key={h} style={{ top: h * HOUR_PX }}>{h ? hourLabel(h) : ''}</span>)}
            </div>
            {days.map((d, col) => (
              <div
                key={d}
                className="agenda-col"
                data-today={d === today}
                onPointerDown={(e) => {
                  if (e.pointerType === 'touch') return;
                  const start = Math.floor(pointMinute(e.clientY) / 30) * 30;
                  begin(e, { kind: 'create', day: d, start, minutes: 30, x0: e.clientX, y0: e.clientY, moved: false });
                }}
                onPointerMove={follow}
                onPointerUp={finish}
                onPointerCancel={abort}
              >
                {SLOTS.map((time, row) => (
                  <button
                    key={time}
                    type="button"
                    className="agenda-slot"
                    aria-label={`Add at ${time}, ${longDate(d)}`}
                    tabIndex={col * SLOTS.length + row === slot % (days.length * SLOTS.length) ? 0 : -1}
                    onFocus={() => setSlot(col * SLOTS.length + row)}
                    onClick={(e) => !dragged.current && setAdd({ day: d, time, rect: e.currentTarget.getBoundingClientRect() })}
                  />
                ))}
                {drag?.kind === 'create' && drag.moved && drag.day === d && (
                  <span className="agenda-select" style={{ top: (drag.start * HOUR_PX) / 60, height: (drag.minutes * HOUR_PX) / 60 }}>
                    {timeLabel(new Date(2000, 0, 1, 0, drag.start))} – {timeLabel(new Date(2000, 0, 1, 0, drag.start + drag.minutes))}
                  </span>
                )}
                {laneItems(columnItems(d)).map(({ item: r, lane, lanes }) => (
                  <div
                    key={r.key}
                    className="agenda-item agenda-event"
                    data-done={r.done}
                    data-tall={r.minutes > 30}
                    data-active={drag?.r?.key === r.key && (drag.moved || lifted.current)}
                    style={{
                      top: (minutes(r.at) * HOUR_PX) / 60,
                      height: Math.max(SLOT_PX, (r.minutes * HOUR_PX) / 60) - 2,
                      left: `${(lane / lanes) * 100}%`,
                      width: `${100 / lanes}%`,
                      opacity: drag?.moved && drag.r?.key === r.key && drag.day !== d ? 0.4 : undefined,
                    }}
                    onContextMenu={(e) => (hold.current || lifted.current) && e.preventDefault()}
                    onPointerDown={(e) => {
                      if ((e.target as HTMLElement).closest('.task-check')) return e.stopPropagation();
                      begin(e, { kind: 'move', r, day: d, start: minutes(r.at), minutes: r.minutes, x0: e.clientX, y0: e.clientY, moved: false });
                    }}
                    onPointerMove={follow}
                    onPointerUp={finish}
                    onPointerCancel={abort}
                  >
                    <label className="task-check round">
                      <input type="checkbox" checked={r.done} aria-label={`Mark "${r.title}" ${r.done ? 'not done' : 'done'}`} onChange={() => void tickReminder(r)} />
                      <span className="task-box" />
                    </label>
                    <button type="button" title={`${r.title}, ${timeLabel(r.at)}`} onClick={() => !dragged.current && openItem(r)}>
                      <span>{r.title}</span>
                      <small>
                        {timeLabel(r.at)}
                        {r.minutes > 30 && ` – ${timeLabel(new Date(+r.at + r.minutes * 60_000))}`}
                        {r.repeat && <Repeat size={10} aria-label={`Repeats ${r.repeat}`} />}
                      </small>
                    </button>
                    <span
                      className="agenda-resize"
                      aria-hidden
                      onPointerDown={(e) => begin(e, { kind: 'resize', r, day: d, start: minutes(r.at), minutes: r.minutes, x0: e.clientX, y0: e.clientY, moved: false })}
                      onPointerMove={follow}
                      onPointerUp={finish}
                      onPointerCancel={abort}
                    />
                  </div>
                ))}
                {d === today && <span className="agenda-now" style={{ top: (minutes(now) * HOUR_PX) / 60 }} aria-hidden />}
              </div>
            ))}
          </div>
        </div>
      </div>
      {add && <AddPopover key={`${add.day}${add.time}`} add={add} onClose={() => setAdd(null)} />}
    </>
  );
}

/** Quick add at a slot: a title, then Reminder or To-do. More opens the full reminder form. */
function AddPopover({ add, onClose }: { add: Add; onClose: () => void }) {
  const pop = useRef<HTMLFormElement>(null);
  const [pos, setPos] = useState<{ left: number; top: number } | null>(null);
  const [title, setTitle] = useState('');
  const [kind, setKind] = useState<'reminder' | 'todo'>(add.time ? 'reminder' : 'todo');
  const closeRef = useRef(onClose);
  const [opener] = useState(() => document.activeElement as HTMLElement | null);
  closeRef.current = onClose;
  // A reminder needs a time; from the all-day row it gets 09:00.
  const at = `${add.day}T${add.time ?? '09:00'}`;
  const rings = kind === 'reminder' || add.time ? parseAt(at) : null;

  useLayoutEffect(() => {
    const el = pop.current!;
    const left = Math.max(8, Math.min(add.rect.left, innerWidth - el.offsetWidth - 8));
    const below = add.rect.bottom + 4;
    setPos({ left, top: below + el.offsetHeight > innerHeight - 8 ? Math.max(8, add.rect.top - el.offsetHeight - 4) : below });
    const close = (e: Event) => !el.contains(e.target as Node) && closeRef.current();
    const key = (e: KeyboardEvent) => e.key === 'Escape' && closeRef.current();
    document.addEventListener('pointerdown', close);
    document.addEventListener('keydown', key);
    return () => {
      document.removeEventListener('pointerdown', close);
      document.removeEventListener('keydown', key);
      if (el.contains(document.activeElement)) opener?.focus({ preventScroll: true });
    };
  }, [add]);

  // Focus once placed; a hidden element cannot take focus.
  useEffect(() => {
    if (pos) pop.current?.querySelector('input')?.focus();
  }, [pos]);

  const save = () => {
    const text = title.trim();
    if (!text) return;
    if (rings) askToNotify();
    if (kind === 'reminder') void saveReminder({}, { title: text, at, repeat: null, favorite: false, noteRef: null, todos: [], images: [], minutes: add.minutes });
    else void quickAddTask(text, add.day, add.day, add.time, add.minutes ?? null);
    if (rings) confirmReminder(rings);
    onClose();
  };

  return createPortal(
    <form
      ref={pop}
      className="agenda-add"
      style={pos ?? { visibility: 'hidden', left: 0, top: 0 }}
      onSubmit={(e) => {
        e.preventDefault();
        save();
      }}
    >
      <span className="agenda-add-when">
        {shortDate(add.day)} · {kind === 'todo' && !add.time ? 'All day' : timeLabel(parseAt(at)!)}
        {add.minutes && ` – ${timeLabel(new Date(+parseAt(at)! + add.minutes * 60_000))}`}
      </span>
      <input value={title} placeholder={kind === 'reminder' ? 'Reminder' : 'To-do'} aria-label="Title" onChange={(e) => setTitle(e.target.value)} />
      <div className="agenda-add-kind" role="group" aria-label="Kind">
        {(['reminder', 'todo'] as const).map((k) => (
          <button key={k} type="button" aria-pressed={kind === k} onClick={() => setKind(k)}>{k === 'reminder' ? 'Reminder' : 'To-do'}</button>
        ))}
      </div>
      {rings && isPast(rings) && <PastTimeWarning />}
      <div className="agenda-add-actions">
        <button
          type="button"
          className="link-btn"
          onClick={() => {
            onClose();
            store.getState().editReminder({ at, title: title.trim() || undefined, minutes: add.minutes });
          }}
        >
          More…
        </button>
        <button type="submit" className="btn primary" disabled={!title.trim()}>Add</button>
      </div>
    </form>,
    document.body,
  );
}
