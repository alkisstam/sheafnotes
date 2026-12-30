# Changelog

## 1.11.0 — 2026-12-30

### Added
- Sync through a folder, without a server or an account. Settings → Sync → **Use a folder** takes a folder that Syncthing, Google Drive or another app copies between your devices. Everything in it is encrypted, and 24 words or a QR code add another device. Works in the Linux app and in desktop Chrome and Edge.

## 1.10.0 — 2026-12-29

### Changed
- Settings is easier to scan: section names on the left, controls lined up on the right. The title and Close button stay in view while scrolling.
- On phones, the arrows that fold sub-notes are easier to tap.

### Fixed
- An open note with a color stands out in the list.
- The keyboard focus ring on a note in the list is no longer cut off by the note below it.
- Titles, fold arrows and select circles in the list line up.

## 1.9.0 — 2026-12-29

### Added
- Reminders have a Length field, which sets how long they take in the calendar.
- A reminder set for a time already past says it won't ring and offers tomorrow. Saving confirms the time it is set for.
- Empty lists say what goes in them.

### Changed
- A new look: soft gradient backgrounds, new colors and tidier spacing, in light and dark.
- Tasks is now called To-dos.
- Deleting a reminder is now Move to Trash, with Undo instead of a question. To-dos and notes that only lose their reminder still ask.
- Late reminders say Overdue, not only by color.
- All-day items in the calendar wrap instead of being cut off.
- A note's menu is grouped with dividers.
- To-do times follow your language and time format.
- The lock timer in Settings shows only once a password is set.
- On touch screens, ticks, the slash menu and other small buttons are bigger, and calendar items move after a long press, so scrolling no longer drags them.

### Fixed
- Today's counts in the sidebar, month calendar and tile now agree and include to-dos with a date.
- On phones the toolbar's buttons no longer overlap.
- Faded text and colored notes are easier to read, and keyboard focus is shown on a reminder's date, time and repeat.
- Focus returns to where it was after closing a dialog or menu, and screen readers announce dialogs and menus properly.
- The app loads less at startup, and long note lists open faster.

## 1.8.0 — 2026-12-03

### Added
- New notes, sub-notes and note links open beside the current note when the window is wide enough. Click a note in the list to go back to one note, or close the side note with its X.
- Right-click a note in the list → Open in split view.

## 1.7.0 — 2026-11-30

### Added
- Today shows a day or week calendar beside the month. Click or drag on it to add a reminder or to-do at that time, drag items to reschedule them, and drag their bottom edge to change how long they last.
- Settings → Reminders can delete completed reminders after 7, 15 or 30 days. They go to the Trash.

### Changed
- Reminders is now part of Today: Today, Scheduled and Completed sit under the month calendar, and the Reminders entry is gone from the sidebar.
- The + button in Today offers New reminder and Daily note.
- The reminder editor opens as a pop-up over the calendar or note, also from a note's Add reminder.
- An empty daily note no longer shows a card in Today.

## 1.6.0 — 2026-11-29

### Added
- Reminders can hold images: Add image in a reminder adds pictures, shown as thumbnails on its card and in the reminder. Clicking one opens it full screen.

### Fixed
- Images and PDFs that were added and then removed, or picked for a reminder that was cancelled, no longer take up space; they are cleared when the app starts.

## 1.5.0 — 2026-11-25

### Added
- Lock note in a note's menu encrypts its content with AES-256, under one password for the whole app. Titles, tags and notebooks stay visible; locked notes show "Locked" in the list and ask for the password to open. They lock again after a few minutes without use (set in Settings → Locked notes), when the computer locks or sleeps, or when the desktop app hides to the tray. Notes stay encrypted when synced and backed up, and open on the Android app with the same password.
- Export encrypted in Settings saves a backup encrypted with AES-256-GCM, using a key derived from a password with PBKDF2-SHA256. Restore asks for the password.
- The auto-backup file can be encrypted too. Other computers using the same file ask for its password once.

## 1.4.0 — 2026-11-23

### Added
- Deleting a notebook can also move its notes to the Trash.

