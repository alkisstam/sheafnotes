# Folder Sync Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Sync Sheaf Notes devices through a folder the user already has, encrypted with 24 words, with no server or account.

**Architecture:** Each device writes one encrypted notes file (an ordinary backup without attachments) and one encrypted file per PDF or image. Every device reads all notes files and merges them with the merge that server sync already uses. The same sync run is written twice, in TypeScript and Kotlin, over a small folder interface that tests replace with a fake.

**Tech Stack:** TypeScript, React, Dexie, File System Access API, Electron; Kotlin, Compose, Room, WorkManager, Storage Access Framework; Vitest, JUnit with Robolectric.

**Spec:** `docs/superpowers/specs/2026-12-30-folder-sync-design.md`

## Global Constraints

- No new dependency, on either platform.
- No code copied from Ardia (GPL-3.0).
- File names, exactly: `notes-<device id>.sheafenc` and `files/<attachment id>.sheafenc`. Ids match `[\w-]{1,100}`. Any other name is ignored when reading.
- Encryption: existing `SHEAFENC` format, `iterations: 1`, a new random salt per file, header field `name` equal to the path in the folder.
- Password for every file: the 24 words, lower case, joined with single spaces.
- Attachment limit: the existing 200 MB. Unused attachment files are deleted after 7 days.
- A device uses the server or a folder, never both.
- Web and Android use the same names, wording and rules. User-facing text is copied from the spec.
- No comments unless the reason isn't obvious. No docstrings on new code beyond what neighbouring code needs.
- Commit steps apply only if the user has said to commit as we go. Work on a branch, never on `master`. Never add `graft/`. Commit messages end with the session's attribution line.

Commands:

- Web tests: `npm test`. Types: `npx tsc --noEmit`.
- Android tests: `cd android && ANDROID_HOME=$HOME/Android/Sdk JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew testDebugUnitTest`

## Review Focus

1. **Words pasted from a numbered list, with capitals or line breaks** ("1 Simple\n2 sell"): accepted. Task 2.
2. **Joining with notes already on the device:** both sets of notes are kept, on both devices. Tasks 3 and 5.
3. **The folder disappears** (drive not mounted, permission removed): sync stops with a message, nothing is created, no note is touched. Tasks 3 and 5.
4. **A locked note with a PDF:** the PDF reaches the other device and clean-up leaves it alone, although the note's content can't be read. Tasks 3 and 5.
5. **A changed file with an older modified time,** as some cloud apps produce: still read. Tasks 3 and 5.

## Files

| File | Responsibility |
|---|---|
| `shared/words.txt` (new) | BIP39 English list, one copy for both platforms |
| `src/lib/words.ts`, `Words.kt` (new) | Words to and from key bytes |
| `src/lib/syncShared.ts` (new) | `SyncError`, `MAX_UPLOAD` and the "too large" message, moved out of `sync.ts` |
| `src/lib/folderSync.ts` (new) | Folder interface, browser folder, sync run, turning on and off |
| `src/components/FolderSync.tsx` (new) | Folder part of Settings → Sync, and the words dialogs |
| `FolderSync.kt` (new) | Folder interface, Android folder, sync run |
| `FolderScreen.kt` (new) | Android screens for choosing a folder and entering or showing words |

Kotlin files are in `android/app/src/main/java/io/cleannotes/app/`, their tests in `android/app/src/test/java/io/cleannotes/app/`.

---

### Task 1: The four tests

Throwaway work. Nothing from this task is kept except the results. **If any answer is no, stop and take it to the user: it changes the design.**

**Files:**
- Modify: `docs/superpowers/specs/2026-12-30-folder-sync-design.md` (add a "Results" list under "To prove first")

- [x] **Step 1: Desktop folder access after a restart**

Use a separate profile, so the user's own notes are not touched:

```bash
npm run build -- --mode desktop && npx electron . --user-data-dir="$HOME/.cache/sheaf-spike"
```

