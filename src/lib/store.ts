import { create } from 'zustand';
import type { ExportMode } from './export';
import type { View } from './types';
import { dateKey } from './dates';
import { db } from './db';

const read = <T,>(key: string, fallback: T): T => {
  try {
    const raw = localStorage.getItem(key);
    return raw === null ? fallback : (JSON.parse(raw) as T);
  } catch {
    return fallback;
  }
};
const write = (key: string, value: unknown) => {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    /* Private windows may refuse storage. The app still works for the session. */
  }
};

export type ThemePref = 'system' | 'light' | 'dark';
export type Pane = 'sidebar' | 'list' | 'editor';
export type SortKey = 'updated' | 'created' | 'title';

export interface PdfTarget {
  fileId: string;
  page?: number;
  query?: string;
  focus?: boolean;
}
export interface Toast {
  id: number;
  message: string;
  action?: { label: string; run: () => void };
  sticky?: boolean;
}
export type DialogState =
  | { kind: 'confirm'; title: string; body?: string; check?: string; confirm: string; danger?: boolean; onConfirm: (checked: boolean) => void }
  | { kind: 'prompt'; title: string; label: string; value: string; confirm: string; hint?: string; allowEmpty?: boolean; onConfirm: (value: string) => void }
  | { kind: 'settings' }
  | { kind: 'noteColor'; noteIds: string[] }
  | { kind: 'export'; noteIds: string[]; mode: ExportMode }
  | { kind: 'pickNotebook'; onPick: (id: string | null) => void }
  | { kind: 'bulkTags'; noteIds: string[]; common: string[]; allTags: string[] }
  | { kind: 'pickNote'; onPick: (id: string, title: string) => void; onUnlink?: () => void }
  | {
      kind: 'password';
      title: string;
      body?: string;
      /** Ask for the current password too, as when changing it. */
      current?: boolean;
      /** Ask twice, as when choosing a new password. */
      repeat?: boolean;
      confirm: string;
      /** Resolves to an error to show, or null to close. */
      onSubmit: (password: string, current: string) => Promise<string | null>;
      onCancel?: () => void;
    };

/** The reminder open in the editor pane: an existing one ([id]), a new one (maybe [attach]ed to a note), or a to-do's. */
export interface ReminderEdit {
  id?: string;
  attach?: string;
  /** Prefilled "YYYY-MM-DDTHH:MM" for a new reminder. */
  at?: string;
  title?: string;
  minutes?: number;
  task?: { noteId: string; taskId: string };
}

interface State {
  view: View;
  reminder: ReminderEdit | null;
  noteId: string | null;
  /** A second note open beside [noteId] on wide screens. */
  sideId: string | null;
  query: string;
  dailyDate: string;
  /** In Today, whether the third column shows a note instead of the calendar. */
  dayNote: boolean;
  pdf: PdfTarget | null;
  pane: Pane;
  focusMode: boolean;
  sort: SortKey;
  theme: ThemePref;
  widths: { sidebar: number; list: number };
  collapsedTags: string[];
  collapsedNotes: string[];
  tagsOpen: boolean;
  sidebarCompact: boolean;
  showToolbar: boolean;
  focusTaskId: string | null;
  focusTitle: boolean;
  toast: Toast | null;
  dialog: DialogState | null;
  /** Whether locked notes can be opened in this session. */
  unlocked: boolean;
  /** Null outside select mode. */
  selected: string[] | null;
  /** Notes opened before and after the current one, most recent last. */
  back: string[];
  fwd: string[];

  setView: (view: View) => void;
  editReminder: (r: ReminderEdit | null) => void;
  openNote: (id: string | null, opts?: { taskId?: string; focusTitle?: boolean }) => void;
  /** Opens beside the current note when there is room, else like openNote. */
  openSide: (id: string, opts?: { focusTitle?: boolean }) => void;
  closeSide: () => void;
  travel: (dir: 'back' | 'fwd') => Promise<void>;
  setQuery: (q: string) => void;
  setDailyDate: (d: string) => void;
  showDayCalendar: () => void;
  setPdf: (p: PdfTarget | null) => void;
  setPane: (p: Pane) => void;
  toggleFocus: () => void;
  setSort: (s: SortKey) => void;
  setTheme: (t: ThemePref) => void;
  setWidth: (key: 'sidebar' | 'list', px: number) => void;
  toggleTag: (path: string) => void;
  toggleNote: (id: string) => void;
  toggleToolbar: () => void;
  toggleTagsOpen: () => void;
  toggleSidebarCompact: () => void;
  clearFocusRequests: () => void;
  showToast: (t: Omit<Toast, 'id'>) => void;
  dismissToast: () => void;
  setDialog: (d: DialogState | null) => void;
  setSelected: (ids: string[] | null) => void;
  toggleSelected: (id: string) => void;
}

let toastId = 0;

