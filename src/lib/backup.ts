import { collectOrphanFiles, flushEditor } from './actions';
import { decryptBlob, deriveKey, encryptBlob, isEncryptedBackup, newBackupHeader, random, readBackupHeader, unb64, WrongPassword } from './crypto';
import { db, getMeta, setMeta } from './db';
import { dateKey } from './dates';
import { saveBlob } from './files';
import { store } from './store';
import type { Note, NoteImage, Notebook, PdfBlob, PdfFile, Tombstone } from './types';

const FORMAT = 'clean-notes-backup';
// Restore reads the file as one string, and Chrome strings stop at about 512 million characters.
const MAX_RESTORE_BYTES = 500 * 1024 * 1024;

export const toBase64 = (blob: Blob) =>
  new Promise<string>((resolve, reject) => {
    const r = new FileReader();
    r.onload = () => resolve(String(r.result).split(',')[1] ?? '');
    r.onerror = () => reject(r.error);
    r.readAsDataURL(blob);
  });

function fromBase64(b64: string, type = 'application/pdf'): Blob {
  const bin = atob(b64);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  return new Blob([bytes], { type });
}

/** A single readable JSON file holding every note, notebook, PDF and image. */
export async function buildBackup(): Promise<Blob> {
  flushEditor();
  const [notes, notebooks, files, blobs, images, tombstones] = await Promise.all([
    db.notes.toArray(),
    db.notebooks.toArray(),
    db.files.toArray(),
    db.blobs.toArray(),
    db.images.toArray(),
    db.tombstones.toArray(),
  ]);
  // Built as parts so large PDF libraries never become one giant string.
  const parts: BlobPart[] = [
    `{"format":${JSON.stringify(FORMAT)},"version":3,"exportedAt":${Date.now()},"notes":${JSON.stringify(notes)},"notebooks":${JSON.stringify(notebooks)},"tombstones":${JSON.stringify(tombstones)},"files":${JSON.stringify(files)},"blobs":[`,
  ];
  for (let i = 0; i < blobs.length; i++) {
    parts.push(`${i ? ',' : ''}{"id":${JSON.stringify(blobs[i].id)},"data":"`, await toBase64(blobs[i].blob), '"}');
  }
  parts.push('],"images":[');
  for (let i = 0; i < images.length; i++) {
    const { blob, ...meta } = images[i];
    parts.push(`${i ? ',' : ''}${JSON.stringify({ ...meta, type: blob.type })}`.slice(0, -1), ',"data":"', await toBase64(blob), '"}');
  }
  parts.push(']}');
  return new Blob(parts, { type: 'application/json' });
}

const warnIfTooLarge = (size: number) => {
  if (size <= MAX_RESTORE_BYTES) return;
  store.getState().showToast({
    message: `This backup is ${Math.round(size / 1024 / 1024)} MB, too large to restore in one file. Keep it, and remove large PDFs to make a restorable one.`,
    sticky: true,
  });
};

/** Thrown when a backup is encrypted and no password or key was given. */
export class NeedsPassword extends Error {
  constructor() {
    super('This backup is encrypted. Enter its password to restore it.');
  }
}

/** Encrypts a backup with a key derived from the password and a fresh salt. */
export async function encryptBackup(backup: Blob, password: string): Promise<Blob> {
  const salt = random(16);
  const header = newBackupHeader(salt);
  return encryptBlob(backup, await deriveKey(password, salt, header.iterations), header);
}

/** The backup JSON in an encrypted backup. Throws WrongPassword. */
export async function decryptBackup(file: Blob, password: string): Promise<Blob> {
  const { header } = await readBackupHeader(file);
  return decryptBlob(file, await deriveKey(password, unb64(header.salt), header.iterations));
}

/** Saves a backup file; with a password, an encrypted one. */
export async function exportBackup(password?: string) {
  const backup = await buildBackup();
  if (password) saveBlob(await encryptBackup(backup, password), `sheaf-notes-backup-${dateKey()}.sheafenc`);
  else saveBlob(backup, `sheaf-notes-backup-${dateKey()}.json`);
  warnIfTooLarge(backup.size);
}