In the developer tools console, pick a folder with `showDirectoryPicker({ mode: 'readwrite' })`, write a file in it, and store the handle in a new IndexedDB database called `spike`. Quit from the tray and start again. Read the handle back.

Pass: `queryPermission({ mode: 'readwrite' })` returns `granted` with no prompt, and rewriting the file works.

- [x] **Step 2: DriveCraft in both directions** (done with rclone as the other device, and one rewrite)

This writes to the user's Google Drive, so ask first. Create `~/DriveCraft/Google Drive/Sheaf spike/`. From the app of step 1, write a 5 MB file there and rewrite it three times, a minute apart. Then have the user replace that file and add another through drive.google.com.

Pass: Drive shows the last rewrite as one file (no "(1)" copies, no leftover `.crswap` file), and both web changes appear locally without restarting DriveCraft. Note how long each direction takes.

- [x] **Step 3: Android folder access in the background** (the restart is left to Task 7)

Needs the user's phone, with Syncthing sharing a folder with the computer. On a throwaway branch `spike/folder`, add a debug button that opens `ACTION_OPEN_DOCUMENT_TREE`, calls `takePersistableUriPermission` for read and write, and schedules a one-time worker 2 minutes later. The worker lists the folder, writes `spike.tmp`, renames it to `spike.sheafenc` with `DocumentsContract.renameDocument`, then repeats the write over the existing file.

Install it as a separate debug app if the signature differs. Don't uninstall the user's app: that would delete its notes.

Pass: with the app swiped away, the worker finishes both rounds, exactly one `spike.sheafenc` exists, and it reaches the computer. Repeat after restarting the phone.

If renaming over an existing file makes a second file, record that `write` must delete the old file first. This is not a "no".

- [x] **Step 4: An image that arrives after its note**

Web: in `npm run dev`, open a note containing a `noteImage` whose id is not in `db.images`, then add the image to `db.images`. Android: do the same by adding the attachment row and its bytes while the note is open.

Pass: the image shows at once, or after reopening the note.

- [x] **Step 5: Record and clean up**

Write each result, with date and versions, into the spec. Delete `~/.cache/sheaf-spike`, the spike folders (ask before deleting the one in Drive) and the spike branch. Show the user the results before Task 2.

---

### Task 2: Words and file format

**Files:**
- Create: `shared/words.txt`, `src/lib/words.ts`, `Words.kt`
- Modify: `src/lib/crypto.ts`, `Crypto.kt`, `android/app/build.gradle.kts` (add `../../shared` as a Java resources folder of `main`), `tests/fixtures/crypto-vectors.json`
- Test: `tests/words.test.ts`, `tests/crypto.test.ts`, `WordsTest.kt`, `CryptoTest.kt`

**Interfaces:**
- Produces, web:
  - `newWords(): Promise<string>`
  - `toWords(entropy: Uint8Array<ArrayBuffer>): Promise<string>`
  - `parseWords(text: string): Promise<string | null>` returns the clean password form, or null if a word is unknown, the count isn't 24 or the checksum is wrong
  - `BackupHeader.name?: string`
  - `sealFile(data: Blob, words: string, name: string): Promise<Blob>`
  - `openFile(file: Blob, words: string, name: string): Promise<Blob>` throws `WrongPassword` for wrong words, damage or a different name
- Produces, Android:
  - `Words.new(): String`, `Words.of(entropy: ByteArray): String`, `Words.parse(text: String): String?`
  - `EncryptingOutputStream(out, password, iterations, chunk, name: String? = null)`
  - `DecryptingInputStream(input, password, name: String? = null)`, which throws `WrongPassword` if a name is given and differs

- [x] **Step 1: Get the word list**

Ask the user, then download `bip-0039/english.txt` from `github.com/bitcoin/bips` (about 13 KB) to `shared/words.txt`. The tests below check it.

