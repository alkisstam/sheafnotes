import 'fake-indexeddb/auto';
import { readFileSync } from 'node:fs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { baseNote, deleteForever } from '../src/lib/actions';
import { sealFile, u32, unb64 } from '../src/lib/crypto';
import { db, getMeta, setMeta } from '../src/lib/db';
import {
  browserFolder, changeFolder, folderPass, folderSync, inspectFolder, turnOffFolder, turnOnFolder, wordsFit, type SyncFolder,
} from '../src/lib/folderSync';
import { store } from '../src/lib/store';
import { enableServerSync, syncNow } from '../src/lib/sync';
import { MAX_UPLOAD, SyncError } from '../src/lib/syncShared';
import type { Note } from '../src/lib/types';

const words = 'abandon '.repeat(23) + 'art';
const otherWords = 'zoo '.repeat(23) + 'vote';
const DAY = 24 * 60 * 60 * 1000;

let writes = 0;
let lastTime = 0;
let onWrite: (() => Promise<void>) | null = null;
const notFound = () => new DOMException('Not found', 'NotFoundError');

class FakeFile {
  kind = 'file' as const;
  blob = new Blob([]);
  modified = 0;
  constructor(public name: string) {}
  async getFile() {
    return new File([this.blob], this.name, { lastModified: this.modified });
  }
  async createWritable() {
    let data = new Blob([]);
    return {
      write: async (b: Blob) => void (data = b),
      close: async () => {
        this.blob = data;
        this.modified = lastTime = Math.max(lastTime + 1, Date.now());
        writes++;
        await onWrite?.();
      },
      abort: async () => {},
    };
  }
}

/** The parts of FileSystemDirectoryHandle that folder sync uses. */
class FakeDir {
  kind = 'directory' as const;
  children = new Map<string, FakeFile | FakeDir>();
  gone = false;
  permission: PermissionState = 'granted';
  constructor(public name = 'Sheaf Notes') {}
  private check() {
    if (this.gone) throw notFound();
  }
  async *values() {
    this.check();
    yield* [...this.children.values()];
  }
  private child<T extends FakeFile | FakeDir>(name: string, make: () => T, create = false): T {
    this.check();
    const found = this.children.get(name);
    if (found) return found as T;
    if (!create) throw notFound();
    const made = make();
    this.children.set(name, made);
    return made;
  }
  async getFileHandle(name: string, o?: { create?: boolean }) {
    return this.child(name, () => new FakeFile(name), o?.create);
  }
  async getDirectoryHandle(name: string, o?: { create?: boolean }) {
    return this.child(name, () => new FakeDir(name), o?.create);
  }
  async removeEntry(name: string) {
    this.check();
    if (!this.children.delete(name)) throw notFound();
  }
  async queryPermission() {
    return this.permission;
  }
}

let dir: FakeDir;
let folder: SyncFolder;
const handle = (d: FakeDir) => d as unknown as FileSystemDirectoryHandle;

const file = (path: string, d = dir) => {
  const parts = path.split('/');
  const parent = parts.length > 1 ? (d.children.get(parts[0]) as FakeDir | undefined) : d;
  return parent?.children.get(parts.at(-1)!) as FakeFile | undefined;
};
const put = async (path: string, data: BlobPart, d = dir) => {
  const parts = path.split('/');
  const parent = parts.length > 1 ? await d.getDirectoryHandle(parts[0], { create: true }) : d;
  const f = await parent.getFileHandle(parts.at(-1)!, { create: true });
  f.blob = new Blob([data]);
  f.modified = lastTime = Math.max(lastTime + 1, Date.now());
  return f;
};

const devices = new Map<string, Record<string, unknown[]>>();
/** Runs `fn` with this device's data in the database, so several devices can take turns. */
async function asDevice<T>(name: string, fn: () => Promise<T>): Promise<T> {
  const rows = devices.get(name) ?? { meta: [{ key: 'folderDevice', value: name }] };
  for (const t of db.tables) {
    await t.clear();
    await t.bulkAdd((rows[t.name] ?? []) as never[]);
  }
  try {
    return await fn();
  } finally {
    devices.set(name, Object.fromEntries(await Promise.all(db.tables.map(async (t) => [t.name, await t.toArray()]))));
  }
}
const pass = (name: string) => asDevice(name, () => folderPass(folder, words));
const passes = async (...names: string[]) => {
  for (const n of names) await pass(n);
};
const add = (name: string, ...notes: Note[]) => asDevice(name, () => db.notes.bulkAdd(notes));
/** Sets the clock this many days ahead of the real one. */
const later = (days: number) => {
  vi.restoreAllMocks();
  const now = Date.now();
  vi.spyOn(Date, 'now').mockReturnValue(now + days * DAY);
};
const titles = (name: string) => asDevice(name, async () => (await db.notes.toArray()).map((n) => n.title).sort());

