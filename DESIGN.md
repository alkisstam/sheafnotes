---
name: Sheaf Notes
description: Local-first notes. A quiet page over a soft aurora.
colors:
  accent: "#0b6965"
  accent-night: "#5eead4"
  accent-ink: "#ffffff"
  accent-ink-night: "#04201d"
  indigo-end: "#3b4fc4"
  indigo-end-night: "#93b4ff"
  danger: "#b4233c"
  danger-night: "#ff8fa0"
  mark: "#ffe894"
  mark-ink: "#2b2405"
  canvas: "#eef3fc"
  canvas-night: "#070b17"
  rail: "#e8eef9"
  rail-night: "#0a0f1e"
  list: "#f3f6fd"
  list-night: "#0d1324"
  paper: "#fbfcff"
  paper-night: "#111829"
  raised: "#ffffff"
  raised-night: "#1b2438"
  ink: "#151a2e"
  ink-night: "#e9edf9"
  ink-2: "#424a63"
  ink-2-night: "#b3bbd2"
  ink-3: "#515972"
  ink-3-night: "#98a1bb"
  line-control: "#7d86a1"
  line-control-night: "#707a97"
typography:
  display:
    fontFamily: "Commissioner Variable, system-ui, sans-serif"
    fontSize: "33px"
    fontWeight: 600
    lineHeight: 1.18
    letterSpacing: "-0.021em"
  headline:
    fontFamily: "Commissioner Variable, system-ui, sans-serif"
    fontSize: "24px"
    fontWeight: 600
    lineHeight: 1.25
    letterSpacing: "-0.015em"
  title:
    fontFamily: "Commissioner Variable, system-ui, sans-serif"
    fontSize: "19px"
    fontWeight: 600
    lineHeight: 1.2
    letterSpacing: "-0.012em"
  prose:
    fontFamily: "Literata Variable, Georgia, serif"
    fontSize: "16.5px"
    fontWeight: 400
    lineHeight: 1.68
  body:
    fontFamily: "Commissioner Variable, system-ui, sans-serif"
    fontSize: "13.5px"
    fontWeight: 400
    lineHeight: 1.45
  body-sm:
    fontFamily: "Commissioner Variable, system-ui, sans-serif"
    fontSize: "12.5px"
    fontWeight: 400
    lineHeight: 1.42
  label:
    fontFamily: "Commissioner Variable, system-ui, sans-serif"
    fontSize: "12px"
    fontWeight: 500
    lineHeight: 1.45
  meta:
    fontFamily: "JetBrains Mono Variable, ui-monospace, monospace"
    fontSize: "11px"
    fontWeight: 400
    lineHeight: 1.5
rounded:
  xs: "5px"
  sm: "7px"
  base: "9px"
  md: "12px"
  lg: "16px"
  xl: "24px"
  pill: "999px"
spacing:
  "1": "2px"
  "2": "4px"
  "3": "6px"
  "4": "8px"
  "5": "10px"
  "6": "12px"
  "7": "16px"
  "8": "24px"
components:
  button:
    textColor: "{colors.ink}"
    rounded: "{rounded.base}"
    padding: "0 12px"
    height: "32px"
  button-primary:
    backgroundColor: "{colors.accent}"
    textColor: "{colors.accent-ink}"
    rounded: "{rounded.base}"
    padding: "0 12px"
    height: "32px"
  button-danger:
    textColor: "{colors.danger}"
    rounded: "{rounded.base}"
    padding: "0 12px"
    height: "32px"
  icon-button:
    textColor: "{colors.ink-2}"
    rounded: "{rounded.base}"
    size: "30px"
  icon-button-small:
    textColor: "{colors.ink-2}"
    rounded: "{rounded.sm}"
    size: "24px"
  input:
    backgroundColor: "{colors.paper}"
    textColor: "{colors.ink}"
    rounded: "{rounded.base}"
    padding: "0 10px"
    height: "36px"
  nav-row:
    textColor: "{colors.ink-2}"
    rounded: "{rounded.base}"
    padding: "0 6px"
    height: "30px"
  note-row-active:
    backgroundColor: "{colors.raised}"
    textColor: "{colors.ink}"
    rounded: "{rounded.md}"
    padding: "10px 10px 9px"
  tag-chip:
    textColor: "{colors.ink}"
    rounded: "{rounded.pill}"
    padding: "0 2px 0 8px"
    height: "23px"
  menu:
    backgroundColor: "{colors.raised}"
    textColor: "{colors.ink}"
    rounded: "{rounded.md}"
    padding: "4px"
  dialog:
    backgroundColor: "{colors.raised}"
    textColor: "{colors.ink}"
    rounded: "{rounded.lg}"
    padding: "16px 18px 18px"
    width: "420px"
  toast:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.paper}"
    rounded: "{rounded.md}"
    padding: "8px 14px"