- [x] **Step 2: Write the failing word tests**, the same cases in `tests/words.test.ts` and `WordsTest.kt`

```ts
const zeros = 'abandon '.repeat(23) + 'art';
const ones = 'zoo '.repeat(23) + 'vote';
expect(list).toHaveLength(2048);
expect(new Set(list.map((w) => w.slice(0, 4))).size).toBe(2048);
expect(await toWords(new Uint8Array(32))).toBe(zeros);
expect(await toWords(new Uint8Array(32).fill(255))).toBe(ones);
const numbered = zeros.split(' ').map((w, i) => `${i + 1} ${w.toUpperCase()}`).join('\n');
expect(await parseWords(numbered)).toBe(zeros);
expect(await parseWords(zeros.replace('art', 'zoo'))).toBeNull();
expect(await parseWords('abandon '.repeat(12))).toBeNull();
expect(await parseWords('')).toBeNull();
const made = await newWords();
expect(await parseWords(made)).toBe(made);
```

- [x] **Step 3: Run both suites.** Expected: FAIL, modules missing.

- [x] **Step 4: Implement the words on both platforms**

Each word is 11 bits of `entropy || first byte of SHA-256(entropy)`, most significant bit first. `parseWords` lower-cases the text and takes every run of `a-z` as a word. The web imports the list with `?raw`; Android reads it with the class loader, which also works in JVM tests.

- [x] **Step 5: Write the failing file tests** on both platforms

```ts
const f = await sealFile(new Blob(['hello']), words, 'files/a.sheafenc');
expect((await readBackupHeader(f)).header).toMatchObject({ iterations: 1, name: 'files/a.sheafenc' });
expect(await (await openFile(f, words, 'files/a.sheafenc')).text()).toBe('hello');
await expect(openFile(f, words, 'files/b.sheafenc')).rejects.toThrow(WrongPassword);
await expect(openFile(f, otherWords, 'files/a.sheafenc')).rejects.toThrow(WrongPassword);
await expect(openFile(f.slice(0, f.size - 1), words, 'files/a.sheafenc')).rejects.toThrow(WrongPassword);
const again = await sealFile(new Blob(['hello']), words, 'files/a.sheafenc');
expect((await readBackupHeader(again)).header.salt).not.toBe((await readBackupHeader(f)).header.salt);
```

Add a `folder` entry to `crypto-vectors.json` with `words`, `name` and `file` (base64), made by the web code. Both suites open it. The existing backup vectors must still open.

- [x] **Step 6: Implement** `sealFile` and `openFile` with `encryptBlob`, `decryptBlob` and `deriveKey`, and the Kotlin `name` parameter. One comment says why `iterations` is 1: the words are 256 random bits, so stretching adds nothing.

- [x] **Step 7: Run both suites.** Expected: PASS.

- [x] **Step 8: Commit** `Add sync words and named encrypted files`

---

### Task 3: Web sync run

**Files:**
- Create: `src/lib/syncShared.ts`, `src/lib/folderSync.ts`
- Modify: `src/lib/sync.ts`, `src/lib/backup.ts`
- Test: `tests/folderSync.test.ts`

**Interfaces:**
- Consumes: `sealFile`, `openFile`, `newWords`, `parseWords` from Task 2; `mergeSnapshot`, `noteFileIds`, `getMeta`, `setMeta`.
- Produces:

