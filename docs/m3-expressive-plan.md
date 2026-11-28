# Android: Material 3 Expressive plan

Phase 1 audit, 2026-11-28. No code changed yet.

## 1. Current setup

| Item | Value |
|---|---|
| Compose BOM | `2026.11.01` (latest) |
| material3 (resolved) | `1.5.0` stable (latest stable; `1.6.0-alpha01` exists) |
| graphics-shapes (resolved) | `1.0.1`, pulled in by material3 at `compile` scope, so usable without a direct dependency. Latest is `1.1.0`. |
| Compose UI / animation | `1.13.0` |
| Kotlin | `2.0.21` (Compose compiler plugin, KSP `2.0.21-1.0.27`) |
| AGP / Gradle | `9.2.1` / `9.4.1` |
| compileSdk / targetSdk / minSdk | 37.1 / 36 / 26 |
| Icons | `material-icons-core 1.7.8` (only Material 2 artifact; icons only, fine to keep) + Lucide XML drawables |

Leftovers:
- **No `androidx.compose.material` components.** Only `material.icons.*` and `material-ripple` (transitive). Nothing to migrate.
- **No XML layouts for screens.** `res/layout` only holds 3 widget previews.
- **XML theme** `Theme.CleanNotes` uses the framework `Theme.Material(.Light).NoActionBar`. Only matters for the window background before Compose draws; keep.
- **View-based parts:**
  - `NoteView.kt` – the editor is the web Tiptap app in a `WebView` (`AndroidView`). Its toolbar, slash menu, task checkboxes, PDF viewer and image viewer are **HTML/CSS from `src/`**, not Compose.
  - `Export.kt` – offscreen `WebView` for printing. Not UI.
  - `Widgets.kt` – Glance widgets + `WidgetPickActivity`. Glance has no Expressive APIs.
  - `android.widget.Toast` in 5 files. Not themable; could become snackbars, but that is a behaviour change.
- **Already Expressive:** `ButtonGroupDefaults` connected shapes + `IconButtonDefaults.shapes()` in the list top bar and reminder form (`connectedShapes()` in `ReminderScreen.kt:402`), `PullToRefreshBox`, a hand-rolled `MorphFab` (`ListScreen.kt:770`), shared-bounds note open/close (`MainActivity.kt:63`), `animateItem` in Daily/Reminders/list.
- **Theme:** `MaterialTheme` with hand-made `Day`/`Night` schemes (`Theme.kt:37-75`). No dynamic colour. Many roles unset (secondary, tertiary, error, surfaceVariant, inverse*, surfaceDim/Bright, *Fixed), so M3 falls back to baseline purple for those.
- **Hard-coded colours outside Theme.kt:** none besides `Color.Transparent` and `scrim.copy(alpha)`. Note colours (`noteColor()`, HSL presets) are user data shared with web; they stay.
- **Motion:** no `tween()` anywhere; all `animate*AsState`/`AnimatedVisibility` use default springs, which are not MotionScheme-aware.
- **No spinners.** No `CircularProgressIndicator`/`LinearProgressIndicator`; loading is the pull-to-refresh indicator and "Syncing" text.
- **No bottom sheets.** All pickers are `AlertDialog` / `Dialog`.
- **Previews:** 4 `@Preview`s total (App.kt, ReminderScreen.kt).

## 2. Expressive API status in material3 1.5.0

Checked against the 1.5.0 class files (opt-in markers in bytecode), not docs.

| API | Status in 1.5.0 |
|---|---|
| `MaterialExpressiveTheme` | stable |
| `MotionScheme` (`expressive()`, `standard()`, spatial/effects specs) | stable |
| `ButtonGroup`, `ButtonGroupDefaults` (connected shapes) | stable |
| `ToggleButton` / `IconToggleButton` with `shapes` (checked morph) | stable |
| `Button`/`IconButton` `shapes` overloads (press morph) | stable |
| `FloatingActionButtonMenu`, `ToggleFloatingActionButton` | stable |
| `SplitButtonLayout` / `SplitButtonDefaults` | stable |
| `WideNavigationRail`, `ShortNavigationBar` | stable |
| `FloatingToolbar`, `FlexibleBottomAppBar` | stable |
| Wavy `LinearWavyProgressIndicator` / `CircularWavyProgressIndicator` | stable |
| **`LoadingIndicator`, `ContainedLoadingIndicator`, `LoadingIndicatorDefaults`** | **@ExperimentalMaterial3ExpressiveApi** |
| **`MaterialShapes`** (Cookie, Clover, Sunny, Pill…) and `RoundedPolygon.toShape()/toPath()` | **@ExperimentalMaterial3ExpressiveApi** |
| `DropdownMenuItem` checked/selected variants | @ExperimentalMaterial3ExpressiveApi |
| `androidx.graphics.shapes` (`RoundedPolygon`, `Morph`) | stable (1.0.1 transitive) |

