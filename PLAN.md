# Plan

What doesn't yet work and what comes next.

**Current Focus:** Bootstrap — the platform defined in documents with
minimal Scala: the examples reduce to dialect documents over
foundational constructs, ordered structure-before-notation
(`CORE-DESIGN.md`) so the definition language self-describes in the
platform. The mechanism is the interpretation runtime —
`foundation/interpreter` (document fold + open-meaning evaluation
under named perspectives) plus `foundation/native` (the seeded
vocabulary) — which is replacing the `means` engine path.

## Known gaps

- **Demo rough edges:** History does not show updates when the sheet document is updated to pull in the updates to the sheets & expression dialect.
- **Sync:** Remote text doesn't parse incrementally. Display of remote changes in local history is unclear. Undo stacks are session-local and lost on resume. Edits
  made before first sync contact resolve last-writer-wins rather than
  merging. Edit bursts aren't coalesced. Unsynced session history isn't
  persisted.
- **References:** References pinned to old
  versions open read-write, and saving appends a new head rather than
  branching. Cross-document paste doesn't externalize and re-import refs.
- **Old stores aren't migrated.** For now we make no attempt to migrate old stored documents. Anything intended to be persisted should be saved within the Scala code itself.
- **Vocabularies are descriptive only:** Node terms aren't checked, and the
  gap/typing machinery isn't folded into the document model.
- **`means` engine is deprecated:** the interpretation runtime replaces it;
  pieces may be deleted or broken mid-flight — no adapters and no
  stored-document migrations at this stage.
- **No network transport or presence:** Sync is tab-to-tab only.

## Open design questions

1. *Two-layer history* (`collaboration/DESIGN.md`). By giving the history document its own history, we can have a more granular control over the history compaction and merging without data loss.
2. *Bootstrap.* The example dialects and definitions therein work, but pieces still point to hardcoded scala code. The dialect definition language itself should eventually become authored in the platform.
3. *Immediately typed.* Real typechecking per keystroke over gappy trees
   (Hazelnut-style edit semantics), beyond parse-level gaps.
4. *Semantic diff/merge.* Node-id-stable documents enable meaning-aware
   diffs.
5. *Polysyntactic parity.* Richer projections (tables, diagrams as editors,
   per-user notation) remain open.
6. *Migration classes.* Per *Evolvable*, a language change should derive
   migrations for its artifacts, applied automatically by default. But
   mechanical changes (renames, reorders, added fields with defaults) are
   categorically safer than semantic ones, and the generator knows which
   it produced. How migrations are classified, and whether semantic ones
   auto-apply with notification or wait for opt-in review, is open.
   Heals are one candidate safe class: extension is additive and stored
   content is never reparsed, so a new rule only turns unknowns into
   content. Whether that makes heals safe to apply without review, while
   changed rules always arrive as change proposals, is part of the
   question.
7. *Language composition & interop.* The fragmentation answer
   (`ADOPTION.md`) needs mechanisms that don't exist yet. The intent is
   settled (`DESIGN.md`, *Towers*). Open: resolving input-surface
   ambiguity between imported languages (inline prompt or stored
   preference), a canonical base vocabulary of shared language
   fragments, and a shared value model so one dialect's artifacts mean
   something to another.
8. *Tree-native sync* (`collaboration/DESIGN.md`). Syncing `Serial` text is
   scaffolding; line-level merges renumber duplicate ids and can
   retarget refs. The destination is a tree-native CRDT.
9. *`means` notation* (`foundation/means/DESIGN.md`): evolving toward
   per-interpretation clause introductions (`evaluates to` / `prints
   as` / `shows as` — `CORE-DESIGN.md`, *Meanings*). Open: the
   plain-text placeholder convention, how parse-time and
   evaluation-time meanings are marked, and whether alternative
   notations live in one language document or in layered notation
   documents.

## Next steps

Ordering: **structure before notation** (`CORE-DESIGN.md`). A
definition's stored form is a *shape* plus a *meanings* map —
clauses named by interpretation; two meanings carry universal
default clauses (`eval` rebuilds the node itself, `edit` is
shape-derived), so a definition that declares only a shape already
evaluates and edits. The shape-derived `edit` clause is the
bootstrap editor: the fixpoint, the definition language authored in
the platform, closes before the text surface needs to. Notation is
then a projection over the core, and the platform services layer on
either side of it.

### The interpretation path

Ordered steps realizing Phase A items 1–3 through the interpreter
(`foundation/interpreter` + `foundation/native`) — each ends in
something visible. Everything here is prototype and disposable:
machinery is replaced outright, old pieces may break temporarily,
and nothing migrates.

