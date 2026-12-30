# Changelog — Android app

## 1.14.0 — 2026-12-30

### Added
- Sync through a folder, without a server or an account. Settings → Sync → **Use a folder** takes a folder that an app such as Syncthing copies to your phone. Everything in it is encrypted. To add another device, scan its code or type the 24 words.

## 1.13.0 — 2026-12-29

### Changed
- The notes list has rounded rows, with space between pinned notes and the rest.
- In the grid, cards are as tall as their text, and a note with sub-notes takes the full width with its sub-notes under it. Pin and lock icons keep to the right edge of a card.
- Settings is laid out as grouped rows, in the same order as on the web.
- Disconnecting from the server asks first.

## 1.12.0 — 2026-12-29

### Added
- A bottom bar with Notes, Today, To-dos and PDFs. Notebooks and tags stay in the side menu.
- A reminder set for a time already past says it won't ring and offers tomorrow. Saving confirms the time it is set for.
- The reminder's time can be typed, and tapping a value on the time wheels picks it.
- Undo also shows after moving a note to the Trash from its own menu, and after moving reminders there.
- Leaving a reminder with unsaved changes asks before dropping them.
- A note's long-press menu shows its title and has Share and Export.
- Empty lists say what goes in them.

### Changed
- Tasks is now called To-dos, in the app and on its widget.
- Deleting a reminder is now Move to Trash, with Undo instead of a question. To-dos and notes that only lose their reminder still ask.
- New notes open with the cursor in the title and the keyboard up.
- A note's header takes less space, and the formatting toolbar sits above the keyboard.
- Reminders found by search open on the reminder page and show their time.
- Late reminders say Overdue, not only by color.
- Week view shows all-day items in full, and calendar ticks are easier to hit.
- Notification and exact alarm permissions are asked for when a reminder is saved, with the reason.
- Settings has fewer bold buttons, and choices open in a list. The lock timer shows only once a password is set.
- Locking a note, or removing its lock, shows its result in the message bar.
- Text handles in the editor use the app's color.

### Fixed
- Today's counts in the side menu, month calendar and tile now agree and include to-dos with a date.
- A repeating reminder saved with a past time starts at its next time instead of never ringing.
- Changes made in the reminder's time editor are no longer lost on Save.
- Text typed in a note or reminder is kept when the phone is rotated.
- Search and closing notes stay fast with many notes.
- Large text sizes fit, colored notes are easier to read, and TalkBack reads dates, ticks and the time wheels properly.
- To-do times follow the phone's language and time format.

## 1.11.0 — 2026-12-03

### Added
- Pinch the week or day calendar to zoom in and out; the zoom level is kept.
- On wide screens, a new note or a note link opens beside the current note.

### Fixed
- The pop-up for adding a reminder or to-do from the calendar no longer slips under the keyboard.

## 1.10.0 — 2026-11-30

### Added
- Today has a day and week calendar. A floating pill at the bottom switches between Month, Week and Day; it hides while scrolling down and comes back on the way up.
- In the calendar, tap an empty slot, or hold and drag over a stretch of time, to add a reminder or to-do there; More… opens the full reminder form with the time filled in.
- Long-press a reminder in the calendar to pick it: drag to move it, also to another day in the week, or drag the handles on its top and bottom edges to change when it starts and ends.
- To-dos with a date but no time show in an all-day row above the calendar.
- On wide screens and in landscape, the list and the open note sit side by side; with no note open in Today, the week or day calendar shows beside the list.
- Settings → Reminders can delete completed reminders after 7, 15 or 30 days.

### Changed
- Reminders are part of Today: the Today, Scheduled and Completed tiles sit under the month calendar and show their lists when picked.
- Today's + button in the top bar adds a reminder or opens the daily note, in place of the floating button.
- Today's daily note card is hidden while the note is empty.

## 1.9.0 — 2026-11-29

### Added
- Reminder cards show the reminder's to-dos, which can be ticked right on the card.
- Reminders can hold images: the image button in a reminder adds photos, shown as thumbnails on its card and in the reminder. Tapping one opens it full screen, with pinch to zoom.

### Changed
- Swiping back from a note or reminder shows the list behind it from the start of the gesture.

### Fixed
- Images and PDFs that were added and then removed, or picked for a reminder that was cancelled, no longer take up space; they are cleared when the app starts.

## 1.8.1 — 2026-11-28

### Fixed
- The app no longer closes when leaving a note with the back button or gesture after typing and closing the keyboard.

## 1.8.0 — 2026-11-28

