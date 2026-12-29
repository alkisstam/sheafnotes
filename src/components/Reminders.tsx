import { Bell, CalendarDays, CircleCheck, Clock, FileText, Hourglass, ImagePlus, ListPlus, Pencil, Plus, Repeat, SquareCheck, Star, Trash2, X } from 'lucide-react';
import { useLiveQuery } from 'dexie-react-hooks';
import { useEffect, useRef, useState } from 'react';
import { Lightbox, useObjectUrl } from '../editor/ImageBlock';
import { db } from '../lib/db';
import { deleteReminder, saveReminder, setReminderDone, patchNote, tickReminder, setTaskAttrs, trashNotes } from '../lib/actions';
import { addDays, dateKey, dueLabel, firstDayOfWeek } from '../lib/dates';
import { importImage, looksLikeImage } from '../lib/images';
import { askToNotify } from '../lib/notify';
import { formatAt, isLate, nextRepeat, parseAt, scheduledSections, taskAt, topImages, type ReminderGroups, type ReminderItem } from '../lib/reminders';
import { store, useStore, type ReminderEdit } from '../lib/store';
import { extractTasks } from '../lib/tasks';
import type { Note } from '../lib/types';
import { Calendar } from './Calendar';
import { Menu, MenuPopup, useModal, type MenuItem } from './Overlay';

export const REPEATS: [string | null, string][] = [[null, "Don't repeat"], ['daily', 'Daily'], ['weekly', 'Weekly'], ['monthly', 'Monthly'], ['yearly', 'Yearly']];

const LENGTHS = [15, 30, 45, 60, 90, 120, 180, 240, 480];
const lengthLabel = (m: number) => [m >= 60 && `${Math.floor(m / 60)} h`, m % 60 > 0 && `${m % 60} min`].filter(Boolean).join(' ');

const timeLabel = (d: Date) => d.toLocaleTimeString(undefined, { hour: 'numeric', minute: '2-digit' });
export const atLabel = (d: Date) => `${dueLabel(formatAt(d).slice(0, 10))} ${timeLabel(d)}`;

export const isPast = (at: Date) => at <= new Date();

/** Goes beside a picked reminder time that [isPast]. */
export const PastTimeWarning = () => <span className="past-time" role="alert">This time has passed, so it won't ring.</span>;

export const confirmReminder = (at: Date) =>
  store.getState().showToast({ message: isPast(at) ? "Saved. That time has passed, so it won't ring." : `Reminder set: ${atLabel(at)}` });

export type ReminderTab = 'today' | 'scheduled' | 'completed';

/** A note attached to a reminder. [compact] in the list, with a preview in the editor; [onRemove] detaches it. */
function NoteCard({ note, compact, onRemove }: { note: Note; compact?: boolean; onRemove?: () => void }) {
  return (
    <span className="reminder-note" data-compact={compact}>
      <button
        type="button"
        className="reminder-note-main"
        title="Open note"
        onClick={(e) => {
          e.stopPropagation();
          store.getState().openNote(note.id);
        }}
      >
        <span className="reminder-note-icon"><FileText size={compact ? 12 : 15} /></span>
        <span className="reminder-note-text">
          <strong>{note.title.trim() || 'Untitled'}</strong>
          {!compact && note.text.trim() && <small>{note.text.replace(/\n/g, ' ').slice(0, 200)}</small>}
        </span>
      </button>
      {onRemove && (
        <button type="button" className="icon-btn small reminder-note-remove" aria-label="Detach note" title="Detach note" onClick={onRemove}>
          <X size={13} />
        </button>
      )}
    </span>
  );
}