**Upgrade need: none.** Current BOM already ships material3 1.5.0, the newest stable. Kotlin 2.0.21 and AGP 9.2.1 already build it. The existing `@OptIn(ExperimentalMaterial3ExpressiveApi::class)` on `ButtonGroup`/`connectedShapes` can mostly go; it is still needed only for `MaterialShapes`, `LoadingIndicator` and menu item variants.

Optional, not required:
- `graphics-shapes` direct dep at `1.1.0` – only if we call `Morph` directly and want the newer version. Otherwise use the transitive 1.0.1.
- `material3-adaptive-navigation-suite` 1.5.0 (+ `material3-adaptive` for `currentWindowAdaptiveInfo`) – gives `NavigationSuiteScaffold` that switches bar/rail/drawer by window size. **New dependency – needs your OK.** Without it, use `LocalWindowInfo`/`BoxWithConstraints` width breakpoints by hand.
- Kotlin 2.0.21 → 2.2.x: unrelated to Expressive. Skip unless you want it.

Single opt-in: add `freeCompilerArgs += "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi"` (and `ExperimentalMaterial3Api`) in `app/build.gradle.kts`, delete per-file `@OptIn`s.

## 3. Screens and components → M3 Expressive

Legend: **M** = shape morph earns its place, **–** = no morph (motion/colour only), **N** = leave alone.

### App shell

| Today | Becomes | |
|---|---|---|
| `CleanTheme` → `MaterialTheme` with partial schemes | `MaterialExpressiveTheme(motionScheme = MotionScheme.expressive())`, dynamic colour on 12+, full fallback `Day`/`Night` (all roles), full type scale incl. emphasized, `Shapes` set | – |
| Single-pane phone layout; list ↔ note via `AnimatedContent` + `sharedBounds` (`MainActivity.kt:228`) | **There is no three-column layout on Android today.** The web has rail / list / note columns; Android shows one at a time on every width. See decision D2. | – |
| `ModalNavigationDrawer` with views, notebooks, nested tag tree (`ListScreen.kt:225`) | Compact: keep modal drawer (or `ModalWideNavigationRail`). Medium: collapsed `WideNavigationRail` + list. Expanded: expanded `WideNavigationRail` (views/notebooks/tags) + list + note. | – |
| `NavigationDrawerItem` (views, notebooks, tags) | `WideNavigationRailItem`/drawer item with animated selected indicator (pill grows, colour fades) | – |
| Nested tag tree rows (expand chevron, `ListScreen.kt` drawer) | Chevron rotation on spatial spring; children enter with `expandVertically` + fade (effects spec) | – |

### Note list (`ListScreen.kt`)

| Today | Becomes | |
|---|---|---|
| `TopAppBar` + connected `FilledTonalIconButton`s (search, grid/list, sort, more) | `ButtonGroup` (connected). Grid/list becomes `FilledTonalIconToggleButton` with checked morph round ↔ squircle, icon cross-fades | **M** (toggle) |
| Search: `TextField` swapped into the top bar | Keep inline field (it is fast); animate in with `AnimatedContent` using MotionScheme. `SearchBar`/`ExpandedFullScreenSearchBar` would change behaviour (separate results surface) – see D5 | – |
| List rows / grid cards (`Surface` + `combinedClickable`) | Same, plus selected state: card corner 16 → 28dp and `secondaryContainer` tint on spatial/effects springs. Press feedback via ripple only | – (selection shape change, not a polygon morph) |
| Select-mode `Tick` (`ListScreen.kt:688`) | Circle → `MaterialShapes.Cookie4Sided`-ish fill morph on check, check icon draws in | **M** |
| Pinned / locked badges | Static badges; pin toggle animates where it is toggled (menu, pill) | – |
| Sub-note expand chevron (`NoteTitle`) | Rotation on spatial spring; children `animateItem` | – |
| Bulk action pill (`PillAction` row, `ListScreen.kt:394`) | `HorizontalFloatingToolbar` with `IconButton` `shapes()` press morph; Pin/Unpin as `IconToggleButton` | **M** (press) |
| `MorphFab` + `FabAction` (hand-rolled) | `FloatingActionButtonMenu` + `ToggleFloatingActionButton` (+ → × with container morph) + `FloatingActionButtonMenuItem`s. Removes the custom scrim math; keep `FabScrim` dim | **M** |
| `PullToRefreshBox` | `PullToRefreshBox` with `PullToRefreshDefaults.LoadingIndicator` (morphing) | **M** |
| Empty states | Unchanged text | N |
| Sort / overflow `Menu` (`Theme.kt:143`) | `DropdownMenu` with expressive `MenuDefaults` shapes; checked rows use `DropdownMenuItemChecked`/`Selected` (experimental) | – |