export interface Snapshot {
  notes: Note[];
  notebooks?: Notebook[];
  /** Absent from backups made before sync existed. */
  tombstones?: Tombstone[];
  files?: PdfFile[];
  blobs?: PdfBlob[];
  images?: NoteImage[];
}

export interface MergeResult {
  added: number;
  updated: number;
  skipped: number;
  deleted: number;
  /** Edit time of the oldest row this merge brought in, or Infinity if none. */
  oldest: number;
}

const editTime = (row: Note | Notebook) => row.updatedAt ?? row.createdAt;

/** Merges another device's data into this one. Per row the newer edit wins, and a delete counts as an edit. */
export async function mergeSnapshot(data: Snapshot): Promise<MergeResult> {
  const r: MergeResult = { added: 0, updated: 0, skipped: 0, deleted: 0, oldest: Infinity };
  const took = (time: number) => (r.oldest = Math.min(r.oldest, time));
  await db.transaction('rw', [db.notes, db.notebooks, db.files, db.blobs, db.images, db.tombstones], async () => {
    const dead = new Map((await db.tombstones.toArray()).map((t) => [t.id, t]));
    const diedAt = (id: string) => dead.get(id)?.deletedAt ?? -1;
    const incoming = (data.tombstones ?? []).filter((t) => t.deletedAt > diedAt(t.id));
    await db.tombstones.bulkPut(incoming);
    incoming.forEach((t) => took(t.deletedAt));
    incoming.forEach((t) => dead.set(t.id, t));
    const alive = (row: Note | Notebook) => diedAt(row.id) < editTime(row);

    for (const nb of data.notebooks ?? []) {
      if (!alive(nb)) continue;
      const cur = await db.notebooks.get(nb.id);
      if (cur && editTime(nb) <= editTime(cur)) continue;
      await db.notebooks.put(nb);
      took(editTime(nb));
    }
    const haveFiles = new Set(await db.files.toCollection().primaryKeys());
    const haveImages = new Set(await db.images.toCollection().primaryKeys());
    for (const f of [...(data.files ?? []).filter((f) => !haveFiles.has(f.id)), ...(data.images ?? []).filter((i) => !haveImages.has(i.id))]) {
      took(f.createdAt);
    }
    await db.files.bulkPut(data.files ?? []);
    await db.blobs.bulkPut(data.blobs ?? []);
    await db.images.bulkPut(data.images ?? []);
    for (const note of data.notes) {
      const cur = await db.notes.get(note.id);
      if (!alive(note) || (cur && note.updatedAt <= cur.updatedAt)) {
        r.skipped++;
        continue;
      }
      if (cur) r.updated++;
      else r.added++;
      took(note.updatedAt);
      await db.notes.put(note);
    }
    for (const t of incoming) {
      const table = t.table === 'notes' ? db.notes : db.notebooks;
      const cur = await table.get(t.id);
      if (cur && !alive(cur)) {
        await table.delete(t.id);
        r.deleted++;
      }
    }
  });
  if (r.deleted) await collectOrphanFiles();
  return r;
}

export interface BackupFile {
  format: string;
  notes: Note[];
  notebooks: Notebook[];
  tombstones?: Tombstone[];
  files: PdfFile[];
  blobs: { id: string; data: string }[];
  /** Absent from backups made before images existed. */
  images?: (Omit<NoteImage, 'blob'> & { type: string; data: string })[];
}

/** The contents of a backup's JSON. Throws if it is something else. */
export function parseBackup(text: string): BackupFile {
  let data: BackupFile;
  try {
    data = JSON.parse(text);
  } catch {
    throw new Error('That file is not valid JSON.');
  }
  const validNote = (n: Note) =>
    typeof n?.id === 'string' && n.content?.type === 'doc' && Array.isArray(n.tags) && typeof n.updatedAt === 'number';
  if (data?.format !== FORMAT || !Array.isArray(data.notes) || !data.notes.every(validNote)) {
    throw new Error('That file is not a Sheaf Notes backup.');
  }
  return data;
}