const imageNote = (id: string, title = 'With image') =>
  baseNote({ title, content: { type: 'doc', content: [{ type: 'noteImage', attrs: { imageId: id } }] } });
const addImage = (id: string, text = 'png') =>
  db.images.add({ id, name: 'holiday-photo.png', size: text.length, width: 1, height: 1, createdAt: Date.now(), blob: new Blob([text], { type: 'image/png' }) });
const addPdf = async (id: string, text = '%PDF') => {
  await db.files.add({ id, name: 'a.pdf', size: text.length, pageCount: 1, pageTexts: ['page text'], thumb: 'data:x', encrypted: false, createdAt: Date.now() });
  await db.blobs.add({ id, blob: new Blob([text], { type: 'application/pdf' }) });
};

beforeEach(() => {
  devices.clear();
  dir = new FakeDir();
  folder = browserFolder(handle(dir));
  store.getState().dismissToast();
});
afterEach(() => {
  onWrite = null;
  vi.restoreAllMocks();
});

describe('looking at a folder', () => {
  it('tells synced, online-only, empty and other folders apart', async () => {
    await put('.stfolder', '');
    await put('desktop.ini', '');
    expect(await inspectFolder(folder)).toBe('empty');
    await put('notes-x.sheafenc.drivecraft', '');
    expect(await inspectFolder(folder)).toBe('online');
    await put('notes-x.sheafenc', '');
    expect(await inspectFolder(folder)).toBe('synced');
    dir = new FakeDir();
    await put('photo.jpg', '');
    expect(await inspectFolder(browserFolder(handle(dir)))).toBe('other');
  });

  it('checks the words', async () => {
    await pass('a');
    expect(await wordsFit(folder, words)).toBe(true);
    expect(await wordsFit(folder, otherWords)).toBe(false);
  });
});

