import { extractTasks } from './tasks';
import type { Note, TaskRef } from './types';

// Same rules as android/.../Reminders.kt, which tests/lib.test.ts checks this against.

/** A local "YYYY-MM-DDTHH:MM" as a Date, or null. */
export function parseAt(at: string | null | undefined): Date | null {
  const m = at?.match(/^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/);
  return m ? new Date(+m[1], +m[2] - 1, +m[3], +m[4], +m[5]) : null;
}

const pad = (n: number) => String(n).padStart(2, '0');
export const formatAt = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;

/** A to-do's reminder time, done or not; null without a due date and time. */
export const taskAt = (t: TaskRef) => (t.due && t.remind ? parseAt(`${t.due}T${t.remind}`) : null);

/** [at] moved on by [k] steps; months and years keep the day where the month has it, like java.time. */
function step(at: Date, repeat: string, k: number): Date {
  if (repeat === 'daily') return new Date(at.getFullYear(), at.getMonth(), at.getDate() + k, at.getHours(), at.getMinutes());
  if (repeat === 'weekly') return new Date(at.getFullYear(), at.getMonth(), at.getDate() + 7 * k, at.getHours(), at.getMinutes());
  const months = repeat === 'monthly' ? k : 12 * k;
  const first = new Date(at.getFullYear(), at.getMonth() + months, 1);
  const days = new Date(first.getFullYear(), first.getMonth() + 1, 0).getDate();
  return new Date(first.getFullYear(), first.getMonth(), Math.min(at.getDate(), days), at.getHours(), at.getMinutes());
}

/** The first time after [now] that a reminder repeating from [at] falls on; counted from [at] so Jan 31 stays the 31st where it can. */
export function nextRepeat(at: Date, repeat: string, now: Date): Date {
  let k = 1;
  while (step(at, repeat, k) <= now) k++;
  return step(at, repeat, k);
}

/** A repeating reminder whose time has passed moves to its next time; null when it stays, as a completed one does. */
export function advancedRemindAt(note: Note, now: Date): string | null {
  const at = parseAt(note.remindAt);
  if (!note.repeat || note.doneAt || !at || at > now) return null;
  return formatAt(nextRepeat(at, note.repeat, now));
}

/** One line on the Reminders page: a note's own reminder (taskId null) or a to-do's. [ref] is the note shown as a card under it. */
export interface ReminderItem {
  key: string;
  noteId: string;
  taskId: string | null;
  title: string;
  at: Date;
  /** A to-do with a due date but no time; [at] is the start of its day. */
  allDay: boolean;
  repeat: string | null;
  favorite: boolean;
  done: boolean;
  kind: Note['kind'];
  ref: Note | null;
  /** Length on the Today calendar. */
  minutes: number;
  /** A reminder note's own pictures, shown on its card. */
  images: string[];
}

/** Image ids of the pictures at the top level of a document. */
export const topImages = (n: Note): string[] =>
  (n.content.content ?? []).filter((b) => b.type === 'noteImage' && b.attrs?.imageId).map((b) => String(b.attrs!.imageId));

const shelved = (notes: Note[]) => notes.filter((n) => !n.trashedAt && !n.archivedAt);

export function reminderItems(notes: Note[]): ReminderItem[] {
  const live = shelved(notes);
  const byId = new Map(live.map((n) => [n.id, n]));
  return live.flatMap((n) => {
    const title = n.title.trim() || 'Untitled';
    const at = parseAt(n.remindAt);
    const own: ReminderItem[] = at
      ? [{ key: n.id, noteId: n.id, taskId: null, title, at, allDay: false, repeat: n.repeat ?? null, favorite: Boolean(n.favorite), done: Boolean(n.doneAt), kind: n.kind, ref: byId.get(n.noteRef ?? '') ?? null, minutes: n.minutes || 30, images: n.kind === 'reminder' ? topImages(n) : [] }]
      : [];
    const tasks = extractTasks(n).flatMap((t): ReminderItem[] => {
      const timed = taskAt(t);
      const tAt = timed ?? parseAt(`${t.due}T00:00`);
      return tAt ? [{ key: n.id + t.id, noteId: n.id, taskId: t.id, title: t.text, at: tAt, allDay: !timed, repeat: null, favorite: false, done: t.done, kind: n.kind, ref: n.kind === 'reminder' ? null : n, minutes: t.minutes || 30, images: [] }] : [];
    });
    return [...own, ...tasks];
  });
}

/** Made with New reminder, so it goes to the Trash as a note does. */
export const isStandalone = (r: ReminderItem) => !r.taskId && r.kind === 'reminder';