### Note screen (`NoteScreen.kt`, `NoteView.kt`)

| Today | Becomes | |
|---|---|---|
| `TopAppBar` back / undo / redo / more | Undo/redo as a connected `ButtonGroup` with press morph; back and more stay standard | **M** (press) |
| Daily-note prev/next day arrows | Connected pair, press morph | **M** (press) |
| Add FAB → `FabAction` list (image, PDF, …, `NoteScreen.kt:100`) | `FloatingActionButtonMenu` | **M** |
| Tag `FilterChip`s | `FilterChip` with animated container colour + leading check; chip shape change on select | – |
| **Editor toolbar, slash-command menu, task checkboxes, PDF viewer controls, image viewer** | **Live in the WebView (web CSS, `src/editor`).** Compose APIs cannot reach them. Options in D3. | N (native side) |
| Locked panel (`LockScreen.kt:117`) | Lock icon morph on unlock success; button `shapes()` | **M** (one-off) |

### Other views

| Screen | Becomes | |
|---|---|---|
| Daily (`DailyScreen.kt`, custom `Calendar`) | Day cells: selected day morphs circle → `MaterialShapes.Cookie`/squircle, "has note" dot fades. Month change slides on spatial spring | **M** |
| Tasks (`TasksScreen.kt`, `Checkbox`) | Keep `Checkbox` (its own check animation) but drive strikethrough/alpha + `animateItem` move to Done on effects/spatial springs | – (morph on a 18dp box is noise) |
| Reminders list (`RemindersScreen.kt`, `RoundTick`) | `RoundTick` → `IconToggleButton` with checked morph circle → filled squircle | **M** |
| Reminder editor (`ReminderScreen.kt`) | Already connected groups; switch to `ButtonGroup` + `ToggleButton` for repeat/day choices; `WheelTimePicker` unchanged | **M** (toggles) |
| Search results (`SearchScreen.kt`) | Rows `animateItem`; no morph | – |
| PDFs list (`PdfsScreen.kt`) | Rows `animateItem` | – |
| Trash (`TrashScreen.kt`) | Restore/delete buttons `shapes()`; `animateItem` on remove | – |
| Settings (`SettingsScreen.kt`, `Section`/`Choice`) | Theme/font/lock choices become a connected `ButtonGroup` of `ToggleButton`s (single-select); switches stay `Switch` | **M** (toggles) |
| Pair (`PairScreen.kt`) | "Waiting" state → `LoadingIndicator`; buttons `shapes()` | **M** |
| Dialogs (`AlertDialog`, `DatePickerDialog`, pickers) | Keep `AlertDialog`; buttons get `shapes()`; colours from theme; predictive back via `Dialog` default | – |
| Sheets | None exist. Pickers that list many items (`NotebookPicker`, `NotePicker`, `TagPicker`) could become `ModalBottomSheet` – behaviour change, see D4 | N |
| Loading | No spinners to replace. New `LoadingIndicator` only for: pull-to-refresh, pairing, backup/export in progress (currently Toast) | **M** |
| Glance widgets | Glance theme only; no Expressive support | N |

### Icon state changes

| Icon | Treatment | |
|---|---|---|
| Favourite / pin | `IconToggleButton` checked morph + filled/outline icon cross-fade | **M** |
| Task done (Tasks view, reminders) | Reminders: `RoundTick` morph. Tasks: `Checkbox` built-in | **M** / – |
| Expand/collapse tag, sub-notes | Rotation on spatial spring (a polygon morph on a chevron says nothing) | – |
| Sidebar/drawer toggle (menu icon) | Menu ↔ back icon via `AnimatedContent` cross-fade + rotate when rail expands (tablet only) | – |
| Grid/list, sort | Toggle morph on the button container; icon cross-fade | **M** |

