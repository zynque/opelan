# `foundation/native/` — design

The seeded foundational vocabulary: defs that resolve through the
ordinary `referents` mechanism but are pre-populated rather than
decoded — each a `Referent.Native` carrying a `Type` and a map of
perspective → `NodeInterpreter` bound-code implementations. Their
addresses come from the address table in
[`../interpreter/FoundationIds.scala`](../interpreter/DESIGN.md)
(vocabulary ids 10+; machine-owned 0-9).

- **`Arithmetic.scala`** — `int` and `add`/`sub`/`mul`/`div`/`neg`
  over `IntData` meanings. `intsDef(ref, f)` builds a whole seed in
  one line: the `Type` (binary product of ints), the
  `NodeInterpreter` extracting `IntData` payloads, and failures as
  `EvaluationError` gaps rather than throws.
- **`MetaConstructs.scala`** — the machine-owned meta-constructs
  (`any`, `use`, `quote`) registered as natives with *no*
  implementations: their eval behavior is built into the evaluator
  (intercepted before dispatch), so their refs resolve to defs with
  shapes, and reaching one through ordinary dispatch correctly
  produces `MissingPerspective`.
- **`Foundation.scala`** — the stub foundation document (its nodes
  are never read — seeded referents short-circuit resolution) and
  `seededRuntimeCache`: a `RuntimeCache` with the whole vocabulary
  registered.

New native categories (floats, strings, the type vocabulary, UI
elements) add a file each and merge their referents into
`nativeReferents`.