/** A reminder picture as a thumbnail; clicking it opens it full screen. */
function ReminderImage({ id, onRemove }: { id: string; onRemove?: () => void }) {
  const image = useLiveQuery(() => db.images.get(id), [id]);
  const url = useObjectUrl(image?.blob);
  const [open, setOpen] = useState(false);
  if (!url) return null;
  return (
    <span className="reminder-image-wrap">
      <button
        type="button"
        className="reminder-image"
        aria-label={`Open ${image?.name ?? 'image'}`}
        onClick={(e) => {
          e.stopPropagation();
          setOpen(true);
        }}
      >
        <img src={url} alt="" draggable={false} />
      </button>
      {onRemove && (
        <button type="button" className="icon-btn small reminder-image-remove" aria-label="Remove image" title="Remove image" onClick={onRemove}>
          <X size={12} />
        </button>
      )}
      {/* Inside the row and the form in React's tree, so its clicks and keys must not reach them. */}
      {open && (
        <span onClick={(e) => e.stopPropagation()} onKeyDown={(e) => e.stopPropagation()}>
          <Lightbox src={url} alt={image?.name ?? ''} close={() => setOpen(false)} />
        </span>
      )}
    </span>
  );
}

function ReminderImages({ ids, big, onRemove }: { ids: string[]; big?: boolean; onRemove?: (id: string) => void }) {
  if (!ids.length) return null;
  return (
    <span className="reminder-images" data-big={big}>
      {(big ? ids : ids.slice(0, 4)).map((id) => <ReminderImage key={id} id={id} onRemove={onRemove && (() => onRemove(id))} />)}
    </span>
  );
}

type RowSelect = { selecting: boolean; ticked: boolean; onSelect: () => void; onToggle: () => void };

const NO_SELECT: RowSelect = { selecting: false, ticked: false, onSelect: () => {}, onToggle: () => {} };

export function ReminderRow({ r, active, sel: given }: { r: ReminderItem; active: boolean; sel?: RowSelect }) {
  const sel = given ?? NO_SELECT;
  const [ctx, setCtx] = useState<DOMRect | null>(null);
  const items: MenuItem[] = [
    ...(given ? [{ label: 'Select', icon: <SquareCheck size={14} />, run: sel.onSelect }] : []),
    { label: r.done ? 'Restore' : 'Complete', icon: <CircleCheck size={14} />, run: () => void setReminderDone(r, !r.done) },
    // To-dos have no favorite flag of their own.
    ...(r.taskId ? [] : [{ label: r.favorite ? 'Unfavorite' : 'Favorite', icon: <Star size={14} />, run: () => void patchNote(r.noteId, { favorite: !r.favorite }) }]),
    // Without its reminder, a to-do stays listed on its day.
    ...(r.allDay ? [] : [{ label: r.taskId ? 'Remove reminder' : 'Delete', icon: <Trash2 size={14} />, danger: true, run: () => confirmDelete([r]) }]),
  ];
  const open = () => {
    if (sel.selecting) return sel.onToggle();
    const s = store.getState();
    if (r.taskId) s.editReminder({ task: { noteId: r.noteId, taskId: r.taskId } });
    else if (r.kind === 'reminder') s.editReminder({ id: r.noteId });
    else s.openNote(r.noteId);
  };
  return (
    <div
      className="reminder-row"
      data-done={r.done}
      data-active={active || sel.ticked}
      onContextMenu={(e) => {
        e.preventDefault();
        if (!sel.selecting) setCtx(new DOMRect(e.clientX, e.clientY, 0, 0));
      }}
    >
      <label className="task-check round">
        {sel.selecting ? (
          <input type="checkbox" checked={sel.ticked} aria-label={`Select "${r.title}"`} onChange={sel.onToggle} />
        ) : (
          <input type="checkbox" checked={r.done} aria-label={`Mark "${r.title}" ${r.done ? 'not done' : 'done'}`} onChange={() => void tickReminder(r)} />
        )}
        <span className="task-box" />
      </label>
      {/* The button's click, by mouse or keyboard, bubbles here; the rest of the row takes the mouse only. */}
      <div className="reminder-row-main" onClick={open}>
        <button type="button" className="reminder-row-open">
          <span className="reminder-row-title">{r.title}{r.favorite && <Star size={12} className="reminder-fav" />}</span>
          <span className="reminder-row-meta" data-late={isLate(r, new Date())}>
            {isLate(r, new Date()) && 'Overdue · '}{r.allDay ? dueLabel(dateKey(r.at)) : atLabel(r.at)}
            {r.repeat && <Repeat size={11} aria-label={`Repeats ${r.repeat}`} />}
          </span>
        </button>
        <ReminderImages ids={r.images} />
        {r.ref && <NoteCard note={r.ref} compact />}
      </div>
      {!sel.selecting && <span className="reminder-row-actions"><Menu label={`Actions for ${r.title}`} className="icon-btn small" items={items} /></span>}
      <MenuPopup items={items} rect={ctx} onClose={() => setCtx(null)} />
    </div>
  );
}