1. **Dual-run the expression pane.** Seed the expr lang doc's def
   nodeIds as `Referent.Native` in its document cache — a shim
   letting `+`/`*` resolve to the arithmetic natives without def
   decode — then run `interpret(ref, evalPerspective, cache)`
   beside `evalTerm` and show both results. Requires the
   `RuntimeCache` working-doc lifecycle (live unversioned docs).
   *Visible:* the app evaluates through the new machine, with the
   old engine as the comparison oracle.
2. **`typePerspective.run` — real def decode.** Decode a def node's
   folded meaning tree into `Type`: the type vocabulary
   (`product`/`sum`/`list`/`element`) seeded as natives in
   `foundation/native`, and meaning clauses decoded into open
   meanings (placeholders → `use` slots). The expr lang doc's defs
   then resolve for real; the step-1 shim dissolves. Also pulls in
   `NodeData.Import` arms for `internalizeRefs`/
   `extractExternalized`. *Visible:* a user-authored definition
   computes. *Deleted:* `foundation/means/engine` — the evaluator
   (`Semantics`/`evalNode`) and its dual-run oracle are gone;
   evaluation is now interpretation end to end (expr docs and sheet
   cells alike). The surviving machinery landed where it belongs:
   rule→grammar compilation in `means/compile/`, derived printing in
   `means/print/` (until a `print` perspective replaces it),
   meaning-desugaring at `means/` root, and the means-era arithmetic
   address table in `foundation/native/Arithmetic.scala`.
3. **Shape-derived universal editor.** `Shape → editor view`, a
   pure function over `Type` (no interpreter dependency): Product
   as labeled fields, Sum as a variant chooser plus the chosen
   variant's editor, ListOf as add/remove/move rows, leaves as
   literal inputs, unfilled slots rendered as structural gaps.
   Becomes every definition's default `edit` meaning — pointed at
   the def vocabulary it is the definition-authoring editor.
   *Visible:* a live structured editor for any declared type.
   *Landed:* the `editor` surface is in the view dropdown for every
   document (`DocView.Universal`): `foundation/langdef/ShapeEditView`
   resolves each node's head to its Type through the runtime cache
   and lays out by shape — Product as labeled field rows, Sum as a
   variant chooser, ListOf as add/remove/move rows, leaves as
   literal inputs, unfilled slots as gaps with insert affordances.
   Edits ride universal channels: `input` commits fall back to the
   structural leaf parser when no input grammar exists, and
   `shape:`-prefixed structural commands (`ShapeEditAction`) run
   before any language handler. Sum/ListOf arms are written but
   dormant — the def decode only produces Product today.
4. **View perspective + UI vocabulary.** A `view` perspective whose
   carrier is `ViewTree`, plus `foundation/native` defs (`text`,
   `row`, `column`, `button`, …) whose view-natives emit view
   nodes; a definition's view-meaning composes them — `counter`'s
   is `row(button("-"), text(use(0)), button("+"))`. This is also
   the override layer over the shape-derived editor.
   *Visible:* a UI assembled by a definition.
5. **Lambda calculus.** An `lc` dialect doc (`lam`/`app`/`var`)
   whose eval clauses implement substitution or environment-passing
   — pulls the deferred machine items as needed: lazy argument env,
   `if`/`eq`/`bool` natives, term-evaluation cycle guard, a closure
   representation. *Visible:* `(λx. x+1) 41 → 42` — a real language
   authored in the platform.
6. **Deprecation sweep.** Close out whatever `foundation/means`
   remains (text-side machinery, dead `Rule`/`Pattern` paths),
   dead example harnesses; update glossary terms accordingly.
7. **Design-doc consistency pass** *(independent — anytime).*
   Sweep `CORE-DESIGN.md`, `DESIGN.md`, `ARCHITECTURE.md`, and the
   `foundation/**` DESIGNs for terminology predating the
   interpreter — align to `GLOSSARY.md` §Interpretation
   (perspective, meaning, open/closed meaning, referent, native);
   mark `foundation/means/*` docs deprecated; add `DESIGN.md`s for
   `foundation/interpreter` and `foundation/native`.

### Phase A — the structural core

Items 1–3 below are being realized through the interpretation path
above (the interpreter machinery rather than the `means` engine);
the prose is the fuller target description. Phase B's clause
introductions stay — they author the meanings the interpreter
dispatches.