describe('a sync run', () => {
  it('moves notes, notebooks, images and PDFs', async () => {
    const note = imageNote('img1', 'Καλημέρα');
    const pdfNote = baseNote({ content: { type: 'doc', content: [{ type: 'pdfAttachment', attrs: { fileId: 'pdf1', name: 'a.pdf' } }] } });
    await asDevice('a', async () => {
      await db.notes.bulkAdd([note, pdfNote]);
      await db.notebooks.add({ id: 'nb1', name: 'Work', createdAt: 5, updatedAt: 6 });
      await addImage('img1', 'pixels');
      await addPdf('pdf1', '%PDF bytes');
    });
    await passes('a');
    expect(await pass('b')).toEqual({ changed: true, unread: 0 });
    await asDevice('b', async () => {
      expect(await db.notes.get(note.id)).toEqual(note);
      expect(await db.notebooks.toArray()).toEqual([{ id: 'nb1', name: 'Work', createdAt: 5, updatedAt: 6 }]);
      const image = (await db.images.get('img1'))!;
      expect([image.name, image.blob.type, await image.blob.text()]).toEqual(['holiday-photo.png', 'image/png', 'pixels']);
      expect(await db.files.get('pdf1')).toMatchObject({ pageTexts: ['page text'], thumb: 'data:x' });
      const pdf = (await db.blobs.get('pdf1'))!.blob;
      expect([pdf.type, await pdf.text()]).toEqual(['application/pdf', '%PDF bytes']);
    });
  });

  it('opens the files Android makes', async () => {
    const { words: theirs, android } = JSON.parse(readFileSync(new URL('./fixtures/crypto-vectors.json', import.meta.url), 'utf8')).folder;
    for (const path of Object.keys(android)) await put(path, unb64(android[path]));
    await asDevice('b', async () => {
      expect(await folderPass(folder, theirs)).toEqual({ changed: true, unread: 0 });
      expect(await db.notes.get('note-android')).toMatchObject({
        title: 'Από το κινητό', text: 'a / b', notebookId: 'nb-2', tags: ['work/clients'], pinned: true, updatedAt: 2000, trashedAt: null,
      });
      expect(await db.notebooks.get('nb-2')).toEqual({ id: 'nb-2', name: 'Work', createdAt: 5, updatedAt: 6 });
      expect((await db.tombstones.get('gone'))?.deletedAt).toBe(1500);
      const { blob } = (await db.images.get('img-2'))!;
      expect([blob.type, await blob.text()]).toEqual(['image/png', 'pixels']);
      expect(await db.files.get('pdf-2')).toMatchObject({ pageTexts: ['page text'], createdAt: 1300 });
      expect(await (await db.blobs.get('pdf-2'))!.blob.text()).toBe('%PDF bytes');
    });
  });

  it('keeps both libraries when joining', async () => {
    await add('a', baseNote({ title: 'one' }));
    await add('b', baseNote({ title: 'two' }));
    await passes('a', 'b', 'a');
    expect(await titles('a')).toEqual(['one', 'two']);
    expect(await titles('b')).toEqual(['one', 'two']);
  });

  it('settles edits and deletes, and an old file does not bring a note back', async () => {
    const t = Date.now() - 10_000;
    const note = baseNote({ title: 'first', updatedAt: t });
    await add('a', note);
    await passes('a', 'b');
    await asDevice('b', () => db.notes.update(note.id, { title: 'older edit', updatedAt: t + 1 }));
    await asDevice('a', () => db.notes.update(note.id, { title: 'newer edit', updatedAt: t + 2 }));
    await passes('b', 'a', 'b');
    expect(await titles('a')).toEqual(['newer edit']);
    expect(await titles('b')).toEqual(['newer edit']);

    const old = file('notes-b.sheafenc')!.blob;
    await asDevice('a', () => deleteForever([note.id]));
    await passes('a', 'b');
    expect(await titles('b')).toEqual([]);
    await put('notes-b.sheafenc', old);
    await passes('a');
    expect(await titles('a')).toEqual([]);
  });

  it('writes nothing when nothing changed', async () => {
    await asDevice('a', async () => {
      await db.notes.add(imageNote('img1'));
      await addImage('img1');
    });
    await add('b', baseNote());
    await passes('a', 'b', 'a', 'b');
    const before = writes;
    await passes('a', 'b', 'a', 'b');
    expect(writes).toBe(before);
    expect(await pass('a')).toEqual({ changed: false, unread: 0 });
  });

  it('reads a changed file with an older time', async () => {
    const note = baseNote({ title: 'first', updatedAt: 1000 });
    await add('b', note);
    await passes('b', 'a');
    const { size } = file('notes-b.sheafenc')!.blob;
    await asDevice('b', () => db.notes.update(note.id, { title: 'later', updatedAt: 2000 }));
    await pass('b');
    expect(file('notes-b.sheafenc')!.blob.size).toBe(size);
    file('notes-b.sheafenc')!.modified = 5;
    await pass('a');
    expect(await titles('a')).toEqual(['later']);
  });

  it('skips a half-copied notes file, and reads it once it is whole', async () => {
    await add('a', baseNote({ title: 'mine' }));
    await add('b', baseNote({ title: 'theirs' }));
    await pass('b');
    const whole = file('notes-b.sheafenc')!.blob;
    await put('notes-b.sheafenc', whole.slice(0, whole.size - 10));
    expect((await pass('a')).unread).toBe(1);
    expect(await titles('a')).toEqual(['mine']);
    await put('notes-b.sheafenc', whole);
    expect((await pass('a')).unread).toBe(0);
    expect(await titles('a')).toEqual(['mine', 'theirs']);
  });

  it('counts files that open but hold something else as unread', async () => {
    await put('notes-c.sheafenc', await sealFile(new Blob(['{"format":"other"}']), words, 'notes-c.sheafenc'));
    const head = new TextEncoder().encode(JSON.stringify({ table: 'images', data: { id: 'another', type: 'image/png' } }));
    await put('files/img1.sheafenc', await sealFile(new Blob([u32(head.length), head, 'png']), words, 'files/img1.sheafenc'));
    await add('a', imageNote('img1'));
    expect((await pass('a')).unread).toBe(2);
    expect(await asDevice('a', () => db.images.count())).toBe(0);
  });

  it('fetches an image that arrives late', async () => {
    await asDevice('a', async () => {
      await db.notes.add(imageNote('img1'));
      await addImage('img1');
    });
    await pass('a');
    const image = file('files/img1.sheafenc')!.blob;
    await folder.remove('files/img1.sheafenc');
    expect(await pass('b')).toEqual({ changed: true, unread: 0 });
    expect(await asDevice('b', () => db.images.count())).toBe(0);
    await put('files/img1.sheafenc', image);
    expect(await pass('b')).toEqual({ changed: true, unread: 0 });
    expect(await asDevice('b', () => db.images.count())).toBe(1);
  });

  it('rejects swapped attachments', async () => {
    await asDevice('a', async () => {
      await db.notes.bulkAdd([imageNote('a1'), imageNote('b1')]);
      await addImage('a1');
      await addImage('b1');
    });
    await pass('a');
    const [a, b] = [file('files/a1.sheafenc')!.blob, file('files/b1.sheafenc')!.blob];
    await put('files/a1.sheafenc', b);
    await put('files/b1.sheafenc', a);
    expect((await pass('b')).unread).toBe(2);
    expect(await asDevice('b', () => db.images.count())).toBe(0);
  });

  it('ignores conflict copies', async () => {
    await add('b', baseNote({ title: 'theirs' }));
    await pass('b');
    const copy = file('notes-b.sheafenc')!.blob;
    await folder.remove('notes-b.sheafenc');
    await put('notes-b (1).sheafenc', copy);
    await put('notes-b.sync-conflict-1.sheafenc', copy);
    expect((await pass('a')).unread).toBe(0);
    expect(await titles('a')).toEqual([]);
  });

  it("carries a locked note's PDF, and keeps its file", async () => {
    const vault = { id: 'v', salt: '', iterations: 1, iv: '', key: '' };
    await asDevice('a', async () => {
      await db.notes.add(baseNote({ locked: { v: 1, vault, iv: '', data: '' }, fileIds: ['p1'] }));
      await addPdf('p1');
    });
    await passes('a', 'b');
    expect(await asDevice('b', () => db.blobs.count())).toBe(1);
    later(8);
    for (const name of ['a', 'b']) {
      await pass(name);
      expect(file('files/p1.sheafenc')).toBeDefined();
    }
  });

  it('cleans up files only after 7 days unused, and only when every notes file was read', async () => {
    await pass('a');
    await put('files/old.sheafenc', 'x');
    await put('files/old (1).sheafenc', 'x');
    file('files/old.sheafenc')!.modified = Date.now() - 30 * DAY;
    await pass('a');
    later(6);
    await pass('a');
    expect(file('files/old.sheafenc')).toBeDefined();
    later(8);
    await put('notes-c.sheafenc', 'half');
    await pass('a');
    expect(file('files/old.sheafenc')).toBeDefined();
    await folder.remove('notes-c.sheafenc');
    await put('notes-c.sheafenc.drivecraft', '');
    await pass('a');
    expect(file('files/old.sheafenc')).toBeDefined();
    await folder.remove('notes-c.sheafenc.drivecraft');
    await pass('a');
    expect(file('files/old.sheafenc')).toBeUndefined();
    expect(file('files/old (1).sheafenc')).toBeDefined();
  });

  it('starts the 7 days again when a file was used in between', async () => {
    await pass('a');
    await put('files/img1.sheafenc', 'x');
    await pass('a');
    later(4);
    const note = imageNote('img1');
    await add('a', note);
    await pass('a');
    await asDevice('a', () => deleteForever([note.id]));
    later(8);
    await pass('a');
    expect(file('files/img1.sheafenc')).toBeDefined();
  });

  it('repairs a wrong clean-up', async () => {
    await asDevice('a', async () => {
      await db.notes.add(imageNote('img1'));
      await addImage('img1');
    });
    await pass('a');
    await folder.remove('files/img1.sheafenc');
    await pass('a');
    expect(file('files/img1.sheafenc')).toBeDefined();
  });

  it('settles when two devices share one id', async () => {
    const shared = (name: string, note: Note) =>
      asDevice(name, async () => {
        await setMeta('folderDevice', 'same');
        await db.notes.add(note);
      });
    await shared('a', baseNote({ title: 'one' }));
    await shared('b', baseNote({ title: 'two' }));
    await pass('b');
    const onlyTwo = file('notes-same.sheafenc')!.blob;
    await passes('a', 'b');
    expect(await titles('a')).toEqual(['one', 'two']);
    expect(await titles('b')).toEqual(['one', 'two']);
    // The other copy of this device, not having seen the last write, puts its shorter file over it.
    await put('notes-same.sheafenc', onlyTwo);
    await passes('a', 'c');
    expect(await titles('c')).toEqual(['one', 'two']);
    await passes('b', 'a');
    const before = writes;
    await passes('a', 'b', 'a', 'b');
    expect(writes).toBe(before);
  });

  it('writes its own file again when that was damaged or removed', async () => {
    await add('a', baseNote({ title: 'mine' }));
    await pass('a');
    await put('notes-a.sheafenc', 'damaged');
    expect((await pass('a')).unread).toBe(0);
    await pass('b');
    expect(await titles('b')).toEqual(['mine']);
    await folder.remove('notes-a.sheafenc');
    await pass('a');
    expect(file('notes-a.sheafenc')).toBeDefined();
  });

  it('keeps names and text out of the folder', async () => {
    await asDevice('a', async () => {
      await db.notes.add(imageNote('img1', 'Secret title'));
      await addImage('img1');
    });
    await pass('a');
    for (const path of ['notes-a.sheafenc', 'files/img1.sheafenc']) {
      const text = await file(path)!.blob.text();
      expect(text).not.toContain('Secret title');
      expect(text).not.toContain('holiday-photo');
    }
  });

  it('leaves out files over 200 MB, and says so', async () => {
    await asDevice('a', async () => {
      await db.notes.add(baseNote({ content: { type: 'doc', content: [{ type: 'pdfAttachment', attrs: { fileId: 'big', name: 'a.pdf' } }] } }));
      await addPdf('big');
      vi.spyOn(db.blobs, 'get').mockResolvedValue({ id: 'big', blob: { size: MAX_UPLOAD + 1 } as Blob } as never);
      await folderPass(folder, words);
    });
    expect(file('files/big.sheafenc')).toBeUndefined();
    expect(file('notes-a.sheafenc')).toBeDefined();
    expect(store.getState().toast?.message).toContain('over 200 MB');
  });
});