function confirmDelete(rs: ReminderItem[], then?: () => void) {
  const verb = rs.every((r) => r.taskId) ? 'Remove' : 'Delete';
  store.getState().setDialog({
    kind: 'confirm',
    title: rs.length > 1 ? `${verb} ${rs.length} reminders?` : `${verb} reminder?`,
    confirm: verb,
    danger: true,
    onConfirm: () => {
      void (async () => { for (const r of rs) await deleteReminder(r); })();
      then?.();
    },
  });
}

function ReminderSelectBar({ picked, all, set }: { picked: ReminderItem[]; all: ReminderItem[]; set: (keys: string[] | null) => void }) {
  const allDone = picked.length > 0 && picked.every((r) => r.done);
  const favable = picked.filter((r) => !r.taskId);
  const allFav = favable.length > 0 && favable.every((r) => r.favorite);
  // A to-do with only a date has no reminder to delete.
  const deletable = picked.filter((r) => !r.allDay);
  const allOn = picked.length === all.length && all.length > 0;
  const done = () => set(null);
  const actions: { label: string; icon: React.ReactNode; run: () => void; off?: boolean }[] = [
    { label: allDone ? 'Restore' : 'Complete', icon: <CircleCheck size={15} />, run: () => { void (async () => { for (const r of picked) await setReminderDone(r, !allDone); })(); done(); } },
    { label: allFav ? 'Unfavorite' : 'Favorite', icon: <Star size={15} fill={allFav ? 'currentColor' : 'none'} />, off: !favable.length, run: () => { void (async () => { for (const r of favable) await patchNote(r.noteId, { favorite: !allFav }); })(); done(); } },
    { label: 'Delete', icon: <Trash2 size={15} />, off: !deletable.length, run: () => confirmDelete(deletable, done) },
  ];
  return (
    <div className="select-bar" role="toolbar" aria-label="Selected reminders">
      <div className="select-bar-top">
        <strong>{picked.length} selected</strong>
        <button type="button" className="link-btn" onClick={() => set(allOn ? [] : all.map((r) => r.key))}>{allOn ? 'Deselect all' : 'Select all'}</button>
        <button type="button" className="link-btn" onClick={done}>Cancel</button>
      </div>
      <div className="select-bar-actions">
        {actions.map((a) => (
          <button key={a.label} type="button" className="icon-btn small" aria-label={a.label} title={a.label} disabled={!picked.length || a.off} onClick={a.run}>{a.icon}</button>
        ))}
      </div>
    </div>
  );
}

const TILES: [ReminderTab, string, React.ReactNode][] = [
  ['today', 'Today', <CalendarDays size={15} />],
  ['scheduled', 'Scheduled', <Clock size={15} />],
  ['completed', 'Completed', <CircleCheck size={15} />],
];

/** Today, Scheduled and Completed as three tiles; picking the shown one again hides its list. */
export function ReminderTiles({ groups, tab, onTab }: { groups: ReminderGroups; tab: ReminderTab | null; onTab: (tab: ReminderTab | null) => void }) {
  return (
    <div className="reminder-tiles" role="group" aria-label="Reminders">
      {TILES.map(([key, label, icon]) => (
        <button key={key} type="button" aria-pressed={tab === key} onClick={() => onTab(tab === key ? null : key)}>
          {icon}
          <strong>{groups[key].length}</strong>
          <span>{label}</span>
        </button>
      ))}
    </div>
  );
}