---

# Design System: Sheaf Notes

## Overview

**Creative North Star: "Paper Under the Aurora"**

The sky glows at the edges and the page stays quiet. A soft aurora sits behind the whole window, and each column covers more of it than the last: the sidebar lets most of it through, the list less, and the note almost none. Color marks where you are in the app. It fades out where you write.

Everything on top of that sky is compact and exact. Controls are small, labels are plain, and counts and dates sit in monospace like readouts. The note itself changes register: a warm reading serif, larger and looser than the interface around it, so writing feels like a page and not like a form.

The system rejects two looks. It is not a neon or AI-gradient app: no gradient text, no glowing buttons, no color wash over content. It is not a dense productivity tool: no crowded toolbars, no badges on everything, no status colors competing for attention.

This file covers the web app and the Linux desktop app, which share `src/styles/`. The Android app follows Material 3 Expressive, and its note view overrides these tokens in `src/styles/tokens.android.css`.

**Key Characteristics:**
- An aurora behind three columns that grow more opaque toward the note.
- One teal accent, paired with indigo only in the primary-action gradient.
- A sans for the interface, a serif for the note, a mono for data.
- Compact controls on a 2 to 24px spacing scale.
- Equal care for day and night themes; every color has both values.

## Colors

Pale sky and deep-water ink by day, near-black polar blue by night, with one teal accent in both. Tokens live in `src/styles/tokens.css`. Names below without a suffix are day values; the `-night` entry is the same token in the dark theme.