```ts
// syncShared.ts
export class SyncError extends Error {}
export const MAX_UPLOAD: number;
export function warnTooBig(ids: Iterable<string>): void;

// backup.ts
export function parseBackup(text: string): BackupFile; // the checks importBackup makes today
export function allowedHandle<H extends FileSystemHandle>(handle: H, message: string, onResume: () => void): Promise<H | null>;

// folderSync.ts
export interface FolderEntry { name: string; size: number; modified: number; directory: boolean }
export interface SyncFolder {
  list(dir: '' | 'files'): Promise<FolderEntry[]>;       // 'files' missing gives []; the folder itself missing throws SyncError
  read(path: string): Promise<Blob | null>;              // null if it is gone
  write(path: string, data: Blob): Promise<FolderEntry>; // creates 'files' if needed, never the folder itself
  remove(path: string): Promise<void>;
}
export const folderSupported: boolean;                   // 'showDirectoryPicker' in window
export function browserFolder(handle: FileSystemDirectoryHandle): SyncFolder;
export function inspectFolder(folder: SyncFolder): Promise<'synced' | 'online' | 'empty' | 'other'>;
export function wordsFit(folder: SyncFolder, words: string): Promise<boolean>;
export function folderPass(folder: SyncFolder, words: string): Promise<{ changed: boolean; unread: number }>;
export function turnOnFolder(handle: FileSystemDirectoryHandle, words: string): Promise<void>;
export function changeFolder(handle: FileSystemDirectoryHandle): Promise<void>; // keeps the words and device id
export function turnOffFolder(): Promise<void>;
export function folderSync(onResume: () => void): Promise<boolean>; // false when folder sync is off
```

`meta` keys: `folderHandle`, `folderWords`, `folderDevice`, `folderSeen` (`Record<string, { size: number; modified: number }>`), `folderHash`, `folderUnread`, and the existing `syncedAt`. `turnOffFolder` clears all of them except `folderDevice`.

- [x] **Step 1: Move the shared parts.** Move `SyncError`, `MAX_UPLOAD` and the too-large toast to `syncShared.ts`, pull `parseBackup` out of `importBackup`, and turn the permission part of `backupHandle` into `allowedHandle`. Behaviour stays the same. Run `npm test`. Expected: PASS.

- [x] **Step 2: Write the failing tests** in `tests/folderSync.test.ts`

Use `memoryFolder()`, a `SyncFolder` over a `Map` with a settable modified time and a write counter. Fake a second device as `sync.test.ts` does, by clearing all tables; add `asDevice(name, fn)`, which saves and restores all tables around `fn` so two devices can take turns.

| Test | Assertions |
|---|---|
| `inspects a folder` | `.stfolder` and `desktop.ini` only → `empty`; `photo.jpg` → `other`; one valid notes file name → `synced`; only `notes-x.sheafenc.drivecraft` → `online` |
| `moves notes, notebooks, images and PDFs` | device B has equal rows, image type and bytes, and PDF bytes |
| `keeps both libraries when joining` | A had note 1, B had note 2; after passes A, B, A both have both |
| `settles edits and deletes` | the newer edit wins on both; a note deleted on A after B's edit is gone on both, and B's old file does not bring it back |
| `writes nothing when nothing changed` | after A, B, A, B the write counter stays the same over two more rounds |
| `reads a changed file with an older time` | B's file replaced with different content and `modified` lowered → A has the change |
| `skips a half-copied notes file` | truncated file → `unread` is 1, no rows lost, full file next pass → merged and `unread` 0 |
| `fetches an image that arrives late` | notes file present, image file added later → image present after the next pass |
| `rejects a swapped attachment` | contents of `files/a` and `files/b` exchanged → neither is stored, `unread` is 2 |
| `ignores conflict copies` | `notes-x (1).sheafenc` and `notes-x.sync-conflict-1.sheafenc` are never read |
| `carries a locked note's PDF` | the note has `locked` and `fileIds: ['p1']` → B has the PDF; clean-up keeps `files/p1.sheafenc` after 8 days |
| `cleans up only what is safe` | an unused file of 6 days stays; of 8 days goes; of 8 days with one unread notes file stays |
| `repairs a wrong clean-up` | delete `files/a` while a note uses it → written again on the next pass |
| `sees its own file changed elsewhere` | two devices share `folderDevice` → both end with both notes |
| `stops when the folder is gone` | `list('')` throws `SyncError` → `folderPass` rejects, no writes, notes unchanged |
| `stops when a known folder is empty` | after one pass, `list` returns only `.stfolder` → `folderPass` rejects with a `SyncError`, no writes, notes unchanged; `changeFolder` to the same folder fills it |
| `moves to another folder` | `changeFolder` to an empty folder → everything is written there with the same words; to a folder with other words → rejected, old folder kept |
| `checks the words` | `wordsFit` is true for the right words, false for others |
| `keeps names and text out of the folder` | no file contains the note title or the image name |
| `leaves out files over 200 MB` | a fake blob over `MAX_UPLOAD` is not written and `warnTooBig` is called |

