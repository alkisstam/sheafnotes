import { flushEditor } from './actions';
import { allowedHandle, parseBackup, type BackupFile } from './backup';
import { b64, openFile, sealFile, u32 } from './crypto';
import { db, getMeta, setMeta, uid } from './db';
import { noteFileIds } from './lock';
import { MAX_UPLOAD, mergeQuietly, SyncError, warnTooBig } from './syncShared';
import type { NoteImage, PdfFile } from './types';

// Sync through a folder that a cloud or copying app keeps the same on every device. FolderSync.kt does the same.
// Each device writes only its own notes file, so two devices never write over each other.

export interface FolderEntry {
  name: string;
  size: number;
  modified: number;
  directory: boolean;
}

export interface SyncFolder {
  /** Without a 'files' folder gives []. Throws SyncError if the sync folder itself is missing. */
  list(dir: '' | 'files'): Promise<FolderEntry[]>;
  /** Null if the file is gone. */
  read(path: string): Promise<Blob | null>;
  /** Creates 'files' if needed, never the sync folder itself. */
  write(path: string, data: Blob): Promise<FolderEntry>;
  remove(path: string): Promise<void>;
}

// Exact names only, so the copies that cloud apps make of a file in conflict are never read.
const ID = /^[\w-]{1,100}$/;
const NOTES = /^notes-[\w-]{1,100}\.sheafenc$/;
const ATTACHMENT = /^([\w-]{1,100})\.sheafenc$/;
/** What some cloud apps leave in place of a notes file that is only online. The other two are unfinished writes. */
const PLACEHOLDER = /^notes-[\w-]{1,100}\.sheafenc\.(?!crswap$|tmp$)/;
const KEEP_UNUSED = 7 * 24 * 60 * 60 * 1000;

const NO_MATCH = "These words don't match this folder, or its files are still arriving.";

// ---- The browser's folder access, Chromium desktop only. Partly missing from TypeScript's DOM types. ----

export const folderSupported = typeof window !== 'undefined' && 'showDirectoryPicker' in window;

const isGone = (e: unknown) => e instanceof DOMException && e.name === 'NotFoundError';

export function browserFolder(root: FileSystemDirectoryHandle): SyncFolder {
  const locate = async (path: string, create = false) => {
    const [dir, name] = path.includes('/') ? path.split('/') : ['', path];
    return { parent: dir ? await root.getDirectoryHandle(dir, { create }) : root, name };
  };
  const entry = async (h: FileSystemFileHandle): Promise<FolderEntry> => {
    const f = await h.getFile();
    return { name: h.name, size: f.size, modified: f.lastModified, directory: false };
  };
  return {
    async list(dir) {
      const out: FolderEntry[] = [];
      try {
        const from = dir ? await root.getDirectoryHandle(dir) : root;
        for await (const h of (from as unknown as { values(): AsyncIterable<FileSystemHandle> }).values()) {
          if (h.kind === 'directory') out.push({ name: h.name, size: 0, modified: 0, directory: true });
          else {
            const e = await entry(h as FileSystemFileHandle).catch((err) => {
              if (!isGone(err)) throw err;
            });
            if (e) out.push(e);
          }
        }
      } catch (e) {
        if (dir && isGone(e)) return [];
        if (e instanceof DOMException) throw new SyncError("The sync folder can't be opened. Choose it again.");
        throw e;
      }
      return out;
    },
    async read(path) {
      try {
        const { parent, name } = await locate(path);
        return await (await parent.getFileHandle(name)).getFile();
      } catch (e) {
        if (isGone(e)) return null;
        throw e;
      }
    },
    async write(path, data) {
      const { parent, name } = await locate(path, true);
      const h = await parent.getFileHandle(name, { create: true });
      const w = await h.createWritable();
      try {
        await w.write(data);
        await w.close();
      } catch (e) {
        await w.abort().catch(() => {});
        throw e;
      }
      return entry(h);
    },
    async remove(path) {
      try {
        const { parent, name } = await locate(path);
        await parent.removeEntry(name);
      } catch (e) {
        if (!isGone(e)) throw e;
      }
    },
  };
}

// ---- What a folder holds ----

type FolderState = 'synced' | 'online' | 'empty' | 'other';

function stateOf(entries: FolderEntry[]): FolderState {
  const visible = entries.filter((e) => !e.name.startsWith('.') && e.name !== 'desktop.ini');
  if (!visible.length) return 'empty';
  if (visible.some((e) => !e.directory && NOTES.test(e.name))) return 'synced';
  return visible.some((e) => PLACEHOLDER.test(e.name)) ? 'online' : 'other';
}

export const inspectFolder = async (folder: SyncFolder) => stateOf(await folder.list(''));