### Primary
- **Deep Teal** (#0b6965; night #5eead4): Links, focus rings, checked boxes, the active row's icon, today's date, the now line, drop targets. Its text partner is `accent-ink`.
- **Accent wash** (day `rgb(13 148 136 / 0.13)`, night `rgb(94 234 212 / 0.14)`): Selected and drop states, text selection, the active slash-menu row.

### Secondary
- **Aurora Indigo** (#3b4fc4; night #93b4ff): Only the end stop of the primary-action gradient, `linear-gradient(120deg, …)` from Deep Teal. It never appears alone.

### Tertiary
- **Late Red** (#b4233c; night #ff8fa0): Overdue items, delete actions and errors.
- **Highlighter** (#ffe894 with ink #2b2405; night `rgb(250 204 21 / 0.28)` with #fdf3c4): Highlighted text and search matches.

### Neutral
- **Sky** (`canvas`, #eef3fc; night #070b17): The window behind the aurora.
- **Rail, List, Paper** (#e8eef9, #f3f6fd, #fbfcff; night #0a0f1e, #0d1324, #111829): The three columns, laid over the aurora at 38%, 66% and 82% opacity.
- **Raised** (#ffffff; night #1b2438): Menus, dialogs, cards, the toolbar and the active note row.
- **Ink, Ink 2, Ink 3** (#151a2e, #424a63, #515972; night #e9edf9, #b3bbd2, #98a1bb): Main text, secondary text, and metadata or placeholders.
- **Control line** (#7d86a1; night #707a97): Borders of inputs, checkboxes and switches.
- **Hairlines** (day ink at 10% and 22%; night `rgb(226 233 255)` at 10% and 21%): `line` divides, `line-strong` outlines buttons.
- **State veils** (day ink at 5.5% and 9.5%; night 6.5% and 11%): `hover` and `active` fills.

### Note colors
People can color a note with one of 12 hues in 3 strengths: Soft, Vivid and Deep (`src/lib/colors.ts`). This is user data shared with Android, not decoration. On a colored note, `ink-2` and `ink-3` become shares of the main ink, and links and highlights switch to a set that contrasts with that hue (`data-tone`: warm, green or cool).

### Named Rules
**The Horizon Rule.** The aurora lives behind the columns and nowhere else. It never sits inside a card, menu, dialog or note.

**The One Gradient Rule.** The teal-to-indigo gradient marks a primary action or a picked tag. Text, borders, icons and backgrounds never use it.

**The Two Skies Rule.** No color ships with one value. Every new token gets a day and a night value, and both meet WCAG 2.2 AA: 4.5:1 for text, 3:1 for control borders.

## Typography

**Display and UI Font:** Commissioner Variable (with system-ui, sans-serif)
**Prose Font:** Literata Variable (with Georgia, serif)
**Data Font:** JetBrains Mono Variable (with ui-monospace, monospace)

**Character:** Commissioner is a plain, open sans that stays clear at small sizes. Literata gives the note the feel of a book page. JetBrains Mono sets numbers apart as facts. All three are bundled with the app, so they work offline.

### Hierarchy
- **Display** (600, 33px, 1.18, -0.021em): The note title. 28px on phones.
- **Headline** (600, 24px, 1.25, -0.015em): The reminder title and the fatal error page.
- **Title** (600, 19px, 1.2, -0.012em): List headings, dialog titles, the blank state.
- **Prose** (400, 16.5px, 1.68, Literata): Note text, in a column up to 820px wide including padding. Headings inside a note use Commissioner 600 at 1.62em, 1.28em and 1.06em.
- **Body** (400, 13.5px, 1.45): Interface text. 15px on phones. Row titles use weight 600.
- **Body small** (400, 12.5px, 1.42): Note previews and secondary controls.
- **Label** (500, 12px, 1.45): Section heads, field labels, hints. Sentence case.
- **Meta** (400 to 500, 11px, 1.5, JetBrains Mono): Dates, counts, times, word counts, shortcuts.

The app name in the sidebar is the one exception to the scale: weight 650 at 18px.

### Named Rules
**The Page and the Desk Rule.** Body text the person writes is in Literata. Everything else, titles and note headings included, is in Commissioner.

**The Readout Rule.** Monospace is for numbers, dates, shortcuts and code. It is never used to make a label look technical.

## Layout

Three columns fill the window: sidebar (244px by default), list (320px by default) and note (the rest). The first two can be resized, and the sidebar can shrink to 52px of icons. Only the columns scroll, never the page. Focus mode hides everything but the note.

- **1100px and up:** All three columns.
- **768 to 1099px:** List and note. The sidebar slides in from the left (up to 290px or 84% of the window) over a scrim.
- **767px and below:** One pane at a time. Icon buttons grow from 30px to 40px, small ones from 24px to 32px, and nav rows from 30px to 40px. Input text is 16px, so iOS does not zoom.
- **Note column of 900px or more:** A second note can open beside the first.
- **Note column under 820px:** An open PDF covers the note instead of sitting beside it.

Spacing runs 2, 4, 6, 8, 10, 12, 16, 24px. Steps of 2 to 8px sit inside controls, 10 to 16px pad rows and panels, and 24px separates blocks. Column headers, the note bar and the PDF bar are all 52px high, so their lines meet across the window.

### Named Rules
**The Shared Header Rule.** Every column's top bar is 52px high. A new column or pane matches it.

## Elevation & Depth

Depth comes mostly from opacity and tone: the columns veil the aurora, and `raised` lifts a surface one step. Shadows are kept for things that float or are picked up. They are blue-tinted by day and black by night. A faint grain covers the sidebar (20% by day, 12% by night). Nothing uses blur.

### Shadow Vocabulary
- **Float** (`0 1px 2px rgb(30 41 99 / 0.08), 0 16px 40px -12px rgb(30 41 99 / 0.28)`; night `0 1px 2px rgb(0 0 0 / 0.4), 0 16px 44px -10px rgb(0 0 0 / 0.7)`): Menus, dialogs, pop-ups, toasts, the format bar.
- **Lift** (`0 3px 12px -4px rgb(30 41 99 / 0.2)`; night `0 3px 12px -4px rgb(0 0 0 / 0.5)`): The active note or reminder, with a 1px hairline ring, and the chosen segment of a switcher.
- **Page** (`0 1px 2px rgb(30 41 99 / 0.14), 0 6px 22px -8px rgb(30 41 99 / 0.3)`, both themes): PDF pages.

### Named Rules
**The Float or Flat Rule.** If it floats over other content, it gets the float shadow, and `raised` surfaces add a hairline border. If it sits in a column, it is flat unless it is the active item.

## Shapes

Corners are gentle and grow with the size of the thing: 5px for inline code, highlights and focus rings; 7px for menu items and small buttons; 9px for buttons, inputs and nav rows; 12px for rows, menus and cards; 16px for dialogs, tiles and larger pop-ups; 24px for sheets and the reminder card. Pills are for tags, due dates and the reminder button. Checkboxes and color swatches are circles.

A nested corner is always smaller than the one around it, as with 7px items in a 12px menu. Borders are 1px hairlines, and checkboxes use 1.5px. Icons are Lucide outlines, mostly 14 to 16px, in the color of their text.

## Components

### Buttons
Small, quiet and outlined; only the main action carries color.
- **Shape:** Gently curved (9px), 32px high, 12px side padding, 7px between icon and label, weight 500.
- **Default:** Transparent with a `line-strong` border. Hover adds the `hover` veil.
- **Primary:** The accent gradient with `accent-ink` text and no visible border. The solid `button-primary` token is the gradient's first stop. Hover brightens it by 8%.
- **Danger:** Red text and border; hover adds a red wash. Never a filled red button.
- **Link button:** 12px, weight 500, underlined with `line-strong`.
- **Focus:** A 2px accent outline with a 1px offset, on every control that has no focus style of its own.
- **Disabled:** 50% opacity.

### Icon Buttons
The app's most common control. 30px square (24px small), 9px corners, `ink-2` icon.
- **States:** Hover adds the `hover` veil and full ink. Pressed or expanded uses `active`.
- **Accent:** The gradient-filled plus button in the list header. It shrinks to 95% when pressed.
- Give every icon button an accessible label.

### Chips
- **Tag chip:** A 23px pill on the `hover` veil. The parent path is in `ink-3` and the last part in full ink, weight 500. A round button removes it.
- **Tag pick:** A 26px pill in dialogs. Picked ones take the accent gradient.
- **Due date:** A 21px mono pill. Late ones use the red wash and red text at weight 600.

### Cards and Rows
Lists are rows, not cards. Only the active one lifts.
- **Note row:** 12px corners, 10px padding, with a title (weight 600), a two-line preview and a mono meta line. Hover adds a veil. Active is `raised` with a hairline ring and the lift shadow. Actions appear on hover or focus, and always on phones.
- **Drop target:** Accent wash with a 1.5px inset accent ring, the same for rows and notebooks.
- **Reminder tile:** 16px corners on the `hover` veil, with an icon, a 19px count and a label. Selected uses the accent wash with accent text.
- **PDF card:** `raised` with a hairline border and 12px corners. The border turns accent while the PDF is open.

### Inputs / Fields
- **Style:** `paper` fill, 1px `line-control` border, 9px corners, 36px high, 14px text.
- **Search:** No border. It sits on the `hover` veil at 32px high, then turns to `paper` with a 2px inset accent ring on focus.
- **Focus:** An accent outline or accent border.
- **Error:** A 12px red message under the field, weight 500, that says what went wrong.

### Navigation
- **Sidebar row:** 30px high, 9px corners, an icon, a label and a mono count, in `ink-2`.
- **Active:** `active` veil, full ink, weight 500, and an accent icon.
- **Section heads:** 12px, weight 500, `ink-3`, sentence case.
- **Tags:** A tree with chevrons that turn 90 degrees. Tags without children show a hash.

### Menus and Dialogs
- **Menu:** `raised`, hairline border, 12px corners, 4px padding, 30px items with 7px corners. It rises 6px in 0.12s. Checked items show an accent tick.
- **Dialog:** 420px (540px wide version), 16px corners, over a scrim. Actions sit at the bottom right with the main one last.
- **Toast:** Ink background with paper text, centered at the bottom, with an underlined action such as Undo.

### Format Bar
The one inverted surface in the note: a dark strip (light at night) over selected text, with 29px buttons and an accent fill for active formats. Image tools use the same bar.

### Calendar and Agenda
The month grid is mono. Today is accent text, the picked day is solid ink with paper text, and a 3px dot marks days with content. In the day and week view, events are `raised` blocks with a 3px accent edge, and a 2px accent line with a dot shows the current time.

### Motion
One curve, `cubic-bezier(0.2, 0.7, 0.2, 1)`. State changes take 0.1 to 0.15s, menus 0.12s, dialogs 0.18s, column changes 0.24 to 0.26s. On load, the columns fade in from left to right (0.5s, 0.08s apart) and rows rise 6px. The aurora drifts into place once over 4.8s and then rests. With reduced motion on, all of it is effectively instant.

## Do's and Don'ts

### Do:
- **Do** use the tokens in `src/styles/tokens.css` for every color, size, space and radius.
- **Do** give each new color a day and a night value, and check both for WCAG 2.2 AA contrast.
- **Do** keep the note the calmest surface in the window: 82% paper, serif text, no decoration.
- **Do** keep one primary button per view or dialog.
- **Do** pair color with a second cue, such as weight, an icon or a line-through, for late, done and active states.
- **Do** check shared editor style changes in the Android note view too.
- **Do** honor `prefers-reduced-motion`, and let ambient motion play once and stop.

### Don't:
- **Don't** drift into a neon or AI-gradient look: no gradient text, glowing buttons or purple-blue washes over content.
- **Don't** drift into a dense productivity tool: no crowded toolbars, badges everywhere or competing status colors.
- **Don't** put the aurora inside cards, menus, dialogs or empty states, or use the accent gradient as a background for any of them.
- **Don't** use a second accent color. Indigo only finishes the primary gradient.
- **Don't** add a shadow to an item resting in a column unless it is the active one.
- **Don't** set interface text, titles or headings in Literata.
- **Don't** write labels in all caps.