/** The picked group's reminders, with their own select mode. */
export function ReminderGroupList({ list, tab }: { list: ReminderItem[]; tab: ReminderTab }) {
  const [selected, setSelected] = useState<string[] | null>(null);
  const editing = useStore((s) => s.reminder);
  const activeKey = editing?.task ? editing.task.noteId + editing.task.taskId : editing?.id;
  useEffect(() => setSelected(null), [tab]);
  return (
    <>
      {selected && <ReminderSelectBar picked={list.filter((r) => selected.includes(r.key))} all={list} set={setSelected} />}
      {list.length ? (
        (tab === 'scheduled' ? scheduledSections(list, new Date(), firstDayOfWeek()) : [['', list] as const]).map(([name, rows]) => (
          <section key={name} className="task-group">
            {name && <h3>{name}<span>{rows.length}</span></h3>}
            {rows.map((r) => (
              <ReminderRow
                key={r.key}
                r={r}
                active={r.key === activeKey}
                sel={{
                  selecting: selected !== null,
                  ticked: Boolean(selected?.includes(r.key)),
                  onSelect: () => setSelected([r.key]),
                  onToggle: () => setSelected((s) => (s?.includes(r.key) ? s.filter((k) => k !== r.key) : [...(s ?? []), r.key])),
                }}
              />
            ))}
          </section>
        ))
      ) : (
        <div className="empty">
          <strong>{tab === 'scheduled' ? 'Nothing scheduled' : tab === 'completed' ? 'No completed reminders' : 'Nothing due today'}</strong>
          {tab !== 'completed' && (
            <button type="button" className="btn" onClick={() => store.getState().editReminder({})}><Plus size={14} /> New reminder</button>
          )}
        </div>
      )}
    </>
  );
}

type Todo = { id: string; text: string; done: boolean };

const HOURS = Array.from({ length: 24 }, (_, h) => h);
const MINUTES = Array.from({ length: 12 }, (_, i) => i * 5);

/** Hours, then minutes in fives; picking a minute closes it. A time set elsewhere to another minute stays as it is. */
function TimePicker({ value, onPick }: { value: string; onPick: (time: string, done: boolean) => void }) {
  const [h, m] = value.split(':').map(Number);
  const hourLabel = (hour: number) => new Date(2000, 0, 1, hour).toLocaleTimeString(undefined, { hour: 'numeric' });
  return (
    <div className="time-picker">
      <span className="time-picker-head">Hour</span>
      <div className="time-grid">
        {HOURS.map((hour) => (
          <button key={hour} type="button" data-selected={hour === h} onClick={() => onPick(`${pad2(hour)}:${pad2(m)}`, false)}>{hourLabel(hour)}</button>
        ))}
      </div>
      <span className="time-picker-head">Minute</span>
      <div className="time-grid">
        {MINUTES.map((min) => (
          <button key={min} type="button" data-selected={min === m} onClick={() => onPick(`${pad2(h)}:${pad2(min)}`, true)}>:{pad2(min)}</button>
        ))}
      </div>
    </div>
  );
}

const pad2 = (n: number) => String(n).padStart(2, '0');

/** An existing reminder opens to view; Edit switches to the form, Cancel goes back with the changes dropped, and Save closes the pop-up. */
export function ReminderEditor({ edit, notes }: { edit: ReminderEdit; notes: Note[] }) {
  const [existing] = useState(() => {
    if (edit.id) return true;
    const owner = edit.task && notes.find((n) => n.id === edit.task!.noteId);
    return Boolean(owner && extractTasks(owner).find((t) => t.id === edit.task!.taskId)?.remind);
  });
  const [editing, setEditing] = useState(!existing);
  const [rev, setRev] = useState(0);
  return (
    <ReminderForm
      key={rev}
      edit={edit}
      notes={notes}
      editing={editing}
      onEdit={existing ? (on, drop) => { setEditing(on); if (drop) setRev(rev + 1); } : null}
    />
  );
}