/** Merges a backup file into this device. An encrypted one needs its password, or the key derived from it. */
export async function importBackup(input: Blob, secret?: { password?: string; key?: CryptoKey }): Promise<MergeResult> {
  let file = input;
  if (await isEncryptedBackup(file)) {
    if (secret?.key) file = await decryptBlob(file, secret.key);
    else if (secret?.password) file = await decryptBackup(file, secret.password);
    else throw new NeedsPassword();
  }
  if (file.size > MAX_RESTORE_BYTES) throw new Error('That backup is too large for this browser to restore.');
  const data = parseBackup(await file.text());
  const r = await mergeSnapshot({
    notes: data.notes,
    notebooks: data.notebooks,
    tombstones: data.tombstones,
    files: data.files,
    blobs: (data.blobs ?? []).map((b) => ({ id: b.id, blob: fromBase64(b.data) })),
    images: (data.images ?? []).map(({ data: b64, type, ...meta }) => ({ ...meta, blob: fromBase64(b64, type) })),
  });
  // Rows from a file keep their old edit times, so move the sync push marker back far enough to send them on.
  const pushFrom = await getMeta<number>('lastPushAt');
  if (pushFrom !== undefined && r.oldest <= pushFrom) await setMeta('lastPushAt', r.oldest - 1);
  return r;
}

// File System Access API, Chromium desktop only. Its permission methods are missing from TypeScript's DOM types.
export interface Permissions {
  queryPermission(o: { mode: 'readwrite' }): Promise<PermissionState>;
  requestPermission(o: { mode: 'readwrite' }): Promise<PermissionState>;
}
type BackupHandle = FileSystemFileHandle & Permissions & {
  createWritable(): Promise<{ write(b: Blob): Promise<void>; close(): Promise<void> }>;
};

export const autoBackupSupported = typeof window !== 'undefined' && 'showSaveFilePicker' in window;

/** Asks for the file to keep updated. Choosing an existing backup, like one in a shared cloud folder, merges it first. */
export async function chooseBackupFile() {
  const picker = (window as unknown as { showSaveFilePicker(o: object): Promise<BackupHandle> }).showSaveFilePicker;
  const handle = await picker({
    suggestedName: 'sheaf-notes-backup.json',
    types: [{ description: 'Sheaf Notes backup', accept: { 'application/json': ['.json'], 'application/octet-stream': ['.sheafenc'] } }],
  });
  await setMeta('backupFile', handle);
  await setMeta('backupWrittenAt', 0);
}

export const stopAutoBackup = () =>
  Promise.all([setMeta('backupFile', undefined), setMeta('backupWrittenAt', undefined), setMeta('backupKey', undefined)]);

/** Key for an encrypted auto-backup file. The CryptoKey cannot be exported, and the password itself is never stored. */
interface BackupKey {
  key: CryptoKey;
  salt: string;
  iterations: number;
}

export const autoBackupEncrypted = async () => Boolean(await getMeta<BackupKey>('backupKey'));

async function storeBackupKey(password: string, salt: Uint8Array<ArrayBuffer>, iterations: number) {
  const key = await deriveKey(password, salt, iterations);
  await setMeta('backupKey', { key, salt: newBackupHeader(salt, iterations).salt, iterations } satisfies BackupKey);
}

/** Turns encryption of the auto-backup file on with this password, or off with null. The next write applies it. */
export async function setAutoBackupPassword(password: string | null) {
  if (password === null) await setMeta('backupKey', undefined);
  else {
    const header = newBackupHeader(random(16));
    await storeBackupKey(password, unb64(header.salt), header.iterations);
  }
}

let askedForFilePassword = false;