- [x] **Step 3: Run** `npx vitest run tests/folderSync.test.ts`. Expected: FAIL.

- [x] **Step 4: Implement `folderSync.ts`,** following "One sync run" in the spec in order

Decisions the tests don't settle:

- Call `flushEditor()` before reading local rows.
- Notes file: `{"format":"clean-notes-backup","version":3,"exportedAt":…,"notes":[…],"notebooks":[…],"tombstones":[…],"files":[],"blobs":[],"images":[]}`. The hash is SHA-256 over the same text without `exportedAt`, with rows sorted by id.
- Attachment file: `u32 big-endian length`, JSON `{ table: 'files' | 'images', data }`, bytes. `data` is what `serverSync` sends today. Refuse a record whose `data.id` differs from the file's id.
- Store a fetched attachment's record and bytes in one transaction.
- `WrongPassword`, a failed `parseBackup` and a vanished file count as unread. Any other error stops the run.
- Set `folderSeen` for a file only after its merge, and for the device's own file after writing it.
- `turnOnFolder` refuses if `syncToken` is set, and `enableServerSync` refuses if `folderHandle` is set, both with a `SyncError`.
- `changeFolder` accepts an empty folder, or one where `wordsFit` is true, and clears `folderSeen` and `folderHash`. Otherwise it throws the spec's message for that case.
- After listing, throw if `inspectFolder` would say `empty` and `folderSeen` has entries: "The sync folder looks empty. If it shouldn't be, restart this device. Otherwise choose the folder again."
- Messages: "The sync folder can't be opened. Choose it again." when the folder is missing, and "Sync is paused until you allow access to the folder again." for `allowedHandle`.
- In `syncNow`, the sync step runs `folderSync(…)` when `folderHandle` is set, otherwise `serverSync()`.

- [x] **Step 5: Run** `npm test && npx tsc --noEmit`. Expected: PASS, including the old sync and backup tests.

- [x] **Step 6: Commit** `Sync through an encrypted folder on the web`

---

### Task 4: Web Settings

**Files:**
- Create: `src/components/FolderSync.tsx`
- Modify: `src/components/Dialogs.tsx` (Sync section), `src/lib/store.ts` only if the words dialog needs a new dialog kind
- Test: by hand; the logic is covered in Tasks 2 and 3

**Interfaces:**
- Consumes: `folderSupported`, `browserFolder`, `inspectFolder`, `wordsFit`, `turnOnFolder`, `changeFolder`, `turnOffFolder`, `newWords`, `parseWords`, `syncNow`.
- Produces: `<FolderSync />`, shown in the Sync section.

- [x] **Step 1: Off state.** Show **Use a folder** beside the server form when `folderSupported`. When it isn't, one hint line: "Folder sync needs the desktop app, or Chrome or Edge on a computer." Picking a folder leads to the three outcomes in the spec's table, or to the "only online" message from its results. While folder sync is on, a missing image says "This image has not arrived yet" (`src/editor/ImageBlock.tsx`). Cancelling the picker does nothing.

- [x] **Step 2: Words.** The new-words dialog shows the numbered grid, warnings and buttons from the spec. Sync turns on only after **I've saved them**; closing the dialog leaves it off. The enter-words dialog has one text area, with the two error messages from the spec for a typo and for words that don't fit.

