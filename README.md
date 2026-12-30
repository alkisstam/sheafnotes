# Sheaf Notes

A local-first note-taking PWA with a three-column interface: notebooks, nested tags, daily notes, tasks, a rich-text editor with slash commands, images, and PDFs you can attach, read and search. Notes, images and PDFs are stored in the browser's IndexedDB. There is no account. An optional self-hosted server syncs devices (see [Sync](#sync)).

## About

Sheaf Notes is a calm, fast place for notes that stays yours. Everything lives on your device and works offline; there is no account. Organise notes with notebooks and nested tags, keep a daily note, track tasks with due dates and reminders, and keep PDFs and images right next to your writing. When you want your notes everywhere, sync them through a folder you already share between devices, or through your own server.

## Install it

### Web (PWA)

Open [sheafnotes.app](https://sheafnotes.app) in any modern browser and start writing. To install it as an app, which also makes it work offline:

- **Desktop Chrome or Edge:** click the install icon in the address bar, or the menu → **Install Sheaf Notes**.
- **Android (Chrome):** menu → **Add to Home screen** or **Install app**.
- **iPhone and iPad (Safari):** Share → **Add to Home Screen**.

Notes are stored in that browser, separate from the desktop and Android apps. To share them between devices, use [Sync](#sync), through a folder or your own server.

### Desktop (Linux AppImage)

1. Download `Sheaf-Notes-<version>.AppImage` from the [latest desktop release](https://github.com/alkisstam/sheafnotes/releases/latest).
2. Make it executable and run it:

   ```bash
   chmod +x Sheaf-Notes-*.AppImage
   ./Sheaf-Notes-*.AppImage
   ```

3. Optional: use Gear Lever or AppImageLauncher to add it to the app menu.

If it does not start, install FUSE 2 (`fuse2` on Arch, `libfuse2` on Debian and Ubuntu). To update, replace the file with a newer AppImage. Your notes are stored separately and stay in place.

### Android (8.0 or later)

1. Download `Sheaf-Notes-<version>.apk` on your phone from the newest [Android release](https://github.com/alkisstam/sheafnotes/releases?q=android&expanded=true).
2. Open the file. If Android asks, allow your browser or file manager to install unknown apps.
3. Confirm **Install**. Google Play Protect may warn about an unrecognized app, because the app is not on Google Play.

To update, install a newer APK over the current one. Your notes stay in place. Do not uninstall first, because uninstalling deletes the app's notes.

## Run it

```bash
npm install
npm run dev       # development, at http://localhost:5173
npm run build     # production build, in dist/
npm run preview   # serve that build, with the service worker, at http://localhost:4173
```

## Deploy it

`dist/` is plain static files, and asset paths are relative, so it works at a domain root or in a sub-folder. Installing and offline use need HTTPS (`localhost` also counts). Serve `sw.js` with `Cache-Control: no-cache` so updates reach people promptly. Existing users then see a "new version" prompt.

`./deploy.sh` builds and uploads the app over SSH with rsync, copies `server/sync.mjs` there and restarts the sync service. It needs `DEPLOY_HOST` and `DEPLOY_URL`, set in the environment or in a git-ignored `deploy.local` next to the script:

```sh
DEPLOY_HOST=myserver
DEPLOY_URL=https://notes.example.com
```

`DEPLOY_HOST` is an SSH host (an alias from `~/.ssh/config` or `user@host`). `DEPLOY_WEB_DIR` (default `/var/www/clean-notes`) is where nginx serves the app from, and `DEPLOY_SYNC_DIR` (default `/opt/clean-notes-sync`) is where the sync server lives. Set up the server once first, as described in [Server setup](#server-setup).

## Desktop app (Linux AppImage)

`npm run appimage` builds `release/Sheaf Notes-<version>.AppImage`, an Electron window around the bundled app (`electron/main.js`). Make it executable (`chmod +x`) and run it; Gear Lever or AppImageLauncher can add it to the app menu. It works fully offline and keeps its own data in `~/.config/clean-notes`, separate from any browser copy. It has no service worker. To sync with other devices, enter your sync server's address and token in Settings → **Sync**; the app sends `./api/` requests there, so it needs no CORS setup. **Auto-backup to a file** in a cloud folder also works. To update, build and replace the AppImage.

## How it fits together

| Area | Where | Notes |
| --- | --- | --- |
| Data | `src/lib/db.ts`, `actions.ts` | Dexie tables: `notes`, `notebooks`, `files` (PDF metadata and text), `blobs` (PDF bytes), `images` (original image files) |
| Saving | `src/editor/NoteEditor.tsx`, `journalEdit` in `actions.ts` | Debounced to IndexedDB. Edits pending when a page closes also go to a synchronous localStorage journal, applied on next launch |
| Tags | `src/lib/tags.ts` | A tag is a path, such as `work/clients/acme`. The tree is derived from the notes |
| Tasks | `src/lib/tasks.ts`, `src/editor/TaskItemDue.ts` | The document is the source of truth. Tasks are read from `taskItem` nodes, each with a stable id and optional due date |
| Slash commands | `src/editor/slash.ts` | Add a command by adding one entry to `slashItems` |
| PDFs | `src/lib/pdf.ts`, `src/components/PdfViewer.tsx` | pdf.js. Text is extracted on import so global search can reach it. Its data files are copied to `public/pdfjs` at build time for offline use |
| Images | `src/lib/images.ts`, `src/editor/ImageBlock.tsx` | A block that points to a stored file, with its display width as a percentage of the column |
| Theme | `src/styles/tokens.css` | All colours are variables, with one block each for light and dark |
| Backup and merge | `src/lib/backup.ts` | `buildBackup` writes the JSON file. `mergeSnapshot` is the one merge used by restore, auto-backup and sync |
| Sync | `src/lib/sync.ts`, `server/sync.mjs` | A write hook in `db.ts` schedules a run about a minute after changes. Each run pulls the backup file, syncs with the folder or server, then rewrites the file if anything changed |
| Folder sync | `src/lib/folderSync.ts`, `FolderSync.kt` | Each device writes only its own `notes-<device>.sheafenc` and reads the others. Images and PDFs are written once, in `files/`. The key comes from the 24 words in `shared/` |

## Backups

Settings → **Your data**:

- **Export backup** downloads one readable JSON file with every note, notebook, PDF and image (base64).
- **Restore backup** merges a backup into this device. For each note and notebook the newer edit wins, and a delete counts as an edit, so a note deleted since the backup was made stays deleted.
- **Auto-backup to a file** (desktop Chrome and Edge only) asks for a file once, then rewrites it about a minute after each change. After a reload, the browser asks you to allow access again: click **Resume** on the message that appears. In an installed app, Chrome can remember the permission.

Backups larger than about 500 MB cannot be restored in one go. The app warns you when a backup gets that big.

## Sync

There is no account. Devices sync in one of two ways, and each device uses one at a time:

- **[Through a folder](#sync-through-a-folder)** that another app already copies between your devices, such as Syncthing or Google Drive. No server needed, and everything in the folder is encrypted.
- **[Through your own server](#sync-through-your-own-server)**, which works in every browser.

**How conflicts are settled:** per note and notebook, the newer edit wins, judged by each device's clock. If one note is edited on two devices while both are offline, the older edit is lost. Notes in the Trash sync with their content, so Trash can be undone on every device.

### Sync through a folder

Works in the Linux app, in desktop Chrome and Edge, and in the Android app. Firefox and Safari can't keep access to a folder.

**First device:**

1. Make an empty folder that your copying app keeps on all your devices.
2. In Sheaf Notes, open Settings → **Sync** → **Use a folder**, choose it, then **Start syncing here**.
3. Save the 24 words in a password manager, not in the same cloud storage.

**Each other device:** wait until the folder's files have arrived, choose the same folder in the same place, and enter the 24 words. Any device that syncs shows them again under **Add a device**. On a computer that also shows a QR code, which the Android app can scan.

**When it syncs:** when you open or return to the app, and about a minute after you change something. The Android app also syncs in the background, usually every 15 to 30 minutes, because Android decides the exact moment. A computer window left open but unused catches up when you return to it. The copying app adds its own delay, from seconds with Syncthing to 10 minutes or more with some Google Drive apps.

**Set up the folder so that it works:**

- It has to be copied in **both directions**.
- Its files have to stay on the device. Turn off "on demand" or "online only" for it, or the notes never arrive.
- **On Android, use an app such as Syncthing** that copies to a normal folder on the phone. Don't choose a folder inside Google Drive in Android's folder picker: Drive can show an old list of files there until you refresh it in the Drive app.
- **Let the copying app start with the phone.** Until it runs, nothing arrives. If sync stops after a restart, open that app once and check its start-on-boot setting.
- Don't put other files in it.

**What the storage provider can see:** how many files there are, their sizes and when they change. Notes, titles, tags, images and PDFs are encrypted with AES-256, and so are their names.

**If you lose the words,** any device that still syncs shows them. If you lose the words and every device, the folder can't be opened.

**If someone else gets the words,** they can read your notes if they also get the folder. Turn sync off on every device, empty the folder, then start again on one device to get new words. Copies they already have, and older versions your storage provider keeps, can still be opened with the old words.

**Turn off** stops sync on that device. Its notes stay there and in the folder.

### Sync through your own server

It needs the app opened from the server that runs the sync service, because the app calls `./api/` on its own address. The Linux and Android apps ask for the server's address instead.

**On each device:** Settings → **Sync**, paste the sync token, then **Turn on sync**. After that, changes sync about a minute after you make them and whenever you come back to the app. **Sync now** runs a sync straight away. **Turn off** stops sync on that device and keeps its data.

**What the server keeps:** the latest version of every note and notebook, plus PDF and image files. Notes deleted forever leave only a tombstone (the id and delete time). PDFs and images that no note uses are removed after each sync. Data goes to the server over HTTPS and is stored unencrypted there.

### Auto-backup file in a cloud folder

An older way, for computers only. [Sync through a folder](#sync-through-a-folder) is the better choice: it is encrypted, includes Android and only sends what changed. Put the auto-backup file in a Dropbox, Google Drive or Syncthing folder. On each other computer, choose **Auto-backup to a file** and pick the same file. Each computer merges the file before rewriting it, so changes from all of them end up in every copy.

It works beside either kind of sync. Changes made on a computer that only uses the file reach the others through any device that uses both.

### Server setup

The server is `server/sync.mjs`, written with Node's standard library only, for a single user. It needs Node 22 or later.

```bash
apt install nodejs
mkdir -p /opt/clean-notes-sync && cp server/sync.mjs /opt/clean-notes-sync/
umask 077 && echo "SYNC_TOKEN=$(openssl rand -hex 24)" > /etc/clean-notes-sync.env
cp server/clean-notes-sync.service /etc/systemd/system/
systemctl daemon-reload && systemctl enable --now clean-notes-sync
```

Add the block from `server/nginx-location.conf` to the app's nginx `server` block, then run `nginx -t && systemctl reload nginx`. To see the token: `sed -n 's/^SYNC_TOKEN=//p' /etc/clean-notes-sync.env`. To change it, edit that file and run `systemctl restart clean-notes-sync`. Then, on each device, choose **Turn off**, paste the new token and choose **Turn on sync**.

Data lives in `/var/lib/clean-notes` (systemd keeps it at `/var/lib/private/clean-notes`): `records.json` plus a `blobs/` folder. To back it up:

```bash
tar -czf /root/clean-notes-data-$(date +%F).tar.gz -C /var/lib/private/clean-notes .
```

To restore it, run `systemctl stop clean-notes-sync`, unpack the archive into that folder, then run `systemctl start clean-notes-sync`. Every device also keeps a full copy of its data. If the server's data is lost, choose **Turn off** and then **Turn on sync** on one device that has everything. Turning sync on sends all of that device's data to the server.

## Tests

```bash
npm test                 # unit tests, including merge and client-to-server sync
node --test server/      # sync server tests
npm i -D playwright      # once, for the end-to-end check
npm run build && npx vite preview --port 4173 &
node e2e/smoke.cjs       # add a directory to save screenshots there
```

## License

MIT, see [LICENSE](LICENSE).
