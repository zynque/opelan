# AGENTS.md

## Code style

- **Simplicity**: Keep it simple. Look for the right abstractions to avoid a proliferation of special cases.
- **Self Explanatory**: Code should be self-explanatory. If a function or variable name is not clear, consider renaming it. Extract additional functions for clarity. Comments should be used sparingly and explain why, not what.
- **Small files**: aim for ~100 lines maximum per file. If a file grows past
  that, split it by responsibility rather than letting it sprawl.
- **Small packages**: aim for ~10 files maximum per package. If a folder
  grows past that, consider splitting it into smaller sub-packages by
  responsibility.
- **Encapsulation**: each file should own one concern. Prefer small values,
  functions, or classes with a focused responsibility over large classes that
  do everything.
- **Composition over inheritance**: Reuse behavior by holding and delegating to a value
  or by passing functions/components as parameters — not by
  mixing in traits that carry real logic or state, self-types reaching into
  the host's internals, or subclassing concrete classes.
- **Pure logic separated from effects**: keep document/tree operations pure
  (`foundation/`) and DOM/event code thin (`ui/`). Pure helpers that tests can
  exercise live on companion objects (e.g. `DocumentEditor.parseNodeData`).
- **Streaming, reactive, incremental by default**: when choosing an
  approach, prefer processing data as it arrives over collecting it into a
  batch first, pushing changes to dependents over polling or recomputing on
  demand, and updating only what a change touches over rebuilding from
  scratch, keeping the identity of whatever didn't change. Template: the
  incremental packrat parser (`foundation/grammar`: `Memo`, `ParseSession`)
  with its id-preserving reconcile. A full recompute is fine as the oracle a
  test checks the incremental path against, or as a stated first stage with
  the incremental form named as the target. Rationale: `PRINCIPLES.md`.
- **Scala 3 top-level definitions**: stateless helpers that aren't tied to a
  type live at package top level — don't wrap them in an `object` just to
  hold functions (Scala 2 style). Keep `object` only for companions of a
  type, singleton implementations (`extends Component`, `Language`),
  deliberate import namespaces (`Detached`, `Dsl`), and JS interop facades.
- **Immutability by default**: prefer `val`s, `case class`es, and immutable
  collections. Reserve `var`/`mutable` for the effect boundary — DOM nodes,
  live `Instance`s, the `Runtime` queue — or for local accumulators that
  don't escape their function (e.g. `Vector.newBuilder`).
- **Names: spell words out; shorten only as scope narrows**: top-level
  definitions — types, enum cases, case-class fields, top-level functions
  and values — use full words, not abbreviations (`Literal`, not `Lit`;
  `Token`, not `GTok`; `arguments`, not `args`), and the plain
  domain word over implementation jargon (`Placeholder`, not `Slot`).
  The narrower the scope, the shorter a name
  may be: a lambda parameter or a loop variable in a few-line block can
  be `p` for a point or `t` for a token when context makes it obvious.
  Function parameters and local values in longer bodies sit in between —
  prefer the word. Established domain terms (`url`, `id`) are fine.
- **For Comprehensions**: Prefer for-comprehensions over direct calls to `flatMap` and `map` for readability.
- **Short Lines**: Avoid one-liners with multiple steps like `a.map().flatmap().filter()` etc. Instead introduce intermediate variables for better readability and/or use for comprehensions.

## Build & test

- Scala CLI is at `C:\Users\Jeremy\AppData\Local\Coursier\data\bin\scala-cli.bat`
  (not on the default bash PATH).
- Test: `test.bat` or:
  `scala-cli.bat test --server=false --power Main.scala project.scala foundation examples ui data collaboration test`
  (the source list must match test.bat — omitting `examples` breaks
  `opelan.examples` imports under `ui/`).
  The scripts set `TEMP`/`TMPDIR` to `./.tmp` first — the Scala.js test
  runner writes the linked main.js there, and the doc-sync suite needs Node
  to resolve `node_modules` (`@automerge/automerge`) from it. Without the
  redirect the tests fail with `ERR_MODULE_NOT_FOUND`.
- Browser bundle: `build.bat`, which packages Scala.js output to `app.js`
  and runs webpack to produce `bundle.js`. Packaging to an existing `app.js`
  requires `--force` (build.bat deletes it first).

## Git

- The user reviews and commits changes manually — do not commit or push.

## Notes

- Public lineage references: prototypes live at
  `https://github.com/zynque/olw-p1` … `olw-p4`.