describe('when the folder is not there', () => {
  it('stops without writing or touching notes when it is gone', async () => {
    await add('a', baseNote({ title: 'mine' }));
    await pass('a');
    dir.gone = true;
    const before = writes;
    await expect(pass('a')).rejects.toBeInstanceOf(SyncError);
    expect(writes).toBe(before);
    expect(await titles('a')).toEqual(['mine']);
  });

  it('stops when a folder it knows is suddenly empty, until that is chosen again', async () => {
    await add('a', baseNote({ title: 'mine' }));
    await pass('a');
    dir.children.clear();
    await put('.stfolder', '');
    const before = writes;
    await expect(pass('a')).rejects.toThrow('looks empty');
    expect(writes).toBe(before);
    expect(await titles('a')).toEqual(['mine']);
    await asDevice('a', async () => {
      await setMeta('folderWords', words);
      await changeFolder(handle(dir));
    });
    await pass('a');
    expect(file('notes-a.sheafenc')).toBeDefined();
  });
});

describe('turning it on, moving and off', () => {
  it('moves to an empty folder with the same words, and refuses one with other words', async () => {
    await asDevice('a', async () => {
      await db.notes.add(imageNote('img1'));
      await addImage('img1');
      await turnOnFolder(handle(dir), words);
      await folderPass(folder, words);

      const foreign = new FakeDir('foreign');
      await put('notes-z.sheafenc', await sealFile(new Blob(['{}']), otherWords, 'notes-z.sheafenc'), foreign);
      await expect(changeFolder(handle(foreign))).rejects.toBeInstanceOf(SyncError);
      expect((await getMeta<FakeDir>('folderHandle'))?.name).toBe('Sheaf Notes');
      expect(await getMeta('folderHash')).toBeDefined();

      const next = new FakeDir('next');
      await changeFolder(handle(next));
      expect((await getMeta<FakeDir>('folderHandle'))?.name).toBe('next');
      expect(await getMeta('folderWords')).toBe(words);
      await folderPass(browserFolder(handle(next)), words);
      expect(file('notes-a.sheafenc', next)).toBeDefined();
      expect(file('files/img1.sheafenc', next)).toBeDefined();
    });
  });

  it('forgets what an unfinished run saw once the folder changes', async () => {
    await asDevice('a', async () => {
      await turnOnFolder(handle(dir), words);
      const next = new FakeDir('next');
      onWrite = async () => {
        onWrite = null;
        await changeFolder(handle(next));
      };
      await folderPass(folder, words);
      expect(await getMeta('folderSeen')).toBeUndefined();
      expect(await getMeta('folderHash')).toBeUndefined();
      await folderPass(browserFolder(handle(next)), words);
      expect(file('notes-a.sheafenc', next)).toBeDefined();
    });
  });

  it('drops a run that began with the old folder while it was being changed', async () => {
    await asDevice('a', async () => {
      await turnOnFolder(handle(dir), words);
      await folderPass(folder, words);
      const next = new FakeDir('next');
      const get = db.meta.get.bind(db.meta);
      vi.spyOn(db.meta, 'get').mockImplementation(((key: string) =>
        key === 'folderHandle' ? Promise.resolve({ key, value: dir }) : get(key)) as never);
      vi.spyOn(dir, 'queryPermission').mockImplementation(async () => {
        await changeFolder(handle(next));
        return 'granted';
      });
      await folderSync(() => {});
      expect(await getMeta('folderSeen')).toBeUndefined();
      expect(await getMeta('folderHash')).toBeUndefined();
      expect(await getMeta('syncedAt')).toBeUndefined();
    });
  });

  it('refuses a folder with other files or other words', async () => {
    await asDevice('a', async () => {
      await put('photo.jpg', '');
      await expect(turnOnFolder(handle(dir), words)).rejects.toThrow('Choose an empty folder');
      await folder.remove('photo.jpg');
      await folderPass(folder, otherWords);
      await expect(turnOnFolder(handle(dir), words)).rejects.toThrow("don't match");
      expect(await getMeta('folderHandle')).toBeUndefined();
    });
  });

  it('uses a server or a folder, never both', async () => {
    await asDevice('a', async () => {
      await setMeta('syncToken', 'secret');
      await expect(turnOnFolder(handle(dir), words)).rejects.toBeInstanceOf(SyncError);
      await setMeta('syncToken', undefined);
      await turnOnFolder(handle(dir), words);
      await expect(enableServerSync('secret')).rejects.toBeInstanceOf(SyncError);
      expect(await getMeta('syncToken')).toBeUndefined();
    });
  });

  it('keeps the device id, and nothing else, after turning off', async () => {
    await asDevice('a', async () => {
      await db.meta.clear();
      await turnOnFolder(handle(dir), words);
      await folderPass(folder, words);
      const id = await getMeta('folderDevice');
      expect(id).toMatch(/^[\w-]{1,100}$/);
      await turnOffFolder();
      expect(await db.meta.toArray()).toEqual([{ key: 'folderDevice', value: id }]);
      await turnOnFolder(handle(dir), words);
      expect(await getMeta('folderDevice')).toBe(id);
    });
  });
});