- [x] **Step 3: On state.** Folder name, last sync time, **Sync now**, **Add a device** (words plus QR code of `{"words":"…"}` through the existing `qrcode` import), **Change folder** and **Turn off**. **Change folder** is how a missing folder is chosen again without typing the words. When `folderUnread` is above 0: "1 file can't be read yet." or "N files can't be read yet." Hide the server form while folder sync is on, and **Use a folder** while server sync is on.

- [x] **Step 4: Check it** with `npm run dev` in Chrome: start in an empty folder, join from a second browser profile, try a wrong word, words of another folder, a folder with other files in it, and a reload followed by **Resume**. Check keyboard use, focus return, both themes and a 375 px wide window. In Firefox, only the hint line shows.

  Checked in Chromium with a stand-in for the folder picker, over real browser folders. The system picker, a real permission prompt, the desktop app and Firefox itself are left for Task 7.

- [x] **Step 5: Run** `npm test && npm run build`. Expected: PASS.

- [x] **Step 6: Commit** `Add folder sync to Settings`

---

### Task 5: Android sync run

**Files:**
- Create: `FolderSync.kt`
- Modify: `Sync.kt`, `SyncWorker.kt`, `App.kt`, `Backup.kt` (take the note check out as `fun validNote(n: JSONObject): Boolean`)
- Test: `FolderSyncTest.kt` (Robolectric, in-memory Room, as in `SyncMergeTest`)

**Interfaces:**
- Consumes: Task 2's Kotlin API; `Sync.merge(…)`, `Sync.collectOrphans()`.
- Produces:

```kotlin
class FolderEntry(val name: String, val size: Long, val modified: Long, val directory: Boolean)
interface SyncFolder {
    fun list(dir: String): List<FolderEntry>
    fun open(path: String): InputStream?
    fun write(path: String, block: (OutputStream) -> Unit): FolderEntry
    fun remove(path: String)
}
class TreeFolder(context: Context, tree: Uri) : SyncFolder
enum class FolderState { SYNCED, ONLINE, EMPTY, OTHER }
class FolderSync(context: Context, db: AppDb, sync: Sync) {
    fun inspect(folder: SyncFolder): FolderState
    fun wordsFit(folder: SyncFolder, words: String): Boolean
    suspend fun pass(folder: SyncFolder, words: String): Int // files that could not be read
}
// Sync.kt
suspend fun useFolder(tree: Uri, words: String) // the caller starts the first sync
suspend fun changeFolder(tree: Uri) // same rules as the web
fun folderName(): String?   // null when syncing with a server
fun folderWords(): String?
val unread: MutableStateFlow<Int>
```

Preferences in the existing `sync` file: `tree`, `folder` (its name, so showing it needs no file access), `words`, `device`, `seen` (JSON), `hash`, `unread`. `unpair()` clears all but `device` and releases the folder permission.

- [x] **Step 1: Write the failing tests:** every row of Task 3's table, against a `SyncFolder` over a temporary directory. Two databases stand for two devices. Add:
  - `openTheWebsFiles`: a notes file and an image file from the web, stored in `crypto-vectors.json` as `folder.notes` and `folder.image`, merge correctly. The web gets the matching test for files made by Android.
  - `keepsFieldsItDoesNotKnow`: a note with an extra JSON field still has it after a trip through the folder.

- [x] **Step 2: Run the Android tests.** Expected: FAIL.

- [x] **Step 3: Implement `FolderSync` and `TreeFolder`**

- Stream attachments both ways through a temporary file in `blobs`, and move them into place only after the last chunk is verified.
- `TreeFolder.write` writes `<name>.tmp`, deletes the old file, then renames, because renaming onto an existing name makes `name (1).ext`. Remove a leftover `.tmp` file of its own before writing.
- Query names, sizes and times in one cursor per directory.
- A `SecurityException` or a missing root becomes `SyncError("The sync folder can't be opened. Choose it again.")`.