1. **Signatures on definitions.** A definition's stored form becomes
   its shape — product (a fixed tuple of typed slots), sum (a
   named choice of variants, membership declared on the variant), or
   list (children of one type); a slot's type is itself a def ref
   (`CORE-DESIGN.md`, *Type shapes*). `a + b` stops being the stored
   form — it becomes a notation over a product signature. This
   absorbs *Types in Definitions*: `where` today constrains which
   tokens a placeholder accepts; a slot type says what may fill it,
   and expression-of-type vs leaf-token is the shape itself.
   Checking is matching — typing rides the tree-pattern engine
   rather than a separate registry.
2. **Structural editing.** The bootstrap editor: shape-derived, no
   authoring required — product slots as labeled rows, a sum slot as
   a variant dropdown plus the chosen variant's editor, a list as
   add/remove/move rows, unfilled slots rendered as unfilled-slot
   placeholders (the structural form of gap; *Never broken*
   simplifies to slot-filling). Under it, the op algebra —
   edit-leaf-data, insert-sibling, split, wrap/unwrap selection —
   mapping onto the existing document ops (`insertNode`,
   `updateNodeData`, `updateNodeChildIds`), and a structural cursor
   (node path + slot + character offset): `TextProvenance`'s
   char→node-chain mapping made primary and maintained continuously.
   `ui/editor`'s outliner is the floor beneath the shape-derived
   default — dispatch alone, no shape metadata required.
3. **The meanings map.** The definition doc format grows `meanings`:
   clauses named by interpretation — `eval`, `edit`, `print`, an open
   set — each `(node, children) → I` over its carrier
   (`CORE-DESIGN.md`, *Meanings*). The workbench's one dispatch asks
   a node for a named meaning, `edit` by default. `eval` stays
   privileged as the staging point: a derived clause is a term made
   into a function *by* `eval`. The two universal defaults hold
   everywhere — a definition declaring only a shape still evaluates
   to itself and edits by shape; per-type `edit` clauses refine the
   default through the chain (authored, pattern-derived,
   shape-derived, outliner) and are never required.
4. **Self-description — the fixpoint.** The definition language's own
   definition authored *in the platform* through derived `edit`
   clauses — no `lang:` text syntax needed to close the loop. `builtin`
   input-parser names (`impls.inputParsers` — `text`, `sheet-cell`)
   become anchored foundation terms or `Language`-ref inputs here.
   Cycle prevention rides along: the editor offers definitions below
   the current one in the DAG, though manual structural edits can
   still form a cycle to detect. The Scala that remains at the
   fixpoint is substrate only: document and store ops, the dispatch
   loop, the view runtime, the edit ops, the seed vocabulary — and
   the grammar engine as generic machinery serving the surface
   below.

### Phase B — notation as projection

5. **Notation declarations.** `means` evolves into per-interpretation
   clause introductions — one rule contributes clauses to named
   meanings over a signature:

   ```
   a + b
     evaluates to add(a, b)
     prints as a + b
     shows as row(<a>, "+", <b>)
   ```

   — the pattern is derived, not stored; an ambiguous declaration
   produces a deferred-choice gap (the projection renders candidates
   as a dropdown) rather than silently first-wins. Around it:
   - *Adjustable verbosity* — terse/verbose toggle switching
     `means`/`evaluates to` to `=>` and hiding `where` behind a
     marker — a display detail of one content.
   - *Patterns as editors* — the pattern language expands to visual
     affordances (dropdowns, widgets, per-element view toggles,
     alternate presentations a document can switch between) as a
     refinement over the shape-derived `edit` clause, never a
     requirement.
   - *Asserted examples* — a dialect doc's examples carry their
     expected result under a named meaning (`evaluates to 7`), folded
     and checked; `summary` is the placeholder until this lands.
6. **Text input as structural operations** — MPS/Hazel-style hybrid
   editing: keystrokes interpreted against the current tree emit
   node ops directly, so identities are retained by construction
   instead of reconstructed afterward by `commitContent`'s matching:
   a keystroke interpreter ((key, cursor, tree) → op — leaf edits
   direct, operator characters propose a restructure the parser
   validates, uninterpretable input lands in a gap until `GapRetry`
   resolves it, preserving the text-editor feel) and a continuation
   oracle — which pieces may follow at a position inside a rule
   application — over the combinator objects (`Combinators`,
   `Operators`, `LexicalRules`), which are introspectable data rather
   than opaque functions. The parser demotes from the commit path to
   oracle plus fallback: `Reconcile`/`TextProvenance` serve ambiguous
   input (paste, bulk edits) and `ParseSession`'s memo remains for
   that path and for `changeRules` re-deriving stored text on
   language evolution. Intersects *Immediately typed* (open question
   3): per-keystroke structure is the substrate Hazelnut-style edit
   semantics would build on.
