import { describe, expect, it } from 'vitest';
import { addDays, dateKey, monthGrid, weekDays } from '../src/lib/dates';
import { HUES, noteBg, noteShades, noteTone, PALETTES } from '../src/lib/colors';
import { docText } from '../src/lib/doc';
import { exportJson, exportName, exportPage, exportPages, exportText } from '../src/lib/export';
import type { Note } from '../src/lib/types';
import { findRanges, includesFolded, snippet } from '../src/lib/search';
import { buildTagTree, nestNotes, normalizeTag, noteHasTag, renameTagIn } from '../src/lib/tags';
import { appendTask, extractTasks, groupTasks, patchTask, renameTask } from '../src/lib/tasks';
import { advancedRemindAt, dueReminders, laneItems, formatAt, groupReminders, isLate, linkedReminder, scheduledSections, nextRepeat, parseAt, reminderItems, staleDone } from '../src/lib/reminders';
import { cellOverrides, clearKeys, sanitizeStyle, styleAttrs } from '../src/editor/TableStyle';

describe('table style', () => {
  it('drops anything that could break out of a style attribute', () => {
    expect(sanitizeStyle({ fill: 'red;background:url(x)', ink: '#12345g', size: '1px;x', align: 'evil', borders: 'x', bold: 'yes' })).toBeNull();
    expect(sanitizeStyle('nope')).toBeNull();
  });

  it('keeps valid values', () => {
    const look = { fill: 'soft-blue', ink: '#ff0000', size: '18px', align: 'center', borders: 'lines', bold: false, header: true };
    expect(sanitizeStyle(look)).toEqual(look);
  });

  it('renders table and cell attributes', () => {
    expect(styleAttrs(null, 'cell')).toEqual({});
    const table = styleAttrs({ header: true, fill: '#112233' }, 'table');
    expect(table['data-header']).toBe('');
    expect(table.style).toContain('--table-bg:light-dark(#112233');
    expect(styleAttrs({ underline: true, strike: false }, 'cell').style).toBe('text-decoration-line:underline');
  });

  it('clears from cells only what the table just set', () => {
    expect(clearKeys({ fill: 'soft-blue', bold: true }, new Set(['fill']))).toEqual({ bold: true });
    expect(clearKeys({ fill: 'soft-blue' }, new Set(['fill']))).toBeNull();
    expect(clearKeys({ underline: true, strike: false, size: '18px' }, new Set(['strike']))).toEqual({ size: '18px' });
  });

  it('stores only what a cell changes from its table', () => {
    expect(cellOverrides({ bold: true, size: '18px' }, { bold: true, size: '18px' })).toBeNull();
    expect(cellOverrides({ bold: false }, { bold: true })).toEqual({ bold: false });
    expect(cellOverrides({ underline: false, strike: true }, { strike: true, underline: true })).toEqual({ underline: false, strike: true });
  });
});

describe('tags', () => {
  it('normalizes', () => {
    expect(normalizeTag(' #Work / Client A/ ')).toBe('work/client-a');
    expect(normalizeTag('///')).toBe('');
    expect(normalizeTag('Δουλειά/Πελάτες')).toBe('δουλειά/πελάτες');
  });
  it('counts a note once per ancestor', () => {
    const [work] = buildTagTree([['work/a', 'work/b'], ['work/a/x']]);
    expect(work.count).toBe(2);
    expect(work.children.map((c) => [c.name, c.count])).toEqual([['a', 2], ['b', 1]]);
    expect(work.children[0].children[0].path).toBe('work/a/x');
  });
  it('matches whole path segments only', () => {
    expect(noteHasTag(['work/a'], 'work')).toBe(true);
    expect(noteHasTag(['workshop'], 'work')).toBe(false);
  });
  it('renames and merges subtrees, and deletes', () => {
    expect(renameTagIn(['a/b', 'a/b/c', 'z', 'x/y'], 'a/b', 'x/y')).toEqual(['x/y', 'x/y/c', 'z']);
    expect(renameTagIn(['a/b', 'a/b/c', 'ab'], 'a/b', '')).toEqual(['ab']);
  });
});