## 4. Where morphing helps vs noise

Helps (binary state the user just changed, or "something is working"):
- FAB ↔ menu open, pin/favourite toggles, grid/list toggle, Settings single-select groups, reminder done tick, select-mode tick, selected calendar day, pull-to-refresh / pairing / backup loading.
- Press morph on buttons in connected groups (top bars, undo/redo, bulk toolbar) – small and cheap, matches M3E.

Noise (skip):
- List rows and cards: dozens on screen; polygon morph per row costs frames and distracts. Animate corner radius + colour on selection only.
- Tiny controls under 24dp visual (task `Checkbox`, chevrons, badges).
- Dialog buttons and plain `TextButton`s.
- Anything inside the WebView.
- Search field, drawer items: colour/indicator animation only.

## 5. Performance and accessibility notes for later phases

- All `Morph` / `RoundedPolygon` objects in one `Shapes.kt` as top-level `val`s or `remember`ed per component; animate a single `Float` progress and read it in the draw phase (`graphicsLayer`/`drawWithCache`), not in composition.
- No per-row infinite animations; `LoadingIndicator` only while loading.
- "Remove animations": read `Settings.Global.ANIMATOR_DURATION_SCALE == 0` once and swap `MotionScheme` for one with snap/instant specs on decorative transitions; state colour changes stay.
- 48dp touch targets: the list top bar sets `LocalMinimumInteractiveComponentSize` to `Unspecified` (`ListScreen.kt:362`) – must be revisited; `NoteTitle` chevron is 22dp with `clickable` (`ListScreen.kt:727`) – below 48dp today.
- Toggles keep a fixed label ("Grid view") with `Role`/`stateDescription` instead of swapping the description on check.

## 6. Decisions needed before Phase 2

- **D1 Dynamic colour.** Turning it on by default replaces the app's terracotta brand palette with the wallpaper's on 12+ phones (most users). Options: (a) on by default, (b) off by default + a Settings toggle "Use wallpaper colours", (c) always on as you wrote. Recommend (b); (b) adds one setting, which is a small behaviour addition.
- **D2 Three-column layout.** Android has none today. Building list + note side by side on medium/expanded widths (and rail at expanded) is a real layout change, not just restyling. Options: (a) build it in Phase 3 with `material3-adaptive` (new deps), (b) build it with plain width breakpoints (no deps), (c) skip, keep single-pane and only swap drawer → rail on wide screens. Recommend (b) or (c).
- **D3 WebView parts** (editor toolbar, slash menu, task checkboxes, PDF controls). Options: (a) leave alone, (b) Android-only CSS in `src/android.tsx` scope mimicking M3E shapes/springs (affects only the Android bundle), (c) change shared web CSS (web + desktop change too). Recommend (a) for this project; (b) as a separate task.
- **D4 Pickers as bottom sheets** (`NotebookPicker`, `NotePicker`, `TagPicker`): changes interaction (swipe-to-dismiss, half-height). Recommend keep dialogs.
- **D5 Search** as M3 `SearchBar`: changes how results show. Recommend keep the inline field, animate only.
- **D6 Dependencies.** None needed. Approve or decline: `graphics-shapes 1.1.0` direct, `material3-adaptive(-navigation-suite) 1.5.0` (only with D2a).
- **D7 Toasts** (5 files) → snackbars? Behaviour change. Recommend leave.

## 7. Phase plan (after approval)

1. **Foundation commit:** opt-in flags in Gradle; `MaterialExpressiveTheme` + `MotionScheme.expressive()`; full `Day`/`Night`; dynamic colour per D1; type scale incl. emphasized (Commissioner kept); `Shapes` + `MorphShapes.kt`; previews (light/dark/dynamic).
2. **Components commits** (one per area): list top bar + FAB menu + select tick + bulk toolbar; note screen bars + FAB menu; Settings/Reminder toggles; Daily calendar; Reminders tick; loading indicators; navigation per D2.
3. **Motion commit:** MotionScheme specs replace default springs; `animateItem` everywhere lists change; predictive back on note/reminder/settings/trash/pair transitions (`PredictiveBackHandler` driving the existing `AnimatedContent`); reduced-motion scheme.
4. Each commit: `./gradlew assembleDebug lint testDebugUnitTest`, emulator check, then your phone.
