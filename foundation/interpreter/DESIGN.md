# `foundation/interpreter/` — design

The interpretation runtime: how a document becomes a meaning under a
perspective, and how open meanings evaluate. Vocabulary is in
`GLOSSARY.md` §Interpretation — perspective, meaning, open/closed
meaning, referent, native. The seeded vocabulary that plugs into it
lives in [`../native`](../native/DESIGN.md).

## The fold (`Interpret.scala`)

`interpret(ref, perspective, cache)` folds a document bottom-up into
meanings: a leaf means itself; a node's meaning is the meaning of the
def its data ref resolves to, applied to the folded children.
`dereferenceExternal`/`dereferenceInternal` resolve refs — chasing
imports-section entries (`Import` nodes, and the plain
`ExternalNodeRef` leaves they still are until step 2's `Import` arm),
seeded `referents` checked before document nodes — into a `Referent`:
`Definition` (a `Type` decoded from a document — pending
`typePerspective.run`), `Native` (seeded bound code), or `Gap`. Gaps
produce gap-marked meanings, never throws — *Never broken* at the
tree level.

## Meanings (`Meaning.scala`)

`Meaning` is a `DetachedNode[NodeData]` — a term tree detached from
any document, so refs inside it are external. A definition's meaning
under a perspective is an *open meaning*: a tree carrying `use(i)`
slots that bind positionally to evaluated arguments at application.
`Type` is `shape` + `definition` (provenance + re-decode hook) +
`meanings` keyed by perspective ref. `NodeInterpreter` —
`(ref, children: List[Meaning]) → Meaning` — is the signature natives
implement.

## Evaluation (`Evaluate.scala`)

`evaluateMeaning` is the second fold — over detached term trees with
an argument environment. `use` binds positionally, `quote` returns
its child unevaluated — the evaluator's irreducible floor, both
intercepted by ref before dispatch. Any other ref-headed node
evaluates its children and dispatches through `applyDefMeaning`: the
def's open meaning under the perspective first, the natives map
second, `MissingPerspective` gap last — one lookup order, uniform for
decoded and seeded defs. Literals and gaps self-mean.

## Perspectives (`Eval.scala`, `TypePerspective.scala`)

A `Perspective[T]` is `id` (a foundation def ref — perspectives are
defs), `run(meaning): T`, and `compiled` (stub). `run` projects the
meaning into the carrier — it is delivery, never a second
interpreter. `eval`'s run is the identity — the closed meaning IS the
value; `type`'s run decodes the type-vocabulary tree into `Type` —
unimplemented, and the gateway to user-authored definitions.

## Identity and caching (`FoundationIds.scala`, `RuntimeCache.scala`)

`FoundationIds.scala` is the `opelan:foundation` address table:
ids are stored inside `ExternalNodeReference`s, so they are
permanent — append-only, never reordered or reused; machine-owned
defs 0-9, seeded vocabulary 10+. `RuntimeCache` wraps the `Store`
with per-document `RuntimeDocumentCache`s — `referents` (the seeded
defs included) and meanings memoized per (node, perspective).
`putWorking` registers a live, unversioned document under
`workingVersion` (-1) — replacing the entry wholesale is the
eviction until per-edit narrowing lands. `nativeSeeds` pre-populates
a document cache's referents by url — the step-1 shim that resolves
a dialect doc's construct anchors to natives without def decode.
