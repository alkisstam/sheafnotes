# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

Privacy-minded self-hosters: technical people who want their notes on their own devices and their own server, with no account. They write, plan their day and read PDFs throughout the day, on a desktop browser or the Linux app and on an Android phone, often moving between them.

## Product Purpose

Sheaf Notes is a calm, fast place for notes that stays yours. It keeps notes, daily notes, tasks, reminders, images and PDFs together, stored on the device. It succeeds when someone can open it, write or find something at once, and trust that nothing was lost or left their control.

## Positioning

Local-first with no account at all. Sync is optional. It runs through an encrypted folder that another app already copies between the user's devices, or on the user's own server, a single dependency-free Node file for one user. The whole library exports to one readable JSON file.

## Operating Context

- Web app at sheafnotes.app, installable as a PWA, or self-hosted as static files.
- Linux desktop app: an AppImage wrapping the same web app in Electron. It runs in the tray so reminders still show.
- Android app: a separate native app (Compose, Material 3 Expressive), installed from GitHub releases, not Google Play. Its note editor is this repo's web editor in a WebView, so changes to the shared editor styles reach Android. `src/styles/tokens.android.css` keeps its look separate from the web theme.
- Each install keeps its own data. Devices share notes only through sync, by folder or server, or an auto-backup file.

## Capabilities and Constraints

Capabilities:
- Notebooks, nested tags (`work/clients/acme`), sub-notes, pinned notes, Trash.
- Rich-text editor with slash commands, tables, images and PDF attachments; two notes side by side on wide windows.
- Today: month calendar, day and week calendar, daily note, and reminders (Today, Scheduled, Completed).
- To-dos: every to-do in any note, grouped by due date.
- Search across notes and PDF text.
- Locked notes, encrypted with AES-256 under one app-wide password. Titles, tags and notebooks stay visible, and attached PDFs and images are not encrypted.
- Sync through a folder, encrypted with a key made from 24 words, or through the user's own server. Folder sync works in the desktop app, desktop Chrome and Edge, and on Android.
- Plain or encrypted backup, restore, auto-backup to a file (desktop Chrome and Edge, and the desktop app).

Constraints:
- Every feature works offline with data on the device. Sync is never required.
- Web and Android keep feature parity, with the same names and behaviour. Each keeps its own platform's design.
- Sync conflicts are settled by the newer edit; the older edit is lost. Data on the sync server is unencrypted, except the text of locked notes. Everything in a sync folder is encrypted.
- A device syncs with a folder or a server, never both.
- Lost sync words cannot be recovered once no device syncs with the folder.
- Light and dark themes, following the system by default.
- Layouts must work from phone width to wide desktop windows.

Terminology: notebook, tag, sub-note, Today, daily note, to-do (not "task"), reminder, Trash, locked note, sync token, sync words, sync folder.

## Brand Commitments

- Name: Sheaf Notes. "Clean Notes" is the former name and survives only in internal ids and paths (`clean-notes`, `io.cleannotes.app`).
- App icon: `public/icons/icon.svg`, with PNG and maskable versions beside it.
- Voice: plain, short sentences that say what happens and what to do. No hype.

## Evidence on Hand

- Real product copy: `README.md`, `CHANGELOG.md`, `android/CHANGELOG.md`, and the first-run guide in `src/lib/seed.ts`.
- MIT license, public source and releases on GitHub.
- No testimonials, usage numbers, press or benchmarks in the repo. Do not invent any.

## Product Principles

1. The user owns the data. Say plainly where it lives, when it leaves the device, and what can be lost.
2. Offline is the normal state, not an error state.
3. Calm and fast: no nagging, no clutter, and nothing between opening the app and writing.
4. One product, two native homes: the same features and words on web and Android, each at ease on its own platform.

## Accessibility & Inclusion

WCAG 2.2 AA is a requirement: contrast in both themes, full keyboard use, visible focus, target size and reduced motion. The current app has not been audited against it.