7. **The text surface completes — the examples shed their code.** The
   `means` series made expression syntax and printing data — the
   expression example is now its dialect text alone — but markdown
   still hand-writes its document-level surface: `MarkdownParse`
   (the `blocks`/`runs`/`plain` productions,
   `flatRuns`, `withinLine`, `spaceLeaf`, `strayLeaf`, `inlineSkip`),
   `MarkdownPrint` (`markdownLines`), and `MarkdownMarks`
   (`markdownLineMarks`). The target:
   an example is its dialect document's data (rules, lexicon,
   vocabulary), the `Impls` wiring, and its named meanings — nothing
   that reads or writes text by hand. In order:

   - *Authored productions.* `where` terms today bind builtin leaves
     or code-side `Impls.productions` (the seam added for markdown —
     a production is just a `LexicalTerm`). Give the def document a
     production form — repetition (`many`/`some`), sequencing,
     choice, a line-scope marker (`withinLine`'s job), strict vs
     recovering emphasis, a verbatim/stray fallthrough — compiled to
     `LexicalTerm`s, so `blocks`/`runs`/`plain` live in `lang:
     markdown`'s text, not `markdownImpls`. Whitespace semantics come
     with it: `inlineSkip`/`spaceLeaf` exist because `scanAt` skips
     whitespace globally — a production needs a `raw` token mode that
     keeps intra-line spaces as content. Meta construct, encode/
     decode, `lexicalTerms` reading from the decoded def, and
     `Impls.productions` reduced to a bootstrap fallback.
   - *Production-aware derived printing.* `printWith` already walks
     rules backwards inside a line; extend it over the declared
     productions — `list`/`some`/`many` nodes emit children
     one-per-line, `runs` splices, block-per-line layout — and
     `markdownLines` retires.
   - *Derived edit-surface marks.* `markdownLineMarks` → a
     `marksWith` that classifies each line by the production that
     applied and each span by the rule that matched, mapping
     construct → class by convention (`.cm-<construct>`) or by
     settings the pattern language declares (*Patterns as Editors*,
     item 5). An unmatched marker paints
     nothing because no rule claimed it — the marks *are* the parse.
   - *Lexicons, partly.* Landed for literals:
     `LiteralLexicon.withLiterals` composes the patterns' literal
     displays over the authored lexicon — longest-first, reserved
     over the leaves, infix literals carrying gap-start — so a rule
     line is all a literal needs (`a // b` tokenizes as soon as its
     definition exists). Remaining: run-leaf stop sets are still
     hand-authored (`text` stopping at `*`, `unrecognized`'s
     exclusion — a glued `x&&b` still reads one token), and the
     impls-authored token productions (`text`, `plain`) stay in
     `Impls.leaves` until this item's authored leaf
     productions land or become `leaf` declarations beside the rules —
     `number`/`ref`/… already moved to the shared `standard`
     vocabulary. `SyntaxDef.lexicon`'s lookup — `lexiconFor`,
     impls-first then the standard lexicons — retires when lexicon
     content is authored this way too.
   - *Lexicon closed over at construction.* Today a parser and its
     lexicon travel as a `Grammar` pair — sessions and syntaxes can't
     mix them up — but every token boundary still resolves the lexicon
     out of the parse input. The end state is a parser that takes only
     a string and a memo table: `token`, `anyToken`, `unrecognized`,
     literal matching, `leafParser`, and the other scanning helpers
     receive the lexicon when the grammar is built, not on every call
     (`ParseInput` shrinks to `(text, memo)`). `ruleGrammar`,
     `meaningText`, `compileRules`, markdown's productions, and
     `DefLanguage.syntax` each bind their effective lexicon once at
     construction. Do this together with leaf productions: leaf
     declarations become data at the same time, so the
     combinator/lexicon boundary only churns once.
   - *Authored leaf productions.* User-defined leaf kinds —
     dates, currency literals, unit suffixes — as document rules
     (`n means number(n) where n: digits`).
   - *Sheet's commit surface* (`commitLink`/`linkCellRefs`,
     positional `C4` → `InternalNodeRef`) stays an `Impls`
     interpretation — it rewrites committed structure, it isn't
     syntax — and moves under *Sheet on rules* (item 5) when that
     lands.

   End state: expression's half landed — `examples/expr/` is the
   dialect document alone. `examples/markdown/` is
   `MarkdownDoc` (the dialect data), `MarkdownDef`,
   `MarkdownLanguage`, `MarkdownView` — `MarkdownParse`/
   `MarkdownPrint`/`MarkdownMarks` retired to foundation generics —
   and then the same single-file end state.

### Phase C — platform services

