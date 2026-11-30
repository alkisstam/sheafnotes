import type { JSONContent } from '@tiptap/core';
import type { Sealed, VaultHeader } from './crypto';

export interface Note {
  id: string;
  title: string;
  content: JSONContent;
  /** Plain text of the content, kept for the list preview and search. */
  text: string;
  notebookId: string | null;
  /** Note this one is nested under. Absent on top-level notes and ones made before sub-notes existed. */
  parentId?: string | null;
  tags: string[];
  kind: 'note' | 'daily' | 'reminder';
  /** YYYY-MM-DD, daily notes only. */
  date?: string;
  pinned: boolean;
  createdAt: number;
  updatedAt: number;
  trashedAt: number | null;
  /** Hidden from lists and Tasks, still searchable. Absent on notes made before archiving existed. */
  archivedAt?: number | null;
  /** Preset id from colors.ts, like "soft-rose", so each theme can pick its own shade. */
  color?: string | null;
  /** Local "YYYY-MM-DDTHH:MM" when a reminder note (kind "reminder") fires. */
  remindAt?: string | null;
  /** Length in minutes on the Today calendar; 30 when absent. */
  minutes?: number | null;
  /** "daily", "weekly", "monthly" or "yearly", on reminder notes. */
  repeat?: string | null;
  /** Keeps a reminder at the top of its group. */
  favorite?: boolean;
  /** When a reminder was completed. */
  doneAt?: number | null;
  /** The note a reminder is attached to. */
  noteRef?: string | null;
  /** Which editor instance wrote last, so an editor ignores its own echoes. */
  writer?: string;
  /** On locked notes: the encrypted {content, text}. content is then an empty doc and text is empty. See lock.ts. */
  locked?: LockedContent | null;
  /** On locked notes: the PDF and image ids inside, so their files are kept. */
  fileIds?: string[] | null;
}

export interface LockedContent extends Sealed {
  v: 1;
  /** A copy of the vault the note was locked with, so any device with the password can open it. */
  vault: VaultHeader;
}

export interface Notebook {
  id: string;
  name: string;
  createdAt: number;
  /** Absent on notebooks made before sync existed. */
  updatedAt?: number;
}

/** Remembers a hard delete so merges on other devices remove the row too. */
export interface Tombstone {
  id: string;
  table: 'notes' | 'notebooks';
  deletedAt: number;
}

export interface PdfFile {
  id: string;
  name: string;
  size: number;
  pageCount: number;
  pageTexts: string[];
  thumb: string | null;
  encrypted: boolean;
  createdAt: number;
}

export interface PdfBlob {
  id: string;
  blob: Blob;
}

export interface NoteImage {
  id: string;
  name: string;
  size: number;
  width: number;
  height: number;
  blob: Blob;
  createdAt: number;
}

export type View =
  | { type: 'all' }
  | { type: 'daily' }
  | { type: 'tasks' }
  | { type: 'reminders' }
  | { type: 'pdfs' }
  | { type: 'pinned' }
  | { type: 'archive' }
  | { type: 'trash' }
  | { type: 'notebook'; id: string }
  | { type: 'tag'; path: string };

export interface TaskRef {
  id: string;
  noteId: string;
  noteTitle: string;
  text: string;
  done: boolean;
  due: string | null;
  /** "HH:MM" on the due date, when the to-do has a reminder. */
  remind?: string | null;
  /** Length in minutes on the Today calendar. */
  minutes?: number | null;
}