### Changed
- Scheduled reminders are grouped under Tomorrow, This week, Next week, This month and Later.

### Fixed
- A new to-do made with Enter no longer takes the reminder time of the to-do above it.
- Start at login keeps working after the AppImage is moved or renamed, without turning it off and on again.
- Deleting a note forever can no longer leave it on other devices if the app closes halfway through.
- After pulling changes from the sync server, the app no longer syncs and rewrites the auto-backup file again a minute later.

## 1.3.0 — 2026-11-21

### Added
- Today lists the reminders due on the picked day under its daily note. Right-click one to complete, favorite or delete it.
- The calendar marks days that have a reminder still to do.

### Changed
- Today shows only the picked day's note under the calendar instead of every daily note.

## 1.2.0 — 2026-11-19

### Added
- Select in a reminder's right-click menu picks several at once, with Select all and Cancel, to complete, favorite or delete them together.
- Reminder notifications have Done, which completes the reminder or ticks the to-do, and Dismiss. On the web this needs Chrome or Edge; on Linux it uses the system's notifications (notify-send).

### Changed
- Clicking a reminder opens it to read. The pencil button edits it, with Cancel and Save.
- Deleting a reminder asks first.

## 1.1.0 — 2026-11-17

### Added
- Reminders, as in the phone app: a Reminders view in the sidebar with Today, Scheduled and Completed, and a reminder page with a title, to-dos, a date, a time and a repeat. Reminders can be favorited, which keeps them at the top. Right-click one to complete, favorite or delete it.
- Add reminder in a note's menu, or the bell under its tags, attaches the note to a reminder as a card. Click the card to open the note. Completing or deleting the reminder leaves the note alone.
- A to-do's date pop-up has Add reminder, which sets a time on the to-do.
- Reminders show as notifications while the app is open. Ones missed while it was closed show together as one.
- The desktop app keeps running in the tray when its window is closed, so reminders still show, and can start at login. Both are in Settings → Reminders; quit from the tray icon.

## 1.0.10 — 2026-11-16

### Changed
- The app is now called Sheaf Notes. Your notes, settings and sync stay as they were.

### Fixed
- The window can no longer be pulled away from the app by a link or file dropped outside the editor, so no outside page can reach the app's settings.
- If the sync server loses its data or is restored from an older copy, devices now notice and send all their notes again, instead of quietly no longer syncing.
- New PDFs and images from other devices download together, so the first sync of a large library is faster.

## 1.0.9 — 2026-11-14

### Added
- A breadcrumb above the note title shows where the note is, like Notebooks › Projects › Clean Notes › To-Do. Click the notebook or a parent note to go there.
- Zoom images and PDFs with a pinch, a double tap, or Ctrl+scroll. A zoomed image can be dragged around.

### Fixed
- The formatting toolbar no longer shows a button as on (like Bold) after you select different text.
- A selected image's toolbar and resize handle go away when you click anywhere outside the image, not only inside the text.

## 1.0.8 — 2026-11-12

### Added
- A copy button in the corner of each code block copies its code. It shows when you hover over the block.
- To-dos keep the reminder time set on Android and show it after the date, like "Today 09:00".
## 1.0.7 — 2026-11-11

### Added
- Email addresses and phone numbers in notes become links. Numbers starting with + or with 10 or more digits link as you type, and pasted numbers can have spaces. The Link dialog adds mailto: or tel: for you.
- Back and forward arrows before the notebook menu step through the notes you opened.
- The note list's right-click menu now works in the browser too.

### Changed
- The … menu and the right-click menu on a note offer the same actions. Hide toolbar stays in the … menu and Select in the right-click menu.

## 1.0.6 — 2026-11-10