### Changed
- A new Material 3 Expressive look: fuller colours from the app's palette, buttons that change shape when pressed or switched on, and spring-based motion throughout.
- The + button opens its actions as a menu and turns into a round ×.
- The grid/list button in the notes list is a toggle; Theme, Fonts and Colours in Settings are rows of connected buttons.
- Select ticks, reminder and to-do ticks, and the picked day in Today change shape when set.
- Pull to refresh shows a shape-changing loading indicator.
- On wide screens and in landscape, the sidebar stays open beside the notes list.
- Holding the back gesture shrinks the note, reminder, Settings, Trash and server screens before they close.
- Lists animate notes and tasks as they are added, removed or moved; a ticked task glides into Completed; tags and sections fold open and closed.
- With the system's Remove animations setting on, changes happen at once.

### Added
- Settings → Appearance → Colours can use the wallpaper's colours (Android 12 and later).

## 1.7.0 — 2026-11-25

### Added
- Lock note in a note's menu encrypts its content with AES-256, under one password for the whole app, the same one as on the web app. Titles, tags and notebooks stay visible. Locked notes lock again when the app has been away longer than the time set in Settings → Locked notes.
- Export encrypted in Settings → Backup saves a backup encrypted with AES-256-GCM and a password (PBKDF2-SHA256). Import asks for the password, and opens encrypted backups made on the web app too.

### Fixed
- The Daily calendar's month name and the Reminders widget's week sections follow a change of the phone's language without restarting the app.

## 1.6.1 — 2026-11-23

### Added
- Deleting a notebook can also move its notes to the Trash.

### Fixed
- The Reminders widget no longer turns into the Tasks widget after a while.
- A new to-do made with Enter no longer takes the reminder time of the to-do above it.
- Turning sync off and on again sends the notes this phone got from other devices too, so a rebuilt server gets everything.

## 1.6.0 — 2026-11-22

### Added
- Home-screen widgets for Tasks, Reminders and Notes, each in 2x2, 3x3 and 4x2, resizable and scrollable, with previews in the widget picker.
- The Tasks widget ticks off tasks in place; tapping a task opens its note.
- The Reminders widget has + for a new reminder; tapping one opens it.
- The Notes widget shows the notes you pick in a grid when adding it (or reconfiguring it), and has a button for a new note.
- Back from a note or reminder opened from a widget leaves the app instead of showing the notes list.

### Changed
- The reminder time picker is a set of scrolling wheels for hours, minutes and AM/PM instead of a clock dial.
- Scheduled reminders are grouped under Tomorrow, This week, Next week, This month and Later.

## 1.5.0 — 2026-11-21

### Added
- Today lists the reminders due on the picked day under its daily note.
- Long-press the daily note for its menu (background color, reminder, share, export, trash), or a reminder to complete, favorite or delete it.
- The calendar marks days that have a reminder still to do.

### Changed
- Tapping a date in the calendar picks it instead of opening its note; tap the note below to open it. Browsing dates no longer creates empty notes.
- Today shows only the picked day's note instead of every daily note.
- A daily note's menu no longer offers Pin, Archive or moving it, as on the web.

## 1.4.1 — 2026-11-21

### Changed
- The icons at the top right of the notes list (Search, view, sort, more) and of a reminder (Edit, Delete, Favorite) sit together as one connected button group.
- Built against the latest Compose libraries.

## 1.4.0 — 2026-11-19

### Added
- Reminder notifications have Done, which completes the reminder or ticks the to-do, and Dismiss. Done on a repeating reminder leaves its next time as it is.
- Select mode on Reminders has Select all and Cancel.

### Changed
- Tapping a reminder opens it to read. The pencil button edits it, with Cancel and Save.
- Deleting a reminder, from its page or from select mode, asks first.

## 1.3.0 — 2026-11-17