/** An all-day to-do is late only from the next day. */
export const isLate = (r: ReminderItem, now: Date) =>
  !r.done && (r.allDay ? new Date(r.at.getFullYear(), r.at.getMonth(), r.at.getDate() + 1) <= now : r.at < now);

/** Standalone reminders completed more than [days] days before [now]; to-dos and reminders on notes are left alone. */
export const staleDone = (notes: Note[], days: number, now: number) =>
  notes.filter((n) => n.kind === 'reminder' && !n.trashedAt && n.doneAt && n.doneAt < now - days * 86_400_000).map((n) => n.id);

export interface ReminderGroups {
  today: ReminderItem[];
  scheduled: ReminderItem[];
  completed: ReminderItem[];
}

export function groupReminders(items: ReminderItem[], now: Date): ReminderGroups {
  const end = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1);
  const order = (a: ReminderItem, b: ReminderItem) => Number(b.favorite) - Number(a.favorite) || +a.at - +b.at;
  const open = items.filter((r) => !r.done);
  return {
    today: open.filter((r) => r.at < end).sort(order),
    scheduled: open.filter((r) => r.at >= end).sort(order),
    completed: items.filter((r) => r.done).sort((a, b) => +b.at - +a.at),
  };
}

/** Scheduled reminders under Tomorrow, This week, Next week, This month and Later; each goes in the first that fits, empty ones are left out. [weekStart] 0 is Sunday. */
export function scheduledSections(scheduled: ReminderItem[], now: Date, weekStart: number): [string, ReminderItem[]][] {
  const day = (n: number) => new Date(now.getFullYear(), now.getMonth(), now.getDate() + n);
  const toWeekEnd = (weekStart - now.getDay() + 7) % 7 || 7;
  const ends: [string, Date][] = [
    ['Tomorrow', day(2)],
    ['This week', day(toWeekEnd)],
    ['Next week', day(toWeekEnd + 7)],
    ['This month', new Date(now.getFullYear(), now.getMonth() + 1, 1)],
  ];
  const sections: [string, ReminderItem[]][] = [...ends.map(([k]): [string, ReminderItem[]] => [k, []]), ['Later', []]];
  for (const r of scheduled) {
    const i = ends.findIndex(([, end]) => r.at < end);
    sections[i < 0 ? ends.length : i][1].push(r);
  }
  return sections.filter(([, list]) => list.length);
}

/** The open reminder attached to [noteId], so a second Add reminder edits it instead of making another. */
export const linkedReminder = (notes: Note[], noteId: string) =>
  shelved(notes).find((n) => n.kind === 'reminder' && n.noteRef === noteId && !n.doneAt);

/** One notification: a reminder note's, opening its attached note if it has one, or a to-do's. */
export interface Due {
  key: string;
  noteId: string;
  taskId: string | null;
  title: string;
  at: number;
}

export function dueReminders(notes: Note[]): Due[] {
  return shelved(notes).flatMap((n) => {
    const tasks = extractTasks(n).flatMap((t): Due[] => {
      const at = taskAt(t);
      return at && !t.done ? [{ key: t.id, noteId: n.id, taskId: t.id, title: t.text, at: +at }] : [];
    });
    const at = parseAt(n.remindAt);
    return at && !n.doneAt ? [...tasks, { key: n.id, noteId: n.id, taskId: null, title: n.title.trim() || 'Untitled', at: +at }] : tasks;
  });
}

/** Places items side by side where their times overlap: [lane] of [lanes] in their cluster. Short items count as half an hour. */
export function laneItems<T extends { at: Date; minutes?: number }>(items: T[]): { item: T; lane: number; lanes: number }[] {
  const sorted = [...items].sort((a, b) => +a.at - +b.at);
  const out: { item: T; lane: number; lanes: number }[] = [];
  let cluster: { item: T; lane: number; lanes: number }[] = [];
  let ends: number[] = [];
  let clusterEnd = -Infinity;
  const flush = () => {
    for (const c of cluster) c.lanes = ends.length;
    out.push(...cluster);
    cluster = [];
    ends = [];
  };
  for (const item of sorted) {
    const start = +item.at;
    const BLOCK = Math.max(30, item.minutes ?? 30) * 60_000;
    if (start >= clusterEnd) flush();
    let lane = ends.findIndex((e) => e <= start);
    if (lane < 0) lane = ends.push(0) - 1;
    ends[lane] = start + BLOCK;
    clusterEnd = Math.max(clusterEnd, start + BLOCK);
    cluster.push({ item, lane, lanes: 0 });
  }
  flush();
  return out;
}