/** The file was encrypted elsewhere, with a password this device has not been given. */
function askForFilePassword(file: Blob, onResume: () => void) {
  if (askedForFilePassword) return;
  askedForFilePassword = true;
  const s = store.getState();
  s.showToast({
    message: 'The auto-backup file is encrypted. Auto-backup is paused until you enter its password.',
    sticky: true,
    action: {
      label: 'Enter password',
      run: () =>
        s.setDialog({
          kind: 'password',
          title: 'Auto-backup file password',
          body: 'Enter the password the auto-backup file was encrypted with on your other device.',
          confirm: 'Continue',
          onCancel: () => (askedForFilePassword = false),
          onSubmit: async (pw) => {
            const { header } = await readBackupHeader(file);
            try {
              await decryptBackup(file, pw);
            } catch (e) {
              return e instanceof WrongPassword ? 'That password is not right.' : (e as Error).message;
            }
            await storeBackupKey(pw, unb64(header.salt), header.iterations);
            askedForFilePassword = false;
            onResume();
            return null;
          },
        }),
    },
  });
}

const askedToResume = new Set<string>();

/** The handle, if this tab may write to it. After a reload the browser wants a click before granting that again. */
export async function allowedHandle<H extends FileSystemHandle>(handle: H, message: string, onResume: () => void): Promise<H | null> {
  const permissions = handle as H & Permissions;
  if ((await permissions.queryPermission({ mode: 'readwrite' })) === 'granted') return handle;
  if (!askedToResume.has(message)) {
    askedToResume.add(message);
    store.getState().showToast({
      message,
      sticky: true,
      action: {
        label: 'Resume',
        run: () =>
          void permissions.requestPermission({ mode: 'readwrite' }).then((p) => {
            if (p !== 'granted') return;
            // One toast shows at a time, so a message this one replaced has to be asked again.
            askedToResume.clear();
            onResume();
          }),
      },
    });
  }
  return null;
}

async function backupHandle(onResume: () => void): Promise<BackupHandle | null> {
  const handle = await getMeta<BackupHandle>('backupFile');
  return handle ? allowedHandle(handle, 'Auto-backup is paused until you allow access to the file again.', onResume) : null;
}

/** Merges the file if another device changed it since this one last wrote it. */
export async function pullFromFile(onResume: () => void): Promise<boolean> {
  const handle = await backupHandle(onResume);
  if (!handle) return false;
  const file = await handle.getFile();
  if (!file.size || file.lastModified <= ((await getMeta<number>('backupWrittenAt')) ?? 0)) return false;
  let key: CryptoKey | undefined;
  if (await isEncryptedBackup(file)) {
    const stored = await getMeta<BackupKey>('backupKey');
    const { header } = await readBackupHeader(file);
    if (!stored || stored.salt !== header.salt) {
      askForFilePassword(file, onResume);
      return false;
    }
    key = stored.key;
  }
  const r = await importBackup(file, { key });
  return r.added + r.updated + r.deleted > 0;
}

export async function pushToFile(onResume: () => void) {
  const handle = await backupHandle(onResume);
  if (!handle) return;
  const stored = await getMeta<BackupKey>('backupKey');
  // Another device encrypted the file with a password this one lacks; overwriting it would undo their changes.
  const cur = await handle.getFile();
  if (cur.size && cur.lastModified > ((await getMeta<number>('backupWrittenAt')) ?? 0) && (await isEncryptedBackup(cur))) {
    if (!stored || stored.salt !== (await readBackupHeader(cur)).header.salt) return;
  }
  const backup = await buildBackup();
  const out = stored ? await encryptBlob(backup, stored.key, newBackupHeader(unb64(stored.salt), stored.iterations)) : backup;
  const w = await handle.createWritable();
  await w.write(out);
  await w.close();
  await setMeta('backupWrittenAt', (await handle.getFile()).lastModified);
  await setMeta('backupWrittenTime', Date.now());
  if (!warnedLarge && backup.size > MAX_RESTORE_BYTES) {
    warnedLarge = true;
    warnIfTooLarge(backup.size);
  }
}

let warnedLarge = false;