### Changed
- Add reminder on a note (long-press, the note's menu or the bell under its title) opens the reminder page with the note attached as a card, instead of a date pop-up. Tap the card to open the note, or × to detach it. A note with a reminder offers Edit reminder instead.
- Completing or deleting a reminder no longer touches its note.
- On a to-do's date, Add reminder opens the same page with the to-do as the title. A date alone still only puts it in Tasks.
- Tapping a reminder opens it for editing instead of opening its note; its note shows as a card underneath.
- The reminder page grows out of its card, or the + button, the way a note does.
- Reminders set on a note before this version are moved to the Reminders page with the note attached.

## 1.2.0 — 2026-11-16

### Added
- A Reminders page in the menu, grouped into Today, Scheduled and Completed. Reminders can be favorited, which keeps them at the top.
- Add reminder makes a reminder with a title, to-dos, a date and time, and a repeat (daily, weekly, monthly or yearly). Completing it ticks its to-dos.
- Long-press reminders to select several, then Complete, Favorite or Delete them together.
- The + button in the notes list and inside a note opens into a menu of actions, including New note and Add reminder.

### Fixed
- A completed repeating reminder stays completed, instead of moving to its next time.
- If the sync server loses its data or is restored from an older copy, the app now notices and sends all its notes again, instead of quietly no longer syncing.
- Syncing very large PDFs and images no longer runs out of memory and closes the app.

## 1.1.0 — 2026-11-16

### Changed
- The app is now called Sheaf Notes, and its app ID is now `com.alkisstam.notes`. Android treats it as a new app, so it won't update the old Clean Notes: install it alongside, pair it with your sync server (Settings → scan the QR code from the web app) and sync, check your notes are there, then uninstall Clean Notes. Notes that were never synced, like PDFs or images over 200 MB, are only in the old app; export a backup from it first.
- Menus now have the same background color as the rest of the app.

### Added
- A new install starts with a "Welcome to Sheaf Notes" guide in a Getting started notebook. After pairing, it merges with the web app's copy instead of showing up twice.

## 1.0.9 — 2026-11-15

### Added
- Opening a note animates: the card or row you tap grows into the full note, and shrinks back into it when you close the note. Works from the notes grid and list, Daily, Tasks, Search and PDFs.
- Showing or hiding sub-notes animates: they fade in or out, the notes below slide into place, and the arrow turns.

## 1.0.8 — 2026-11-14

### Added
- Reminders for whole notes. Add reminder in a note's long-press and … menus, or the pill under Tags inside the note, picks a date and time; a date without a time reminds at 9:00. The pill shows the reminder once set.
- A breadcrumb above the note title shows where the note is, like Notebooks › Projects › Clean Notes › To-Do. Tap a parent note to open it.
- Pinch or double tap to zoom images and PDFs. A zoomed image can be dragged around.

### Fixed
- The formatting pop-up no longer shows a button as on (like Bold) after you select different text.
- A selected image's toolbar and resize handle go away when you tap anywhere outside the image.

## 1.0.7 — 2026-11-12

### Added
- Reminders for to-dos. The date dialog, in Tasks and from a to-do's date button, has an Add reminder row that picks a time on that date. A notification shows at that time and opens the note. Ticking the to-do stops it.
- The reminder time shows after the date, like "Today 09:00".
- A copy button in the corner of each code block copies its code.
## 1.0.6 — 2026-11-11

### Added
- Email addresses and phone numbers in notes become links that open the mail app or the dialer. Numbers starting with + or with 10 or more digits link as you type, and pasted numbers can have spaces.

### Fixed
- Closing a note returns the list to where you were instead of the top.

## 1.0.5 — 2026-11-10

### Added
- Share a note from its ⋮ menu: pick PDF, Text, JSON or HTML and the system share menu opens.
- Select mode for notes, from the list's ⋮ menu or a long press, with a tick-box on each note and Select all. A floating bar offers Move, Share, Pin and Delete, and More has Export, Duplicate, Archive, Tags and Color.
- Moving notes opens a Select Notebook popup with a Create Notebook option at the end.
- Sharing or exporting several notes makes one combined file.
- "New note - Clean Notes" in the system share menu turns shared text, images and PDFs into a new note.
- Icons on every entry in the ⋮, long-press and sort menus.
- Tapping a website link in a note shows an "Open link" button under it.
- A line under the note title shows when it was created and last edited.
- An arrow at the end of the toolbar scrolls to the icons that don't fit.

### Fixed
- Links on colored notes in dark mode stand out from the text.
- The to-do tick now adapts to the color of its box.
- Opening an image full size no longer scrolls the note back to the top.
- The first PDF opened after launch no longer stays on "Opening…" until tapped again.
- The editor no longer keeps the processor busy while a note is open.

## 1.0.4 — 2026-11-08

### Added
- Background color for notes, from the note's ⋮ menu or a long press: three rows of presets (Soft, Vivid, Deep) that adjust for dark mode. The color shows on the note page and its card in the list and grid.
- A vertical line beside sub-notes in the list and grid, in the parent note's color.
- Export a note as PDF, text, JSON or HTML from the note's ⋮ menu.
- Grid view for the notes list, with a toggle that is remembered.
- Table style, in the table options menu: highlight the header row or first column, and set the borders, color and text of the whole table, with a live preview.
- Cell style, in the row and column menu: set the color and text of the selected cells, with a live preview.
- The first tap on a row or column handle selects it, and dragging the round grips extends the selection. A second tap opens the menu.

### Changed
- Tags on a note are set from an "Add tags" popup under the title.
- Back from a linked note returns to the note that linked to it.
- New app icon.
- A table's header row is no longer shaded or bold unless its highlight is turned on.
- The keyboard stays hidden while selecting table cells and in the table menus.

### Fixed
- Opening a colored note no longer flashes another color first.
- Links, highlights and the active buttons in the text and image toolbars stay visible on colored notes, with their colors chosen to suit the note's color.
- Sub-notes in the list keep a gap between their colored card and the vertical line.

## 1.0.3 — 2026-11-07

### Added
- Link to note: link selected text to another note from the selection format bar, the system text selection menu, or the note's ⋮ menu. With nothing selected, it inserts the note's title as a link. Tapping a note link opens that note.
- The Link to note picker has a search icon, shows a line of each note's text, and offers Remove link when the selection already links to a note.
- A Sort button in the notes list: Last edited, Date created or Title. The choice is remembered.
- Move into note has a search icon to find the note.

### Changed
- A to-do's date in a note opens the same calendar as the Tasks screen.
- Viewing an image full screen hides the top bar and tags, as the PDF viewer does. Back closes the image.

## 1.0.2 — 2026-11-06

### Added
- Inserting a table asks for the number of rows and columns.

### Changed
- Tables have a handle beside the current row and above the current column. Tapping one selects it and opens a menu with Cut, Copy, Paste, Add and Delete. A grid icon at the table's corner opens the same for the whole table, plus Add row, Add column and Delete table.
- Drag the pill on a column border to resize the column. It replaces the small x and + buttons around tables.
- Menus have larger rounded corners and roomier rows, and the + menu shows an icon for each option.
- Long-pressing a note opens its menu in the middle of the screen.

### Fixed
- Adding a large PDF no longer crashes the app, and neither does Download / Open with on one. Files over 200 MB are refused with a message.
- Undo after deleting an image brings the image back instead of a broken block.
- A backup restored while a sync runs now sends its notebooks and deletes to the server.
- A note that fails to save shows a message instead of losing the edit silently.
- A PDF or image over 200 MB no longer stops sync; it stays on this device and the rest syncs.

## 1.0.1 — 2026-11-06

### Added
- A + button in a note for New note, New sub-note, Add image and Add PDF. New sub-note moves here from the ⋮ menu.
- Undo and Redo buttons in a note, greyed out when there is nothing to undo or redo.
- Long-press a note in the list for the same options as its ⋮ menu.
- Images have a Delete button in their toolbar.

### Changed
- Pinned notes show a pin icon after the title instead of the word "Pinned".
- The selection format bar appears below the selected text, clear of the system's Cut/Copy bar.
- PDFs open full screen with only their own toolbar; back still closes them.
- A new note or sub-note left empty is discarded on leaving it.

### Fixed
- The QR scanner in Settings → Connect crashed the release build before opening.
- The keyboard no longer opens when a PDF opens or when an image is tapped.
- Tapping low in a note scrolls the cursor above the keyboard.

## 1.0.0 — 2026-11-05

First release. Notes work fully offline on the phone; syncing with the web app is optional and goes through your own Clean Notes server.

### Added
- Notes edited with the same editor as the web app: formatting toolbar, slash commands, tables, task lists with due dates, images and PDFs.
- Images and PDFs added from the phone's file picker; PDFs open in the web's viewer with search, zoom and dark mode. Download buttons hand the file to other apps through "Open with".
- Sync with the web app: connect by scanning the QR code in the web's Settings → Sync, or by entering the server address and token. Changes sync on leaving the app, a minute after editing, and every 15 minutes in the background, including edits made offline.
- Drawer in the web's order with its icons and counts: All notes, Today, Tasks, PDFs, Pinned, Archive, Trash, Notebooks and Tags.
- Today: a Daily notes page with the web's calendar; tap a day to open its note, and step between days with the arrows in a daily note.
- Tasks from every note, grouped into Overdue, Today, Upcoming, No date and Completed, with due dates and quick add to today's note.
- Notebooks: create, rename, delete, and move notes between them.
- Tags: chips on each note with suggestions, a collapsible tag tree, and renaming or deleting a tag across all notes.
- Sub-notes: nested in the list with collapse arrows, New sub-note, Move into note and Move to top level.
- Pinned and Archive, and a Trash with Restore, Delete forever and Empty Trash.
- Search across titles, text, tags and the text inside PDFs, ignoring case and accents (Greek included); a PDF hit opens at the matching page.
- Settings: System, Light or Dark theme; the web's fonts or the phone's own; sync status with Sync now; backup export and import in the web's backup format; storage used and app version.