describe('search', () => {
  it('ignores case and accents, including Greek', () => {
    expect(includesFolded('Καλημέρα κόσμε', 'καλημερα')).toBe(true);
    expect(includesFolded('Café', 'CAFE')).toBe(true);
    expect(includesFolded('Café', 'tea')).toBe(false);
  });
  it('treats final sigma like sigma, in both search paths', () => {
    expect(includesFolded('ΚΑΛΗΜΕΡΑ ΚΟΣΜΟΣ', 'κόσμος')).toBe(true);
    expect(includesFolded('ο κόσμος', 'ΚΟΣΜΟΣ')).toBe(true);
    const text = 'ΚΑΛΗΜΕΡΑ ΚΟΣΜΟΣ';
    expect(findRanges(text, 'κόσμος').map(([s, e]) => text.slice(s, e))).toEqual(['ΚΟΣΜΟΣ']);
  });
  it('maps ranges back to the original text', () => {
    const text = 'Το Café και το café';
    expect(findRanges(text, 'cafe').map(([s, e]) => text.slice(s, e))).toEqual(['Café', 'café']);
    const decomposed = 'Café ok';
    const [[s, e]] = findRanges(decomposed, 'ok');
    expect(decomposed.slice(s, e)).toBe('ok');
  });
  it('builds a snippet', () => {
    expect(snippet('one two three', 'TWO')).toEqual({ before: 'one ', match: 'two', after: ' three' });
    expect(snippet('one', 'x')).toBeNull();
    expect(findRanges('abc', '   ')).toEqual([]);
  });
});

describe('dates', () => {
  it('crosses month and year boundaries', () => {
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01');
    expect(addDays('2026-03-01', -1)).toBe('2026-02-28');
    expect(dateKey(new Date(2026, 0, 5, 23, 59))).toBe('2026-01-05');
  });
  it('builds whole-week month grids', () => {
    const g = monthGrid(2026, 10, 1); // November 2026 starts on a Sunday
    expect(g[0]).toBe('2026-10-26');
    expect(g[6]).toBe('2026-11-01');
    expect(g.length % 7).toBe(0);
    expect(g).toContain('2026-11-30');
  });
});

describe('tasks', () => {
  const task = (id: string, text: string, checked = false, due: string | null = null, nested?: object) => ({
    type: 'taskItem',
    attrs: { id, checked, due },
    content: [{ type: 'paragraph', content: text ? [{ type: 'text', text }] : [] }, ...(nested ? [nested] : [])],
  });
  const doc = {
    type: 'doc',
    content: [{ type: 'taskList', content: [
      task('a', 'Parent', false, '2026-01-01', { type: 'taskList', content: [task('b', 'Child', true)] }),
      task('c', ''),
    ] }],
  };
  const note = { id: 'n', title: 'T', content: doc };

  it('extracts nested tasks with their own text, skipping empty ones', () => {
    expect(extractTasks(note).map((t) => [t.id, t.text, t.done])).toEqual([['a', 'Parent', false], ['b', 'Child', true]]);
  });
  it('patches without touching the original', () => {
    const next = patchTask(doc, 'b', { checked: false });
    expect(extractTasks({ ...note, content: next })[1].done).toBe(false);
    expect(extractTasks(note)[1].done).toBe(true);
  });
  it('appends to a trailing list or creates one, replacing an empty document', () => {
    const joined = appendTask(doc, 'z', 'New', null);
    expect(joined.content).toHaveLength(1);
    expect(extractTasks({ ...note, content: joined }).at(-1)?.text).toBe('New');
    const empty = appendTask({ type: 'doc', content: [{ type: 'paragraph' }] }, 'z', 'New', null);
    expect(empty.content?.[0].type).toBe('taskList');
    const trailing = appendTask({ type: 'doc', content: [{ type: 'paragraph', content: [{ type: 'text', text: 'Hi' }] }] }, 'z', 'New', null);
    expect(trailing.content?.map((n) => n.type)).toEqual(['paragraph', 'taskList']);
  });
  it('groups by due date', () => {
    const base = { noteId: 'n', noteTitle: '', text: 'x' };
    const g = groupTasks([
      { ...base, id: '1', done: false, due: '2026-01-01' },
      { ...base, id: '2', done: false, due: '2026-01-02' },
      { ...base, id: '3', done: false, due: '2026-01-03' },
      { ...base, id: '4', done: false, due: null },
      { ...base, id: '5', done: true, due: '2026-01-01' },
    ], '2026-01-02');
    expect([g.overdue, g.today, g.upcoming, g.someday, g.done].map((l) => l.map((t) => t.id))).toEqual([['1'], ['2'], ['3'], ['4'], ['5']]);
  });
  it('docText separates blocks', () => {
    expect(docText({ type: 'doc', content: [
      { type: 'paragraph', content: [{ type: 'text', text: 'a' }] },
      { type: 'pdfAttachment', attrs: { name: 'x.pdf' } },
    ] })).toBe('a\nx.pdf');
  });
});