8. **Pins, pending updates, change proposals, auto-update**
   (`foundation/document/store/DESIGN.md`, *Version pins select behavior*).
   The demo's healing moment (`DEMO.md`, step 7) needs the first three
   steps, in order:

   - *Structured gaps.* A gap keeps the parts that did parse as real
     children (`ref a`, then the unparsed `/` as text, then `ref b`),
     so references inside a gap are structural before it heals rather
     than `ref:N` text. The seed's `total / people` cell is the first
     user.
   - *Committed healing.* Accepting a pending update bumps the version pins
     and, in the same edit, reparses the gaps whose failed parse
     consulted a changed rule (`GapRetry`) under the newly pinned
     grammar version, committing each one that now reads with `commitContent`.
     Constructs the healed AST uses for the first time (`div`) get an
     imports entry through `internalizeRefs`, pinned at the same
     version as the language's other entries, so one document never
     mixes versions of a language. `healGaps` remains as the preview.
     An ambiguous heal (two imported rules read the gap) stores a
     deferred-choice gap rather than taking the first.
   - *Change proposals.* A pending update is presented as a proposal:
     the document as it would be after accepting (bumped version pins plus
     heals), shown with what would change, and recorded as a version
     only on accept. First stage: a live derivation recomputed as head
     moves, so a proposal never goes stale and needs no merge, with a
     simple before/after rendering of the changed nodes. Later stages:
     stored proposal branches in the `Store` (today it is linear per
     url), an author field on versions so a proposal names its actor
     (`auto-update`, `llm`; see item 9), and semantic diffs. Policy
     becomes per document: manual, propose, or auto-update (accept
     without review).

   Still open:

   - *Remote heads.* The Update scan and the cascade run against this
     tab's store, which changes only on local saves and boot hydration
     — a save in another tab never enters it (sync streams the open
     document's text, not store versions), so a cross-tab dependency
     bump doesn't even *surface* as pending until reload. Two tabs can
     also publish divergent v1s of the same url — version ids are
     computed per tab. This is really the store-convergence half of
     item 9: once a remote head is observable, the cascade should run
     against it.
   - *Content migration.* Beyond heals, accepting never rewrites
     committed structure: a cell parsed under expression v0 keeps its
     v0 shape and meaning forever. Deriving content migrations for
     dependents when a definition *changes* rather than grows (the
     *Evolvable* question, open question 6) is the deep half of this
     item; such migrations would arrive as change proposals.
   - *Broken-import repair.* `broken: N` reports refs whose node is
     gone at head; there is no gesture to repoint one to a surviving
     node, swap the import, or convert it to a gap.
   - *Accept granularity.* Update bumps every pending ref at once —
     per-ref acceptance (bump the language, hold that import) isn't
     offered. With proposals, the question extends to accepting some
     heals and not others.
   - *Head fallback.* `pinnedOrHead` resolves at head when the pinned
     version isn't stored — unreachable while the store is
     append-only, but it becomes a silent semantic change if
     compaction ever prunes versions.
   - *Scan cost.* pending/broken detection walks all reachable refs on
     every render — fine at demo size, wants caching keyed on doc and
     store identity.
9. **History and sync.** A network transport (signaling) and presence
   (cursors, selections, eventually keystroke-level preview, as
   ephemeral broadcast state off the change graph); actor attribution
   on curated versions, with background changes (auto-update accepts,
   LLM edits) authored by non-user actors arriving through the merge
   path — and LLM edits possibly as change proposals (item 8)
   (`collaboration/DESIGN.md`, *Attribution*); debounce-coalesced edit bursts,
   including per-turn coalescing for streamed collaborator edits;
   undo stacks rebuilt on resume; branch interception for
   text-surface edits; branch merge-back; durable history beyond a tab's
   lifetime (the op log already persists in `automerge_docs`) and for
   unsynced documents; curated checkpoints; the synced meta-log for
   pruning and compaction; then a tree-native CRDT — which would also
   retire the whole-text reparse remote changes go through today
   (sync carries the `Serial` outline, parsed by the outline format;
   making that incremental is scaffolding the CRDT likely supersedes).
10. **Further roadmap:**
   - A visual vocabulary editor and interactive diagram editing as document
     views.
   - In-workbench help: `USAGE.md` is an interim measure; per *self
     documenting*, help belongs in the workbench as documents. F1 on a
     construct opens its help page (what it is, an example), linked by
     ref from its node term, and from there on to the implementation
     (language def, grammar, builtin) through the go-to-definition
     machinery.
   - A fuller `eval` meaning beyond the expression dialect's clause —
     and new named meanings (`compile`, `typecheck`, `simulate`) as
     the open interpretation set grows.