/** The reminder editor as a pop-up over whatever is open. */
export function ReminderDialog({ edit, notes }: { edit: ReminderEdit; notes: Note[] }) {
  const ref = useRef<HTMLDialogElement>(null);
  useModal(ref);
  return (
    <dialog
      ref={ref}
      className="dialog reminder-dialog"
      aria-label={edit.task ? 'To-do reminder' : edit.id ? 'Reminder' : 'New reminder'}
      onCancel={(e) => {
        // An image opened inside is a dialog of its own; its Escape closes only it.
        if (e.target !== e.currentTarget) return;
        e.preventDefault();
        store.getState().editReminder(null);
      }}
      onClick={(e) => e.target === ref.current && store.getState().editReminder(null)}
    >
      <ReminderEditor edit={edit} notes={notes} />
    </dialog>
  );
}

/** Adds or edits a reminder: title, attached note, to-dos, date, time and repeat; or a to-do's own date and time. */
function ReminderForm({ edit, notes, editing, onEdit }: { edit: ReminderEdit; notes: Note[]; editing: boolean; onEdit: ((on: boolean, drop?: boolean) => void) | null }) {
  // Read once, so a sync landing mid-edit doesn't replace what is being typed.
  const [init] = useState(() => {
    const note = edit.id ? notes.find((n) => n.id === edit.id) : undefined;
    const owner = edit.task ? notes.find((n) => n.id === edit.task!.noteId) : undefined;
    const todo = owner && extractTasks(owner).find((t) => t.id === edit.task!.taskId);
    const next = new Date();
    next.setHours(next.getHours() + 1, 0, 0, 0);
    const dueDay = todo?.due ? parseAt(`${todo.due}T${formatAt(next).slice(11)}`) : null;
    const at = parseAt(note?.remindAt) ?? (todo && taskAt(todo)) ?? dueDay ?? parseAt(edit.at) ?? next;
    const todos: Todo[] = note
      ? extractTasks({ ...note, content: { type: 'doc', content: (note.content.content ?? []).filter((b) => b.type === 'taskList') } }).map((t) => ({ id: t.id, text: t.text, done: t.done }))
      : [];
    const ref = edit.task?.noteId ?? note?.noteRef ?? edit.attach ?? null;
    const refNote = notes.find((n) => n.id === ref);
    return { note, todo, at, todos, ref, minutes: note?.minutes || todo?.minutes || edit.minutes || 30, title: note?.title ?? todo?.text ?? refNote?.title ?? edit.title ?? '' };
  });
  const [title, setTitle] = useState(init.title);
  const [ref, setRef] = useState(init.ref);
  const [todos, setTodos] = useState(init.todos);
  const [images, setImages] = useState(() => (init.note ? topImages(init.note) : []));
  const fileRef = useRef<HTMLInputElement>(null);
  const [day, setDay] = useState(formatAt(init.at).slice(0, 10));
  const [time, setTime] = useState(formatAt(init.at).slice(11));
  const [repeat, setRepeat] = useState<string | null>(init.note?.repeat ?? null);
  const [length, setLength] = useState(init.minutes);
  const [favorite, setFavorite] = useState(Boolean(init.note?.favorite));
  // One picker open at a time, as on the phone.
  const [open, setOpen] = useState<'date' | 'time' | null>(null);
  const [focusTodo, setFocusTodo] = useState<string | null>(null);
  const titleRef = useRef<HTMLInputElement>(null);
  const refNote = notes.find((n) => n.id === ref && !n.trashedAt);
  const isTask = Boolean(edit.task);
  const ro = !editing;
  const live = notes.find((n) => n.id === (edit.task?.noteId ?? edit.id));
  const liveTodo = isTask && live ? extractTasks(live).find((t) => t.id === edit.task!.taskId) : undefined;
  const was = isTask ? liveTodo && taskAt(liveTodo) : parseAt(live?.remindAt);
  const chosen = parseAt(`${day}T${time}`) ?? init.at;
  // A completed reminder keeps its old time without a warning.
  const kept = Boolean(isTask ? liveTodo?.done : live?.doneAt) && +chosen === +(was ?? 0);
  const past = isPast(chosen) && !kept;

  useEffect(() => {
    if (!edit.id && !edit.task && !edit.attach) titleRef.current?.focus();
  }, [edit]);
  useEffect(() => {
    if (focusTodo) (document.querySelector(`[data-todo="${focusTodo}"]`) as HTMLInputElement | null)?.focus();
  }, [focusTodo]);

  // The to-do was deleted meanwhile.
  if (isTask && !init.todo) return <div className="empty"><strong>That to-do no longer exists</strong></div>;

  const close = () => {
    const s = store.getState();
    s.editReminder(null);
    if (s.noteId === edit.id) s.openNote(null);
  };
  const cancel = () => (onEdit ? onEdit(false, true) : close());
  const save = () => {
    if (!title.trim()) return;
    askToNotify();
    const rings = repeat && isPast(chosen) && !kept ? nextRepeat(chosen, repeat, new Date()) : chosen;
    const at = formatAt(rings);
    if (+rings !== +(was ?? 0)) confirmReminder(rings);
    void saveReminder(edit, { title: title.trim(), at, repeat, favorite, noteRef: ref, todos, images, minutes: length });
    // Opened from search, it fills the pane instead of a pop-up, and stays there.
    if (!onEdit || store.getState().reminder) return close();
    setDay(at.slice(0, 10));
    setTime(at.slice(11));
    onEdit(false);
  };
  const askDelete = (heading: string, run: () => void) =>
    store.getState().setDialog({ kind: 'confirm', title: heading, confirm: isTask ? 'Remove' : 'Delete', danger: true, onConfirm: () => { run(); close(); } });
  const addTodo = () => {
    const t = { id: crypto.randomUUID(), text: '', done: false };
    setTodos([...todos, t]);
    setFocusTodo(t.id);
  };

  return (
    <>
      <header className="doc-bar">
        <span className="reminder-head"><Bell size={14} /> {isTask ? 'To-do reminder' : edit.id ? 'Reminder' : 'New reminder'}</span>
        <span className="doc-spacer" />
        {ro && (
          <button type="button" className="icon-btn" aria-label="Edit reminder" title="Edit" onClick={() => onEdit?.(true)}>
            <Pencil size={15} />
          </button>
        )}
        {edit.id && (
          <button type="button" className="icon-btn" aria-label="Move reminder to Trash" title="Move to Trash" onClick={() => askDelete('Delete reminder?', () => void trashNotes([edit.id!]))}>
            <Trash2 size={15} />
          </button>
        )}
        {isTask && init.todo?.remind && (
          <button type="button" className="icon-btn" aria-label="Remove reminder" title="Remove reminder" onClick={() => askDelete('Remove reminder?', () => void setTaskAttrs(edit.task!.noteId, edit.task!.taskId, { remind: null }))}>
            <Trash2 size={15} />
          </button>
        )}
        {!isTask && (
          <button type="button" className="icon-btn" aria-label={favorite ? 'Remove from favorites' : 'Add to favorites'} aria-pressed={favorite} onClick={() => {
              setFavorite(!favorite);
              if (ro && edit.id) void patchNote(edit.id, { favorite: !favorite });
            }}>
            <Star size={15} fill={favorite ? 'currentColor' : 'none'} />
          </button>
        )}
        <button type="button" className="icon-btn" aria-label="Close" title="Close" onClick={close}>
          <X size={16} />
        </button>
      </header>
      <div className="doc-scroll">
        <form
          className="reminder-form"
          onSubmit={(e) => {
            e.preventDefault();
            save();
          }}
        >
          <div className="reminder-card">
            <input ref={titleRef} className="reminder-title" readOnly={ro} value={title} placeholder="Title" aria-label="Title" onChange={(e) => setTitle(e.target.value)} />
            {refNote && <NoteCard note={refNote} onRemove={isTask || ro ? undefined : () => setRef(null)} />}
            {!isTask && (
              <div className="reminder-todos">
                {todos.map((t, i) => (
                  <div key={t.id} className="reminder-todo">
                    <label className="task-check round">
                      <input type="checkbox" disabled={ro} checked={t.done} aria-label={t.done ? 'Mark to-do not done' : 'Mark to-do done'} onChange={() => setTodos(todos.map((x) => (x.id === t.id ? { ...x, done: !x.done } : x)))} />
                      <span className="task-box" />
                    </label>
                    <input
                      data-todo={t.id}
                      readOnly={ro}
                      value={t.text}
                      placeholder="To-do"
                      aria-label="To-do"
                      onChange={(e) => setTodos(todos.map((x) => (x.id === t.id ? { ...x, text: e.target.value } : x)))}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter') {
                          e.preventDefault();
                          addTodo();
                        } else if (e.key === 'Backspace' && !t.text) {
                          // Backspace in an empty to-do removes it.
                          e.preventDefault();
                          setTodos(todos.filter((x) => x.id !== t.id));
                          setFocusTodo(todos[i - 1]?.id ?? null);
                        }
                      }}
                    />
                  </div>
                ))}
                {!ro && (
                  <span className="reminder-add-row">
                    <button type="button" className="link-btn reminder-add-todo" onClick={addTodo}><ListPlus size={13} /> Add to-do</button>
                    <button type="button" className="link-btn reminder-add-todo" onClick={() => fileRef.current?.click()}><ImagePlus size={13} /> Add image</button>
                    <input
                      ref={fileRef}
                      type="file"
                      accept="image/*"
                      multiple
                      hidden
                      onChange={(e) => {
                        const files = [...(e.target.files ?? [])].filter(looksLikeImage);
                        e.target.value = '';
                        void (async () => {
                          for (const f of files) {
                            try {
                              const image = await importImage(f);
                              setImages((prev) => [...prev, image.id]);
                            } catch (err) {
                              store.getState().showToast({ message: (err as Error).message });
                            }
                          }
                        })();
                      }}
                    />
                  </span>
                )}
              </div>
            )}
            {!isTask && <ReminderImages ids={images} big onRemove={ro ? undefined : (id) => setImages(images.filter((x) => x !== id))} />}
            <div className="reminder-option">
              <CalendarDays size={16} />
              <button type="button" disabled={ro} aria-expanded={open === 'date'} onClick={() => setOpen(open === 'date' ? null : 'date')}>{dueLabel(day)}</button>
            </div>
            {open === 'date' && (
              <Calendar
                selected={day}
                onPick={(key) => {
                  setDay(key);
                  setOpen(null);
                }}
              />
            )}
            <div className="reminder-option">
              <Clock size={16} />
              <button type="button" disabled={ro} aria-expanded={open === 'time'} aria-label={`Time, ${timeLabel(parseAt(`${day}T${time}`) ?? new Date())}`} onClick={() => setOpen(open === 'time' ? null : 'time')}>
                {timeLabel(parseAt(`${day}T${time}`) ?? new Date())}
              </button>
            </div>
            {open === 'time' && (
              <TimePicker
                value={time}
                onPick={(t, done) => {
                  setTime(t);
                  if (done) setOpen(null);
                }}
              />
            )}
            {!ro && past && !repeat && (
              <div className="reminder-past">
                <PastTimeWarning />
                <button type="button" className="link-btn" onClick={() => setDay(addDays(dateKey(), 1))}>Use tomorrow</button>
              </div>
            )}
            <label className="reminder-option">
              <Hourglass size={16} />
              <select value={length} disabled={ro} aria-label="Length" onChange={(e) => setLength(Number(e.target.value))}>
                {[...new Set([...LENGTHS, init.minutes])].sort((a, b) => a - b).map((m) => <option key={m} value={m}>{lengthLabel(m)}</option>)}
              </select>
            </label>
            {!isTask && (
              <label className="reminder-option">
                <Repeat size={16} />
                <select value={repeat ?? ''} disabled={ro} aria-label="Repeat" data-dim={!repeat} onChange={(e) => setRepeat(e.target.value || null)}>
                  {REPEATS.map(([key, label]) => <option key={label} value={key ?? ''}>{label}</option>)}
                </select>
              </label>
            )}
          </div>
          {!ro && (
            <div className="reminder-actions">
              <button type="button" className="btn" onClick={cancel}>Cancel</button>
              <button type="submit" className="btn primary" disabled={!title.trim()}>Save</button>
            </div>
          )}
        </form>
      </div>
    </>
  );
}