export const useStore = create<State>((set, get) => ({
  // Reminders became part of Today.
  view: ((v: View | { type: 'reminders' }) => (v.type === 'reminders' ? { type: 'daily' } : v) as View)(read('cn.view', { type: 'all' })),
  reminder: null,
  noteId: read<string | null>('cn.note', null),
  sideId: null,
  query: '',
  dailyDate: dateKey(),
  dayNote: false,
  pdf: null,
  pane: 'list',
  focusMode: false,
  sort: read<SortKey>('cn.sort', 'updated'),
  theme: (() => {
    try {
      return (localStorage.getItem('cn.theme') as ThemePref) || 'system';
    } catch {
      return 'system' as ThemePref;
    }
  })(),
  widths: read('cn.widths', { sidebar: 244, list: 320 }),
  collapsedTags: read<string[]>('cn.collapsedTags', []),
  collapsedNotes: read<string[]>('cn.collapsedNotes', []),
  tagsOpen: read('cn.tagsOpen', true),
  sidebarCompact: read('cn.sidebarCompact', false),
  showToolbar: read('cn.toolbar', true),
  focusTaskId: null,
  focusTitle: false,
  toast: null,
  dialog: null,
  unlocked: false,
  selected: null,
  back: [],
  fwd: [],

  setView: (view) => {
    write('cn.view', view);
    set({ view, query: '', pane: 'list', selected: null });
  },
  editReminder: (reminder) => set({ reminder }),
  openNote: (noteId, opts) => {
    write('cn.note', noteId);
    const prev = get().noteId;
    set({
      noteId,
      sideId: null,
      reminder: null,
      dayNote: true,
      pane: noteId ? 'editor' : get().pane,
      focusTaskId: opts?.taskId ?? null,
      focusTitle: opts?.focusTitle ?? false,
      pdf: prev === noteId ? get().pdf : null,
      ...(prev && noteId && prev !== noteId && { back: [...get().back, prev].slice(-100), fwd: [] }),
    });
  },
  openSide: (id, opts) => {
    const s = get();
    const showing = s.noteId && !(s.view.type === 'daily' && !s.dayNote) && id !== s.noteId;
    const room = (document.querySelector('.editor-col')?.clientWidth ?? 0) >= 900;
    if (!showing || !room) return s.openNote(id, opts);
    set({ sideId: id, reminder: null, pane: 'editor', focusTaskId: null, focusTitle: opts?.focusTitle ?? false, pdf: null });
  },
  closeSide: () => set({ sideId: null }),
  travel: async (dir) => {
    const other = dir === 'back' ? 'fwd' : 'back';
    const stack = [...get()[dir]];
    while (stack.length) {
      const id = stack.pop()!;
      const note = await db.notes.get(id);
      const cur = get().noteId;
      if (!note || note.trashedAt || id === cur) continue;
      write('cn.note', id);
      set({ [dir]: stack, [other]: cur ? [...get()[other], cur] : get()[other], noteId: id, ...(id === get().sideId && { sideId: null }), dayNote: true, pane: 'editor', focusTaskId: null, focusTitle: false, pdf: null } as Partial<State>);
      return;
    }
    set({ [dir]: [] } as Partial<State>);
  },
  setQuery: (query) => set({ query, pane: 'list', selected: null }),
  setDailyDate: (dailyDate) => set({ dailyDate }),
  showDayCalendar: () => set({ dayNote: false, reminder: null, pane: 'editor' }),
  setPdf: (pdf) => set({ pdf }),
  setPane: (pane) => set({ pane }),
  toggleFocus: () => set((s) => ({ focusMode: !s.focusMode })),
  setSort: (sort) => {
    write('cn.sort', sort);
    set({ sort });
  },
  setTheme: (theme) => {
    try {
      localStorage.setItem('cn.theme', theme);
    } catch {
      /* see write() */
    }
    set({ theme });
  },
  setWidth: (key, px) => {
    const widths = { ...get().widths, [key]: px };
    write('cn.widths', widths);
    set({ widths });
  },
  toggleToolbar: () => {
    write('cn.toolbar', !get().showToolbar);
    set({ showToolbar: !get().showToolbar });
  },
  toggleTagsOpen: () => {
    write('cn.tagsOpen', !get().tagsOpen);
    set({ tagsOpen: !get().tagsOpen });
  },
  toggleSidebarCompact: () => {
    write('cn.sidebarCompact', !get().sidebarCompact);
    set({ sidebarCompact: !get().sidebarCompact });
  },
  toggleNote: (id) => {
    const cur = get().collapsedNotes;
    const next = cur.includes(id) ? cur.filter((p) => p !== id) : [...cur, id];
    write('cn.collapsedNotes', next);
    set({ collapsedNotes: next });
  },
  toggleTag: (path) => {
    const cur = get().collapsedTags;
    const next = cur.includes(path) ? cur.filter((p) => p !== path) : [...cur, path];
    write('cn.collapsedTags', next);
    set({ collapsedTags: next });
  },
  clearFocusRequests: () => set({ focusTaskId: null, focusTitle: false }),
  showToast: (t) => set({ toast: { ...t, id: ++toastId } }),
  dismissToast: () => set({ toast: null }),
  setDialog: (dialog) => set({ dialog }),
  setSelected: (selected) => set({ selected }),
  toggleSelected: (id) => set((s) => ({ selected: s.selected?.includes(id) ? s.selected.filter((x) => x !== id) : [...(s.selected ?? []), id] })),
}));

export const store = useStore;