- [x] **Step 4: Connect it.** `Sync.run()` runs a folder pass when `tree` is set, otherwise the server passes. `paired` is true for either. `SyncWorker`'s network constraint applies only to server sync. Existing callers of `run()`, `runInBackground()` and `schedule()` stay as they are.

- [x] **Step 5: Run the Android tests and `npm test`.** Expected: PASS, including `SyncMergeTest` and `BackupCryptoTest`.

  `TreeFolder` was tested against a stand-in for Android's storage provider. The app itself has not run on a phone yet; that is Task 7.

- [x] **Step 6: Commit** `Sync through an encrypted folder on Android`

---

### Task 6: Android screens

**Files:**
- Create: `FolderScreen.kt`
- Modify: `SettingsScreen.kt`, `MainActivity.kt` (open it the way `PairScreen` is opened)
- Test: by hand in an emulator, then on the phone in Task 7. Scanning a code with the camera is not tested.

**Interfaces:**
- Consumes: `FolderSync.inspect`, `FolderSync.wordsFit`, `Sync.useFolder`, `Sync.changeFolder`, `Sync.folder`, `Sync.folderWords`, `Sync.unread`, `Words`.

- [x] **Step 1: Off state.** Settings → Sync lists **Connect to server** and **Use a folder**. The second one's note: "Notes are encrypted. Another app, such as Syncthing, has to copy the folder in both directions."

- [x] **Step 2: `FolderScreen`.** Choose the folder with `OpenDocumentTree`, keep the permission, then the same outcomes as the web. Joining offers **Scan code** with the existing scanner, and a text field. A scanned server code gives "That is a server code. Use Connect to server." Starting shows the words with **Copy words** and **I've saved them**. Leaving before the end releases the permission and leaves sync off. The words and the state survive rotation.

- [x] **Step 3: On state.** **Sync now** (with unread files in its note), **Add a device** (words only, since drawing a QR code would need a new dependency), **Change folder** and **Turn off**, which asks first: "This phone stops syncing. Your notes stay here and in the folder."

- [x] **Step 4: Scanner on the server screen.** Scanning a folder code in `PairScreen` gives "That is a folder code. Use a folder instead."

- [x] **Step 5: Run the Android tests and `./gradlew lintDebug`.** Expected: PASS, no new warnings.

- [x] **Step 6: Commit** `Android: Add folder sync to Settings`

---

### Task 7: Real devices and documentation

**Files:**
- Modify: `README.md`, `PRODUCT.md`, `CHANGELOG.md`, `android/CHANGELOG.md`

- [x] **Step 1: Real run,** with test notes in a separate desktop profile and a debug app on the phone, through a real copied folder:
  - A note with an image and a PDF, and a locked note, go both ways.
  - Edit the same note on both devices while offline: the newer edit wins on both.
  - A change made on the computer reaches the phone while its app is closed.
  - Both devices are restarted and sync without asking for access. For the phone this was not tested in Task 1.
  - DriveCraft carries the app's own changes both ways.
  - Turn off, then on again with the same words: no second notes file for that device.
  - Turn off folder sync and turn on server sync: every note reaches the server.

- [x] **Step 2: README.** A "Sync through a folder" section: setup, adding a device, keeping the folder on the device and not on demand, Syncthing on Android and why not a folder inside Google Drive there, which browsers work, what the storage provider can see, lost words, leaked words. Move the older auto-backup section below it and say folder sync is the better choice for syncing.

- [x] **Step 3: PRODUCT.md.** Positioning and constraints mention folder sync. Add "sync words" and "sync folder" to the terminology.

- [x] **Step 4: Changelogs.** An `## Unreleased` entry in each. No version bump, build, deploy or release: the user asks for those.

- [x] **Step 5: Run everything once more:** `npm test && npm run build`, and the Android tests. Expected: PASS.

- [x] **Step 6: Commit** `Document folder sync`