async function readNotes(folder: SyncFolder, words: string, name: string): Promise<{ text: string; data: BackupFile } | null> {
  const file = await folder.read(name);
  if (!file) return null;
  try {
    const text = await (await openFile(file, words, name)).text();
    return { text, data: parseBackup(text) };
  } catch {
    return null;
  }
}

/** Whether these words open any notes file in the folder. */
export async function wordsFit(folder: SyncFolder, words: string): Promise<boolean> {
  for (const e of await folder.list('')) {
    if (!e.directory && NOTES.test(e.name) && (await readNotes(folder, words, e.name))) return true;
  }
  return false;
}

// ---- Attachment files: u32 length, JSON { table, data }, then the bytes. data is what server sync sends. ----

type ImageData = Omit<NoteImage, 'blob'> & { type: string };
type Attachment = { table: 'files'; data: PdfFile } | { table: 'images'; data: ImageData };

function pack(record: Attachment, bytes: Blob): Blob {
  const head = new TextEncoder().encode(JSON.stringify(record));
  return new Blob([u32(head.length), head, bytes]);
}

async function unpack(file: Blob, id: string): Promise<{ record: Attachment; bytes: Blob }> {
  const start = 4 + new DataView(await file.slice(0, 4).arrayBuffer()).getUint32(0);
  const record = JSON.parse(await file.slice(4, start).text()) as Attachment;
  if ((record.table !== 'files' && record.table !== 'images') || record.data.id !== id) throw new Error('Not this attachment.');
  return { record, bytes: file.slice(start, file.size, record.table === 'files' ? 'application/pdf' : record.data.type) };
}

async function localAttachment(id: string): Promise<{ record: Attachment; bytes: Blob } | null> {
  const [file, stored, image] = await Promise.all([db.files.get(id), db.blobs.get(id), db.images.get(id)]);
  if (file && stored) return { record: { table: 'files', data: file }, bytes: stored.blob };
  if (!image) return null;
  const { blob, ...meta } = image;
  return { record: { table: 'images', data: { ...meta, type: blob.type } }, bytes: blob };
}

// ---- One sync run ----

type Seen = Record<string, { size: number; modified: number }>;

/** Saves only while the folder this run started with is still in use. */
const saveRun = (session: string | undefined, values: Record<string, unknown>) =>
  db.transaction('rw', db.meta, async () => {
    if ((await getMeta('folderSession')) !== session) return;
    for (const [key, value] of Object.entries(values)) await setMeta(key, value);
  });

const digest = async (text: string) => b64(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))));

/** Merges what other devices wrote, then writes what this one has that the folder lacks. */
export async function folderPass(folder: SyncFolder, words: string, session?: string): Promise<{ changed: boolean; unread: number }> {
  const run = session ?? (await getMeta<string>('folderSession'));
  const save = (key: string, value: unknown) => saveRun(run, { [key]: value });
  const own = `notes-${await getMeta<string>('folderDevice')}.sheafenc`;
  const seen = (await getMeta<Seen>('folderSeen')) ?? {};
  let hash = await getMeta<string>('folderHash');
  let changed = false;
  let unread = 0;
  flushEditor();

  const root = await folder.list('');
  // An unplugged drive or a fault can show a full folder as empty. Filling it again could hide the real files.
  if (stateOf(root) === 'empty' && Object.keys(seen).length) {
    throw new SyncError("The sync folder looks empty. If it shouldn't be, restart this device. Otherwise choose the folder again.");
  }

  const notesFiles = root.filter((e) => !e.directory && NOTES.test(e.name));
  for (const { name, size, modified } of notesFiles) {
    if (seen[name]?.size === size && seen[name].modified === modified) continue;
    const file = await readNotes(folder, words, name);
    if (!file) {
      // Its own file is simply written again.
      if (name === own) hash = undefined;
      else unread++;
      continue;
    }
    const { notes, notebooks, tombstones } = file.data;
    const r = await mergeQuietly({ notes, notebooks, tombstones });
    if (r.oldest !== Infinity) changed = true;
    // Someone else wrote it: a copy of this device's data with the same id. Compare with what the file holds now.
    if (name === own) hash = await digest(withoutTime(file.text));
    seen[name] = { size, modified };
    await save('folderSeen', seen);
  }
  const readAll = !unread && !root.some((e) => PLACEHOLDER.test(e.name));

  // toArray sorts by id, so the same data always gives the same text.
  const [notes, notebooks, tombstones] = await Promise.all([db.notes.toArray(), db.notebooks.toArray(), db.tombstones.toArray()]);
  const used = new Set(notes.flatMap(noteFileIds).filter((id) => ID.test(id)));
  const have = new Set([...(await db.blobs.toCollection().primaryKeys()), ...(await db.images.toCollection().primaryKeys())]);
  const attachments = (await folder.list('files')).filter((e) => !e.directory && ATTACHMENT.test(e.name));
  const stored = new Set(attachments.map((e) => ATTACHMENT.exec(e.name)![1]));
  const tooBig = new Set<string>();
  for (const id of used) {
    const path = `files/${id}.sheafenc`;
    if (stored.has(id) && !have.has(id)) {
      const file = await folder.read(path);
      const got = file && (await openFile(file, words, path).then((plain) => unpack(plain, id)).catch(() => null));
      if (!got) {
        unread++;
        continue;
      }
      const { record, bytes } = got;
      if (record.table === 'files') await mergeQuietly({ notes: [], files: [record.data], blobs: [{ id, blob: bytes }] });
      else {
        const { type: _, ...meta } = record.data;
        await mergeQuietly({ notes: [], images: [{ ...meta, blob: bytes }] });
      }
      changed = true;
    } else if (!stored.has(id) && have.has(id)) {
      const local = await localAttachment(id);
      if (!local) continue;
      if (local.bytes.size > MAX_UPLOAD) tooBig.add(id);
      else await folder.write(path, await sealFile(pack(local.record, local.bytes), words, path));
    }
  }
  warnTooBig(tooBig);

  const body = `"notes":${JSON.stringify(notes)},"notebooks":${JSON.stringify(notebooks)},"tombstones":${JSON.stringify(tombstones)},"files":[],"blobs":[],"images":[]}`;
  const text = `{"format":"clean-notes-backup","version":3,"exportedAt":${Date.now()},${body}`;
  const now = await digest(withoutTime(text));
  if (now !== hash || !notesFiles.some((e) => e.name === own)) {
    const { size, modified } = await folder.write(own, await sealFile(new Blob([text]), words, own));
    seen[own] = { size, modified };
    await save('folderSeen', seen);
  }
  await save('folderHash', now);

  // Counted from when this device first saw it unused: a file's own time says nothing about notes that are still arriving.
  const since = (await getMeta<Record<string, number>>('folderUnused')) ?? {};
  const unused: Record<string, number> = {};
  for (const id of stored) {
    if (used.has(id)) continue;
    const first = since[id] ?? Date.now();
    if (readAll && first < Date.now() - KEEP_UNUSED) await folder.remove(`files/${id}.sheafenc`);
    else unused[id] = first;
  }
  await save('folderUnused', unused);
  return { changed, unread };
}