### Added
- Share a note from its … menu: pick a format and it opens the share menu. The desktop app saves the file and shows it in your file manager. Browsers offer the formats they can share, and PDF is left out there.
- Select mode for notes, from the new … button after New note or the desktop right-click menu. A bar under the search field acts on the ticked notes: Move, Share, Export, Pin, Duplicate, Archive, Tags, Color and Delete, plus Select all.
- Moving notes opens a Select Notebook popup with a Create Notebook option at the end.
- Sharing or exporting several notes makes one combined file.
- The installed web app appears in the device's share menu and turns shared text, images and PDFs into a new note.
- Icons on every entry in the … menus and the table actions menu.
- Clicking a website link in a note shows "Ctrl+click to open" under it.
- A line under the note title shows when it was created and last edited.
- An arrow at the end of the toolbar scrolls to the icons that don't fit.
- A button next to the theme switch shrinks the sidebar to icons.
- Click the Tags heading in the sidebar to fold all tags away.
- A focus button in the PDF viewer gives the PDF the whole window.

### Changed
- Sort options moved into the new … button in the note list.
- The note page is wider.
- The welcome guide on new installs covers sub-notes, note colors, select mode and focus mode.

### Fixed
- Links on colored notes in dark mode stand out from the text.
- The to-do tick now adapts to the color of its box.
- Opening an image full size no longer scrolls the note back to the top.
- The first PDF opened after launch no longer stays on "Opening…" until clicked again.
- The editor no longer keeps the processor busy while a note is open.

## 1.0.5 — 2026-11-08

### Added
- Background color for notes, from the note's … menu: three rows of presets (Soft, Vivid, Deep) that adjust for dark mode. The color shows on the note page and its card in the list.
- A vertical line beside sub-notes in the list, in the parent note's color.
- Export a note as PDF, text, JSON or HTML from the note's … menu.
- Table style, in the table options menu: highlight the header row or first column, and set the borders, color and text of the whole table, with a live preview.
- Cell style, in the row and column menu: set the color and text of the selected cells, with a live preview.
- The first click on a row or column handle selects it, and dragging the round grips extends the selection. A second click opens the menu.

### Changed
- Search moved from the sidebar to the top of the note list, so it stays open when the sidebar is floating.
- New app icon.
- A table's header row is no longer shaded or bold unless its highlight is turned on.

### Fixed
- Links, highlights and the active buttons in the text and image toolbars stay visible on colored notes, with their colors chosen to suit the note's color.

## 1.0.4 — 2026-11-07

### Added
- Link to note: link selected text to another note from the selection format bar, the note's … menu, or the desktop right-click menu. With nothing selected, it inserts the note's title as a link. Clicking a note link opens that note.
- The Link to note picker has a search field, shows a line of each note's text, and offers Remove link when the selection already links to a note.
- Undo and Redo buttons in the note header, greyed out when there is nothing to undo or redo.

### Changed
- A to-do's date opens a calendar right above its date button instead of the system picker, which could appear in the corner of the screen.

### Fixed
- Desktop app: right-click Undo and Redo are greyed out when there is nothing to undo or redo.

## 1.0.3 — 2026-11-06

### Added
- Inserting a table asks for the number of rows and columns.

### Changed
- Tables have a handle beside the current row and above the current column. Tapping one selects it and opens a menu with Cut, Copy, Paste, Add and Delete. A grid icon at the table's corner opens the same for the whole table, plus Add row, Add column and Delete table.
- Drag the pill on a column border to resize the column. It replaces the small x and + buttons around tables.

### Fixed
- A PDF or image over 200 MB no longer stops server sync; it stays on this device and the rest syncs.
- Desktop app: the sync server address must use https://, so the token is never sent unencrypted.

## 1.0.2 — 2026-11-06

### Added
- Desktop app: server sync. Settings → Sync takes the server address and sync token, and can show the pairing code for the Android app.
- Images have a Delete button in their toolbar.

## 1.0.1 — 2026-11-04

### Added
- Desktop app: right-click a note in the list for New note, New sub-note, Duplicate, Pin to top, Archive and Move to Trash.
- Desktop app: right-click in the editor or title for Cut, Copy, Paste, Undo, Redo and Select All, styled like the app's other menus.

### Fixed
- The selection format bar no longer slides under the editor toolbar when the selected text is in the first lines of a note.
- The selection format bar hides while the right-click menu is open.

## 1.0.0

First release.