describe('from the app', () => {
  /** The database cannot store a fake handle's methods, so hand it out here. */
  const storedHandle = () => {
    const get = db.meta.get.bind(db.meta);
    vi.spyOn(db.meta, 'get').mockImplementation(((key: string) =>
      key === 'folderHandle' ? Promise.resolve({ key, value: dir }) : get(key)) as never);
  };

  it('syncs through the folder when one is set', async () => {
    await asDevice('a', async () => {
      await db.notes.add(baseNote());
      await turnOnFolder(handle(dir), words);
      storedHandle();
      await syncNow();
      expect(file('notes-a.sheafenc')).toBeDefined();
      expect(await getMeta('folderUnread')).toBe(0);
      expect(await getMeta<number>('syncedAt')).toBeGreaterThan(Date.now() - 60_000);
      expect(store.getState().toast).toBeNull();
    });
  });

  it('waits for permission, and says so', async () => {
    await asDevice('a', async () => {
      await turnOnFolder(handle(dir), words);
      storedHandle();
      dir.permission = 'prompt';
      expect(await folderSync(() => {})).toBe(false);
      expect(dir.children.size).toBe(0);
      expect(store.getState().toast).toMatchObject({
        message: 'Sync is paused until you allow access to the folder again.',
        action: { label: 'Resume' },
      });
    });
  });

  it('does nothing when folder sync is off', async () => {
    await asDevice('a', async () => {
      expect(await folderSync(() => {})).toBe(false);
      expect(await getMeta('syncedAt')).toBeUndefined();
    });
  });
});