describe('nestNotes', () => {
  const n = (id: string, parentId?: string) => ({ id, parentId });
  const shape = (rows: ReturnType<typeof nestNotes>) => rows.map((r) => `${r.note.id}:${r.depth}${r.hasKids ? '+' : ''}`);
  const list = [n('c', 'a'), n('a'), n('b'), n('d', 'c'), n('e', 'a'), n('x', 'gone')];
  it('nests under parents and keeps the sort order', () => {
    expect(shape(nestNotes(list, []))).toEqual(['a:0+', 'c:1+', 'd:2', 'e:1', 'b:0', 'x:0']);
  });
  it('hides the whole subtree of a collapsed note', () => {
    expect(shape(nestNotes(list, ['a']))).toEqual(['a:0+', 'b:0', 'x:0']);
    expect(shape(nestNotes(list, ['c']))).toEqual(['a:0+', 'c:1+', 'e:1', 'b:0', 'x:0']);
  });
  it('shows notes caught in a parent loop', () => {
    expect(shape(nestNotes([n('p', 'q'), n('q', 'p'), n('s', 's')], []))).toEqual(['s:0', 'p:0', 'q:0']);
  });
});

describe('note colors', () => {
  it('groups every hue into a tone', () => {
    const tones = Object.fromEntries(HUES.map((h) => [h.id, noteTone(`soft-${h.id}`)]));
    expect(tones).toEqual({
      rose: 'warm', red: 'warm', orange: 'warm', amber: 'warm', gray: 'warm',
      lime: 'green', green: 'green', teal: 'green',
      cyan: 'cool', blue: 'cool', indigo: 'cool', violet: 'cool',
    });
    expect(noteTone(null)).toBeUndefined();
  });

  const luminance = (h: number, s: number, l: number) => {
    const a = (s / 100) * Math.min(l / 100, 1 - l / 100);
    const channel = (n: number) => {
      const k = (n + h / 30) % 12;
      const v = l / 100 - a * Math.max(-1, Math.min(k - 3, 9 - k, 1));
      return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4;
    };
    return 0.2126 * channel(0) + 0.7152 * channel(8) + 0.0722 * channel(4);
  };
  const contrast = (a: number, b: number) => (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
  const DAY_INK = 0.0131;
  const NIGHT_INK = 0.8;

  it('keeps every shade readable under its theme ink', () => {
    for (const p of PALETTES) {
      for (const h of HUES) {
        const shades = noteShades(`${p.id}-${h.id}`)!;
        expect(contrast(luminance(...shades.light), DAY_INK), `${p.id}-${h.id} light`).toBeGreaterThanOrEqual(4.5);
        expect(contrast(luminance(...shades.dark), NIGHT_INK), `${p.id}-${h.id} dark`).toBeGreaterThanOrEqual(4.5);
      }
    }
  });
  it('ignores unknown ids', () => {
    expect(noteBg('soft-nope')).toBeUndefined();
    expect(noteBg('nope-rose')).toBeUndefined();
    expect(noteBg(null)).toBeUndefined();
    expect(noteBg('soft-rose')).toContain('light-dark(');
  });
});

describe('export', () => {
  it('combines several notes into one file', () => {
    const notes = [{ title: 'A', text: 'one' }, { title: '', text: 'two' }];
    expect(exportText(notes)).toBe('A\n\none\n\n---\n\nUntitled\n\ntwo\n');
    const page = exportPages([{ title: 'A', body: '<p>1</p>' }, { title: 'B', body: '<p>2</p>' }]);
    expect(page).toContain('<title>Sheaf Notes (2 notes)</title>');
    expect(page).toContain('<h1>A</h1><p>1</p><h1 style="break-before:page">B</h1><p>2</p>');
  });
  it('keeps JSON an object for one note and an array for several', () => {
    const note = { id: 'a', writer: 'w' } as Note;
    expect(JSON.parse(exportJson([note]))).toEqual({ id: 'a' });
    expect(JSON.parse(exportJson([note, note]))).toEqual([{ id: 'a' }, { id: 'a' }]);
  });
  it('escapes the title in the page', () => {
    const page = exportPage('<img src=x onerror=alert(1)>', '<p>body</p>');
    expect(page).not.toContain('<img src=x');
    expect(page).toContain('&lt;img src=x');
    expect(page).toContain('<p>body</p>');
  });
  it('strips characters files cannot have', () => {
    expect(exportName('a/b:c?', 'pdf')).toBe('abc.pdf');
    expect(exportName(' / ', 'txt')).toBe('Untitled.txt');
  });
});

// Same cases as TasksTest.kt on Android.
describe('reminders', () => {
  const at = (s: string) => parseAt(s)!;
  const todo = (id: string, text: string, due: string | null = null, remind: string | null = null) => ({
    type: 'taskItem',
    attrs: { id, checked: false, due, remind },
    content: [{ type: 'paragraph', content: [{ type: 'text', text }] }],
  });
  const note = (id: string, patch: Partial<Note> = {}): Note => ({
    id, title: id, content: { type: 'doc', content: [] }, text: '', notebookId: null, tags: [], kind: 'reminder', pinned: false, createdAt: 1, updatedAt: 1, trashedAt: null, ...patch,
  });

  it('repeats from the first time, keeping the 31st where the month has it', () => {
    expect(formatAt(nextRepeat(at('2026-01-31T09:00'), 'monthly', at('2026-02-01T00:00')))).toBe('2026-02-28T09:00');
    expect(formatAt(nextRepeat(at('2026-01-31T09:00'), 'monthly', at('2026-03-01T00:00')))).toBe('2026-03-31T09:00');
    expect(formatAt(nextRepeat(at('2026-11-10T18:30'), 'daily', at('2026-11-16T12:00')))).toBe('2026-11-16T18:30');
    expect(formatAt(nextRepeat(at('2024-02-29T08:00'), 'yearly', at('2024-03-01T00:00')))).toBe('2025-02-28T08:00');
  });

  it('moves a passed repeating reminder on, but not a completed or future one', () => {
    const now = at('2026-11-16T12:00');
    expect(advancedRemindAt(note('n', { remindAt: '2026-11-10T18:30', repeat: 'weekly' }), now)).toBe('2026-11-17T18:30');
    expect(advancedRemindAt(note('n', { remindAt: '2026-11-20T18:30', repeat: 'weekly' }), now)).toBeNull();
    expect(advancedRemindAt(note('n', { remindAt: '2026-11-10T18:30', repeat: 'weekly', doneAt: 5 }), now)).toBeNull();
  });

  it('groups by day and done, favorites first', () => {
    const notes = [
      note('late', { remindAt: '2026-11-15T09:00' }),
      note('fav', { remindAt: '2026-11-16T20:00', favorite: true }),
      note('later', { remindAt: '2026-11-18T09:00' }),
      note('done', { remindAt: '2026-11-16T07:00', doneAt: 5 }),
      note('none'),
    ];
    const g = groupReminders(reminderItems(notes), at('2026-11-16T12:00'));
    expect(g.today.map((r) => r.noteId)).toEqual(['fav', 'late']);
    expect(g.scheduled.map((r) => r.noteId)).toEqual(['later']);
    expect(g.completed.map((r) => r.noteId)).toEqual(['done']);
  });

  it('finds standalone reminders completed before the cutoff', () => {
    const day = 86_400_000;
    const now = 100 * day;
    const notes = [
      note('old', { kind: 'reminder', doneAt: now - 8 * day }),
      note('fresh', { kind: 'reminder', doneAt: now - 6 * day }),
      note('open', { kind: 'reminder' }),
      note('trashed', { kind: 'reminder', doneAt: 1, trashedAt: 2 }),
      note('plain', { kind: 'note', doneAt: 1 }),
    ];
    expect(staleDone(notes, 7, now)).toEqual(['old']);
    expect(staleDone(notes, 30, now)).toEqual([]);
  });

  it('splits scheduled reminders into Tomorrow, This week, Next week, This month and Later', () => {
    const items = (...days: string[]) => reminderItems(days.map((d) => note(d, { remindAt: `${d}T09:00` })));
    const keys = (s: ReturnType<typeof scheduledSections>) => s.map(([k, l]) => [k, l.map((r) => r.noteId)]);
    // Monday, weeks from Monday: every bucket.
    expect(keys(scheduledSections(items('2026-11-03', '2026-11-06', '2026-11-12', '2026-11-20', '2026-12-01'), at('2026-11-02T12:00'), 1))).toEqual([
      ['Tomorrow', ['2026-11-03']], ['This week', ['2026-11-06']], ['Next week', ['2026-11-12']], ['This month', ['2026-11-20']], ['Later', ['2026-12-01']],
    ]);
    // Saturday, weeks from Sunday: tomorrow is already next week, and next week runs past the month's end.
    expect(keys(scheduledSections(items('2026-11-29', '2026-12-03', '2026-12-10'), at('2026-11-28T12:00'), 0))).toEqual([
      ['Tomorrow', ['2026-11-29']], ['Next week', ['2026-12-03']], ['Later', ['2026-12-10']],
    ]);
  });

  it('shows the attached note unless it is in the Trash, and finds the open reminder for a note', () => {
    const r = note('r', { remindAt: '2026-11-20T09:00', noteRef: 'n' });
    expect(reminderItems([r, note('n', { kind: 'note' })])[0].ref?.id).toBe('n');
    expect(reminderItems([r, note('n', { kind: 'note', trashedAt: 3 })])[0].ref).toBeNull();
    expect(linkedReminder([r], 'n')?.id).toBe('r');
    expect(linkedReminder([{ ...r, doneAt: 1 }], 'n')).toBeUndefined();
  });

  it("puts a reminder note's own pictures on its card", () => {
    const content = { type: 'doc', content: [{ type: 'noteImage', attrs: { imageId: 'img' } }, { type: 'paragraph' }] };
    expect(reminderItems([note('r', { remindAt: '2026-11-20T09:00', content })])[0].images).toEqual(['img']);
    expect(reminderItems([note('n', { kind: 'note', remindAt: '2026-11-20T09:00', content })])[0].images).toEqual([]);
  });

  it('lists to-do reminders, and a reminder note fires for its attached note', () => {
    const content = { type: 'doc', content: [{ type: 'taskList', content: [todo('t', 'Call', '2026-11-20', '15:00')] }] };
    const n = note('n', { kind: 'note', content });
    expect(reminderItems([n]).map((r) => [r.taskId, formatAt(r.at), r.ref?.id])).toEqual([['t', '2026-11-20T15:00', 'n']]);
    expect(dueReminders([note('r', { remindAt: '2026-11-20T09:00', noteRef: 'n' })])[0].noteId).toBe('r');
  });

  it('counts to-dos with only a date as all-day items of their day', () => {
    const content = { type: 'doc', content: [{ type: 'taskList', content: [
      todo('timed', 'Call', '2026-11-20', '10:00'), todo('today', 'Milk', '2026-11-20'), todo('late', 'Rent', '2026-11-19'), todo('later', 'Trip', '2026-11-25'), todo('undated', 'Someday'),
    ] }] };
    const notes = [note('n', { kind: 'note', content }), note('shelved', { kind: 'note', content, archivedAt: 1 })];
    const g = groupReminders(reminderItems(notes), at('2026-11-20T12:00'));
    expect(g.today.map((r) => [r.taskId, r.allDay])).toEqual([['late', true], ['today', true], ['timed', false]]);
    expect(g.scheduled.map((r) => r.taskId)).toEqual(['later']);
    expect(g.today.map((r) => isLate(r, at('2026-11-20T12:00')))).toEqual([true, false, true]);
    expect(dueReminders(notes).map((d) => d.taskId)).toEqual(['timed']);
  });

  it('renames a to-do keeping the others', () => {
    const doc = { type: 'doc', content: [{ type: 'taskList', content: [todo('a', 'One'), todo('b', 'Two')] }] };
    expect(extractTasks({ id: 'n', title: '', content: renameTask(doc, 'a', 'Uno') }).map((t) => t.text)).toEqual(['Uno', 'Two']);
  });
});

describe('agenda helpers', () => {
  it('weekDays starts the week on the given day, across months', () => {
    expect(weekDays('2026-12-02', 1)).toEqual(['2026-11-30', '2026-12-01', '2026-12-02', '2026-12-03', '2026-12-04', '2026-12-05', '2026-12-06']);
    expect(weekDays('2026-11-30', 0)[0]).toBe('2026-11-29');
    expect(weekDays('2026-11-29', 1)[6]).toBe('2026-11-29');
  });

  it('laneItems puts overlapping half-hours side by side', () => {
    const at = (t: string) => ({ at: parseAt(`2026-11-30T${t}`)! });
    const a = at('10:00'), b = at('10:15'), c = at('10:30'), d = at('12:00');
    const out = new Map(laneItems([d, c, b, a]).map((x) => [x.item, [x.lane, x.lanes]]));
    expect(out.get(a)).toEqual([0, 2]);
    expect(out.get(b)).toEqual([1, 2]);
    expect(out.get(c)).toEqual([0, 2]);
    expect(out.get(d)).toEqual([0, 1]);
  });

  it('laneItems counts a long item for its whole length', () => {
    const long = { at: parseAt('2026-11-30T09:00')!, minutes: 120 };
    const later = { at: parseAt('2026-11-30T10:30')! };
    const out = new Map(laneItems([long, later]).map((x) => [x.item, [x.lane, x.lanes]]));
    expect(out.get(later)).toEqual([1, 2]);
  });
});