/** Only the first one: a note can hold the same words. */
const withoutTime = (text: string) => text.replace(/"exportedAt":\d+,/, '');

// ---- Turning it on and off ----

const RUN_STATE = ['folderSeen', 'folderHash', 'folderUnread', 'folderUnused'];

/** Whether a folder is new to sync or already in use. Throws SyncError if it can't be used. */
export async function usableFolder(folder: SyncFolder): Promise<'empty' | 'synced'> {
  const state = await inspectFolder(folder);
  if (state === 'online') throw new SyncError('The files in this folder are only online. Set the folder to stay on this device in your cloud app.');
  if (state === 'other') throw new SyncError('Choose an empty folder, or the one your other devices sync with.');
  return state;
}

async function use(handle: FileSystemDirectoryHandle, words: string) {
  const folder = browserFolder(handle);
  if ((await usableFolder(folder)) === 'synced' && !(await wordsFit(folder, words))) throw new SyncError(NO_MATCH);
  await db.transaction('rw', db.meta, async () => {
    await setMeta('folderSession', uid());
    await setMeta('folderHandle', handle);
    await setMeta('folderWords', words);
    for (const key of RUN_STATE) await setMeta(key, undefined);
    if (!(await getMeta('folderDevice'))) await setMeta('folderDevice', uid());
  });
}

export async function turnOnFolder(handle: FileSystemDirectoryHandle, words: string) {
  if (await getMeta('syncToken')) throw new SyncError('Turn off server sync first.');
  await use(handle, words);
}

/** Moves to another folder with the same words and device id. */
export async function changeFolder(handle: FileSystemDirectoryHandle) {
  await use(handle, (await getMeta<string>('folderWords'))!);
}

/** The device id stays, so turning sync on again reuses the same notes file. */
export async function turnOffFolder() {
  await db.meta.bulkDelete(['folderSession', 'folderHandle', 'folderWords', 'syncedAt', ...RUN_STATE]);
}

/** Runs a pass if folder sync is on. Says whether it changed anything here. */
export async function folderSync(onResume: () => void): Promise<boolean> {
  const [stored, words, session] = await db.transaction('r', db.meta, () =>
    Promise.all([getMeta<FileSystemDirectoryHandle>('folderHandle'), getMeta<string>('folderWords'), getMeta<string>('folderSession')]));
  if (!stored || !words) return false;
  const handle = await allowedHandle(stored, 'Sync is paused until you allow access to the folder again.', onResume);
  if (!handle) return false;
  const { changed, unread } = await folderPass(browserFolder(handle), words, session);
  await saveRun(session, { folderUnread: unread, syncedAt: Date.now() });
  return changed;
}
