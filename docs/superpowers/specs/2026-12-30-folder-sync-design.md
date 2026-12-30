# Folder sync

Sync devices through a folder the user already has, with no server and no account. Everything in the folder is encrypted with a key that only the user's devices hold.

Status: approved 2026-12-30.

## Why

Sync today needs a self-hosted server. Folder sync gives the same result to people who don't run one. That reason is our reading, not something the user stated.

The idea comes from Ardia browser, which writes encrypted files to a chosen folder and pairs devices with 24 words. Ardia is GPL-3.0 and Sheaf Notes is MIT, so no Ardia code is copied.

## Decided with the user

- Computers and Android are both in the first version.
- On Android, another app (such as Syncthing) copies the folder to and from the phone. No Google sign-in.
- Server sync stays.

Everything else here is a proposal. The ones most worth checking are under [Our calls](#our-calls).

## Goals

- Turn on sync by choosing a folder. Add a device with the same folder and 24 words, or by scanning a QR code on Android.
- The storage provider sees only encrypted files, their sizes and their times.
- Two devices saving at the same moment never damage each other's data.
- Web and Android use the same files, names and rules.

## Non-goals

- Direct access to the Google Drive, OneDrive or Dropbox APIs.
- Firefox, Safari and phone browsers. They cannot keep access to a folder, so they still need the server.
- Changing the words in place, a device list, or removing a device remotely.
- Better conflict handling. The newer edit still wins and the older one is lost, as with the server.

It fails if a note is lost, if notes reach the folder unencrypted, or if someone believes sync works when it doesn't.

## Approaches

1. **Each device writes only its own files (chosen).** One file with all of that device's notes, plus one file per PDF or image. Other devices read it and merge. No write clashes, no history to tidy up, and it reuses the backup format and merge. Cost: the notes file is rewritten in full after changes.
2. **A log of changes, as Ardia does.** Small writes, but needs ordering, snapshots and safe clean-up. Ardia has a large tested codebase for this. Too much for one person's notes.
3. **Extend the current auto-backup file.** Smallest change, but all devices write one file, so simultaneous saves clash, and every save rewrites every PDF.

## What the user sees

### Turning it on

Settings → **Sync**, when sync is off, offers **Use a folder** beside the server form. It opens the system folder picker. What the folder holds decides the next step:

| Folder | Next step |
|---|---|
| Has Sheaf Notes sync files | Ask for the 24 words. Android also offers **Scan code**. |
| Empty (names starting with `.` and `desktop.ini` are ignored) | "No synced notes here yet. If another device already uses this folder, wait until its files arrive." Button: **Start syncing here** |
| Anything else | "Choose an empty folder, or the one your other devices sync with." |

**Start syncing here** shows the words before the first sync:

```
Save these 24 words

 1 ·····    7 ·····   13 ·····   19 ·····
 …

Anyone with these words and the folder can read your notes.
Keep them in a password manager, not in the same cloud storage.
If you lose them and every device, the folder can't be opened.

[Copy words]                       [I've saved them]
```

### While it is on

```
Syncing with the folder "Sheaf Notes". Last synced 2 minutes ago.
[Sync now]  [Add a device]  [Turn off]
```

- **Add a device** shows the words and a QR code for the Android app.
- **Turn off** keeps the notes on the device and leaves the folder alone.
- The hint text says that "last synced" is when this device last read and wrote the folder. The app cannot tell whether the cloud service has finished copying.
- Android shows the same status and actions, and says that another app must copy the folder in both directions.

### When something is wrong

| Situation | What happens |
|---|---|
| Words have a typo | "Those words aren't right. Check the spelling and order." The checksum catches most typos before the folder is read. |
| Valid words, but no notes file opens | "These words don't match this folder, or its files are still arriving." Sync stays off. |
| A file is half copied | Skipped and tried again next time. If one still fails, Settings says "1 file can't be read yet." |
| The folder is missing or access was removed | Sync pauses and asks for the folder again. The app never recreates the folder itself. |
| The folder lists as empty, but this device has synced there before | Sync pauses and writes nothing: "The sync folder looks empty. If it shouldn't be, restart this device. Otherwise choose the folder again." Choosing it again fills it. |
| The browser wants permission again after a reload | The existing "Resume" message, worded for sync |
| A PDF or image is over 200 MB | The existing "too large to sync" message |

## Folder contents

```
<chosen folder>/
  notes-<device id>.sheafenc     written only by that device
  files/<attachment id>.sheafenc written once, never changed
```

Only names that match these patterns exactly are read, so a cloud service's "(1)" or "sync-conflict" copies are ignored.

### Encryption

Both kinds of file use the existing encrypted backup format (`SHEAFENC`, AES-256-GCM, in `src/lib/crypto.ts` and `Crypto.kt`):

- The password is the 24 words, lower case, joined with single spaces.
- `iterations` is 1. Stretching protects weak passwords, and these words hold 256 random bits. Each file has a new random salt, so each file gets its own key at no noticeable cost. This needs a short comment in the code.
- The header gains a `name` field with the file's path in the folder. The header is already authenticated, so checking it on read stops the provider swapping one file for another. Ordinary backups don't have the field and stay valid.

The words are the standard BIP39 English list: 32 random bytes plus an 8-bit checksum. The list is a data file, not a dependency.

### The notes file

An ordinary version 3 backup with `files`, `blobs` and `images` empty. It holds every note, notebook and tombstone on that device, not only its own edits. Any one device's file can therefore fill a new device, and **Restore backup** can open it with the words as the password.

### Attachment files

A 4-byte big-endian length, a JSON record `{ table, data }`, then the raw bytes. The record has the same shape the server uses, including `type` for images. It carries PDF page text and thumbnails, which keeps them out of the notes file. Attachments never change after they are added, so each is written once.

## One sync run

It runs when server sync does: about a minute after a change, on returning to the app, on **Sync now**, and every 15 minutes in the background on Android. In folder mode Android's worker does not wait for a network.

1. Check access to the folder, then list it. Stop if it is empty and this device has synced there before.
2. Read every notes file whose size or modified time differs from this device's last successful read or write. On Android, a file whose time the storage does not report is always read. That includes its own file: if someone copies the app's data to a second computer, both have the same device id and must still see each other's changes. Validate it like a backup, then merge it with the existing merge. Remember its size and time only after the merge succeeds.
3. Fetch attachments that a local note uses, this device lacks and the folder has.
4. Write attachments that a local note uses and the folder lacks.
5. Build this device's notes file. Write it if its content differs from the last one written, compared by a stored SHA-256 that leaves out `exportedAt`, or if the file is missing from the folder.
6. Delete an attachment file only if no local note uses it, this device first saw it unused over 7 days ago, and every notes file in the folder was read without error. The file's own time doesn't count: after a device was offline for long, an old image can arrive before the note that uses it.

Properties to keep:

- **No loops.** Merging something already known changes nothing, so the hash stays the same and nothing is written.
- **Nothing is missed after a crash.** The hash compares content, so no "unsaved changes" flag can be lost.
- **Any arrival order works.** If a note arrives before its image, step 3 fetches the image on a later run.
- **A wrong clean-up repairs itself.** A device that still uses the attachment writes it again in step 4.
- **Old files are harmless.** Newer edits and tombstones win, so an old copy cannot bring back a deleted note. This relies on tombstones being kept forever, as they are today.
- **Deleted text goes away.** It leaves each device's file the next time that device syncs. A device that never returns keeps its last file in the folder.

On Android, files are written to a temporary name, the old file is deleted, and the new one is renamed. If that is interrupted, the next run finds the file missing and writes it again. The browser's file API already replaces a file only when it is closed.

## Device state

Stored where the server token is stored now (`meta` on the web, the `sync` preferences on Android): folder access, words, device id, last seen size and time per file, when each unused attachment was first seen, last written hash, last sync time.

The words are stored readable, like the server token, so **Add a device** can show them. The notes beside them are readable too. Android app backup is already off.

The device id is random and kept after **Turn off**, so turning sync on again reuses the same file.

## Where it goes

| Part | Change |
|---|---|
| `src/lib/folderSync.ts` (new) | The sync run and choosing or joining a folder |
| `src/lib/words.ts` (new) | Words to key bytes and back, with the checksum |
| `src/lib/crypto.ts`, `Crypto.kt` | Optional header `name`, and access to it on read |
| `src/lib/backup.ts` | Share building and validating the notes part |
| `src/lib/sync.ts` | `syncNow` runs folder or server sync |
| `src/components/Dialogs.tsx` | Settings → Sync, words dialog |
| `FolderSync.kt`, `Words.kt` (new) | The same run over Android's folder access |
| `Sync.kt`, `SyncWorker.kt`, `App.kt`, `MainActivity.kt`, `ListScreen.kt` | "Paired" means server or folder; network rule |
| `PairScreen.kt`, `SettingsScreen.kt` | Choose folder, scan or type words, show words and QR code |
| `README.md`, `PRODUCT.md`, both changelogs | Describe folder sync |

The QR code holds `{"words":"…"}`. The Android scanner tells it apart from the server's `{"url","token"}`. Showing a QR code on Android needs a way to draw one. If that takes a new dependency, Android shows only the words.

## Checks

- **Shared vectors** in `tests/fixtures/crypto-vectors.json`: words to key bytes, one notes file and one attachment file, opened by both the web and Android tests.
- **Sync run tests on both platforms** against a fake folder: two devices editing at once, delete against edit, image arriving late, half-copied file, wrong words, swapped file, conflict-copy names, a second run that writes nothing, clean-up and its repair.
- **By hand:** desktop app and phone through a real copied folder, including a restart of each and a sync while the Android app is closed.

## To prove first

Try these before building the rest, because a "no" changes the design:

1. The desktop app keeps folder access after a restart without asking.
2. DriveCraft uploads a file the desktop app rewrites in its Google Drive folder, and brings down changes made elsewhere.
3. Android keeps access to a folder that Syncthing fills, and can rename files in it from the background worker.
4. An open note shows an image that arrives after the note. If it doesn't, reopening the note must be enough.

### Results, 2026-12-30

1. **Desktop access after a restart: yes.** Electron 45.2.2, CachyOS, separate profile. After all its processes were stopped and started again, the saved folder still reported `granted` and a 5 MB file was rewritten, with no prompt.
2. **DriveCraft: yes, both ways.** Version 0.31.0. New files, rewritten files (5 MB) and a new `files/` subfolder arrived on both sides with matching checksums, and no conflict copies. They took 5 and 12 minutes. The other device was simulated with rclone writing to Google Drive, and the computer's files were written by a script, not by the app. From its settings and documentation:
   - It syncs every 10 minutes by default, so changes can take that long in each direction.
   - A new top-level folder is not synced until it is set to **On**.
   - In an **On demand** folder, a file from another device is an empty `name.drivecraft` placeholder, so its content never arrives by itself.
   - Conflict copies are called `name.conflict1.ext`. The file name rule already ignores them.
3. **Android in the background: yes.** Galaxy S25+, Android 17, a separate test app that was closed and had no running process, and a folder filled by Syncthing 2.2.0. Its worker started 2 minutes later, read a file the computer had changed in the meantime, and wrote a 5 MB file that reached the computer intact. Renaming onto an existing name does not replace it but makes `name (1).ext`, so the old file has to be deleted first. Three things to know:
   - **Restart:** not tested with our own app. Ardia's access to its folder did survive a phone restart.
   - **Changing Wi-Fi:** the phone switched networks during the test. Syncthing kept waiting on the old connection, so the file arrived about 4 minutes late.
   - **Empty listing:** before the restart, Android's storage service listed every folder as empty although the files were there. Restarting the phone fixed it.
4. **Late image: yes on the web.** An open note showed the image at once, and the note was not changed. On Android, the code loads a note's images each time the note is opened, so reopening should be enough. That was read, not run; the real-device run in the plan covers it.

### Real run, 2026-12-30

Desktop app (Electron 45.2.2, separate profile) and a separate test app on a Galaxy S25+, through a folder copied by Syncthing 2.2.0:

- **Both ways:** a note with an image and a PDF, and a locked note, arrived in each direction. The files reached the other device within 1 to 20 seconds.
- **Offline edits:** the newer edit won on both devices, tried with each device as the newer one. No conflict copies.
- **Android app closed:** a change made on the computer arrived at the next scheduled background run, 8 minutes later.
- **Desktop app restarted:** it kept access to the folder and synced without asking.
- **Off and on with the same words:** no second notes file for that device.
- **From folder to server:** all notes and files reached a local sync server.
- **Phone restarted:** the app kept access to the folder and synced in the background without being opened. The change was made at 23:01 and shown at 23:22. The run was due at 23:11, but Android held it back for 11 minutes. Syncthing had not started by itself 4 minutes after the restart and was opened by hand.
- **DriveCraft, with the app's own files:** 7 files reached Google Drive in 11 minutes with matching checksums. A notes file uploaded with rclone, as the second device, was on the computer 2 minutes later and its edit showed in the app.
- **Computer window left open:** it reads the folder at start, when the window gets focus and after its own changes. A window that stays unused does not show new notes until then.

What this changes:

- When a folder holds `notes-….sheafenc.<something>` placeholders, the app says: "The files in this folder are only online. Set the folder to stay on this device in your cloud app."
- The README says to keep the folder on the device, not on demand.
- While folder sync is on, a missing image says "This image has not arrived yet" instead of "This image is no longer on this device".
- A folder that suddenly lists as empty pauses sync instead of being filled again. See "When something is wrong".
- The README says to choose a folder on the phone that an app such as Syncthing fills, not one inside Google Drive. Android's picker offers Drive, but its list went stale: a file was still missing 4 minutes after it was in Drive, and showed up only after a refresh in the Drive app.
- DriveCraft refuses to pass on deletions of more than half an account's files. Ardia's many small files set this off here. Our design rewrites one file per device and seldom deletes, so it is much less likely to.

## Our calls

- **One kind of sync per device.** A device uses the server or a folder, not both. Turn one off to use the other. Auto-backup to a file keeps working beside either.
- **The folder decides** whether this is a first or an extra device, so there is no separate "join" button.
- **No recovery PDF.** The words can be copied, and any synced device shows them again.
- **Leaked words** are handled by starting over: turn sync off everywhere, empty the folder, turn it on again. The README explains this.
- **The whole notes file is rewritten** after a change. Fine for a few megabytes of text. Split it if it gets slow.
- **7 days** before an unused attachment file is deleted.
