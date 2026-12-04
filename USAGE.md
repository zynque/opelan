# Usage

How to drive the Opelan workbench today. Run `build.bat`, serve the repo
root, open `index.html`.

## Workbench shell

- **Documents menu** — the hamburger button in the title bar drops down a
  menu: **New Document** prompts for a name and creates `untitled@v0`
  (etc.) under a slugified URL; the **Documents** section lists stored
  heads as `label vN` — click one to open its head version. The open
  document is checked; clicking outside the menu dismisses it.
- **Title bar** — beside the menu it names the open document as
  `label — url@vN`, then **Save** appends a
  new version of the open document to the store (IndexedDB) — every save
  is a new `vN`, old versions are never overwritten.
- **Sync** — toggles live sync of the open document between tabs of this
  browser (BroadcastChannel; no server). Edits in either tab appear in the
  other; concurrent edits merge. Synced documents stay drafts — saving to
  the store is still explicit.
- The blue status strip shows the last action; the `url@v` label lives in
  the title bar.

## Document pane (TypedDoc)

A document opens on its editing surface — the `edit` text editor with a
live preview beside it where the language defines one (`eval` for the
expression dialect, the definition summary for `lang:` documents,
`preview` for markdown); the sheet opens straight onto its `sheet`
application view. Switch surfaces with the toolbar. The three kinds:

- **editor** — the structural outliner (below).
- **text** — the document's text surface in a CodeMirror editor.
  Typed documents use their dialect's parse/print; everything else uses
  the outline format. Edits reparse the whole text; malformed input
  becomes gaps, not errors.
- **Sidebar** — the dialect's derived views (e.g. `print`, `eval` for the
  expression dialect; `sheet`, `formulas` for the sheet dialect),
  re-rendered live on each change. Gaps render as
  yellow chips. Fragments tagged with a source node show a `node #n`
  tooltip and select that node in the structural editor when clicked.

Toolbar also shows the document's type label ("raw document", the
dialect name, or `unknown:` ref), plus two update controls: **Update
(N)** appears when `N` of the document's external refs pin versions
behind a store head — a pending update — and clicking it bumps every
version pin to its head as one ordinary, versioned edit; **auto-update** writes
an opt-in flag into the document so those accepts happen without the
click (saving a dependency cascades version-pin bumps through every flagged
dependent). A **broken: N** marker counts refs that pin a node that no
longer exists at the head — they can't be bumped; the tooltip lists
them. The seeded documents in the menu include the samples: **Expression
sample** is a typed expression-dialect document, **Markdown notes** is
a typed markdown document — its `edit` view is a free-text editor with
marked-up `#`/`##` headings, `* ` items, and `*italic*`/`**bold**`,
beside a live formatted `preview` — and **Household
budget** is the typed spreadsheet — rows
of label, literal, and formula cells (`qty * price`, a summed total,
`total / people`) whose `sheet` view computes values and whose
`formulas` view shows the expressions.

Sheet cells are projected editors: value cells (labels, numbers, gaps)
and every cell in the `formulas` view show a text box — edit in place,
Enter or click-away commits, Escape reverts. A commit rewrites the
source node in place, so formulas referencing the cell recompute.
Typing `?` writes a gap; text that parses as an expression (numbers,
cell refs like `B2`, `a * b`) becomes formula content; text that
doesn't parse but mentions a cell (`B2`, `ref:N`) is kept as a gap;
anything else is a label.
Gap cells show in yellow. The cell grammar is `lang: expression` at
the version the sheet's ref pins, so a gap heals (computes) once the
sheet's version pin bumps to a version that can read it — via the Update
button or auto-update, not just by saving the definition. Computed
values are formatted by the `sheet` view's `currency` setting in
`lang: sheet`.

The seeded `lang: expression` starts without `/`, so the budget's
`per person` cell starts as a gap: the demo's healing moment
(`DEMO.md`). **Reset** clears the store and reseeds.

## Structural editor keys

With the outline focused:

| Key | Action |
|---|---|
| Up / Down | move selection (pre-order) |
| Enter | new sibling after selection |
| Shift+Enter | new child of selection |
| Tab / Shift+Tab | indent / outdent |
| F2 or double-click | edit node inline; Enter commits, Escape cancels |
| Delete / Backspace | remove subtree (stays detached until Compact) |
| Ctrl+X / Ctrl+C / Ctrl+V | cut / copy / paste subtree |
| Ctrl+Z / Ctrl+Shift+Z / Ctrl+Y | undo / redo |
| Ctrl+Enter | follow the selected node's ref |
| Escape | deselect |

Toolbar buttons: **New** (empty doc), **Sample** (manifesto doc),
**Compact** (garbage-collect detached nodes, remap ids).

### Node data syntax

Typed into the inline edit box:

- `abc` → string `"abc"`
- `42`, `1.5` → int / float
- `&5` → internal ref to node 5
- `ext:url@v#n` → external ref to node `n` of `url`'s version `v`
- `?text` → gap holding `text`

### Following refs

Ctrl+Enter on an `&n` node selects the target in place. On an
`ext:url@v#n` node it resolves through the store and opens the pinned
version at that node.

## History column

Every edit records a version in the DAG shown at the editor's right edge.
Undo walks up; a new edit after undo creates a sibling branch rather than
truncating the future. Click any `#id` row to jump to that version. The
status bar shows the current version as `v#id`.
