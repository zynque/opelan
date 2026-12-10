# CT-DESIGN.md — the core, categorically

The minimal core (`CORE-DESIGN.md`) restated in category-theoretic
terms, for readers who find them clarifying.

No prior category theory needed: each concept is introduced through
its programming counterpart — ADTs, generics, folds — then named.
The names earn their keep by making precise *why* the core has the
shape it does.

## One level of the tree: the signature functor

Start from a familiar idea — an algebraic data type. A language's
declarations say "a node of this type has these children". Now look at
just *one level* of a tree: a constructor tag plus some number of
child positions. Mark the positions as holes of type `X` —
placeholders for "whatever fills a child slot" — and each declaration
contributes a shape over `X`:

```
add   ->  X × X        -- two child positions
lit   ->  Leaf         -- none; a leaf
block ->  List(X)      -- any number of child positions
```

A whole language — a signature Σ of declarations — is a choice among
such shapes. Write "choice among" as `+`:

```
F(X) = X × X  +  Leaf  +  List(X)          -- for the signature above
```

`F` is the **signature functor**. "Functor" is the Category Theory name for
a type-level map that, given a type
`X`, produces a type `F(X)` — here, "one level of tree with `X`s in
the child slots" — and lifts any function `X -> Y` to `F(X) -> F(Y)`
by applying it in each slot (that's `.map`). It's called *polynomial*
because it's built only from products, sums, and lists — the same
three type shapes `CORE-DESIGN.md` describes.

## Full trees: the fixed point, a.k.a. the W-type

If `F(X)` is one level, plug it into itself: `F(F(X))` is two levels,
`F(F(F(X)))` three. A complete tree is the type `T` with `T ≅ F(T)` —
one level whose slots hold whole trees — which is exactly the
recursive type you would write by hand for an AST:

```
data Tree = MkTree (F(Tree))
```

Category theory calls this least fixed point `μF` ("mu-F"). Built by
wrapping levels starting from nothing, `μF` comes with a guarantee:
it is the **initial algebra** for `F`, meaning that for *any* way of
collapsing one level (next section) there is exactly one way to
extend it over a whole tree. For general signatures like ours, `μF`
is also called a **W-type** — the type of *well-founded* trees (no
infinite descent) over the signature.

A document's content is a term of `WΣ`. A node's data — literal or
type ref — is the constructor tag: which branch of `F` built it. And
a document is not one term but a term *store*: stable node ids let
subterms be shared, referenced, and edited by identity.

## Meanings are algebras; a definition is a map of open meanings

To consume a recursive ADT, programmers familiar with recursion will
handle each constructor *given the already-computed results of its
children*. A function of that shape — "one level whose child slots
hold finished values" — is an **F-algebra**:

```
A : F(V) -> V

-- e.g.  add(v₁, v₂) -> v₁ + v₂
--       lit(s)      -> s
```

`V` is called the **carrier** — what the fold computes into. Here is
the unifying move: *every named meaning is an algebra for the same
`F`, differing only in carrier.* A definition contributes an **open
meaning** to whichever algebras it participates in — a term tree with
`use` slots standing in for the child positions (a native binds the
same shape directly in host code) — so a definition is a shape plus a
partial map over an open set of **perspectives**:

```
| meaning   | carrier | the fold computes
|-----------|---------|-------------------------------
| eval      | Value   | what the node denotes
| edit ...  | Surface | projections you interact with
| print     | String  | text
| compile   | WΣ'     | a term in another signature
| typecheck | Type    | the node's extrinsic type
```

`compile` deserves a second look: a fold into another signature's
trees is a homomorphism between W-types — compilation is evaluation
whose carrier is a language. `typecheck` shows extrinsic typing was a
meaning all along. The boundary is equally clear: meanings are folds,
so anything not compositional over a node — find-usages, resolvers,
whole-store scans — is a *query*, not a meaning. (Clauses do see the
node itself, not just folded children — a surface's edits must
target its id.)

## Folds: the unique extension

Given an algebra, the unique way to extend it over a tree is to walk
bottom-up — recursively fold the children, then apply the clause.
That's the **catamorphism**, better known as a **fold**:

```
fold(A) : WΣ -> V
```

You may have written folds: `List.foldRight`, a `reduce` over an AST. What
initiality adds is that the fold is *the* canonical consumer of a
tree — **every compositional interpretation of a document is a
fold.** The workbench's dispatch is the fold applicator: ask a node
for a named meaning — `edit` by default — and fold.

Two meanings carry universal defaults, which is what makes them
total:

- `eval`'s default is the initial algebra itself — the clause
  "rebuild the constructor over the folded children". `eval` with no
  authored clauses is the *identity fold*, the tree carried to
  itself: quotation for free. (The machine currently reports a
  missing eval meaning as an interpretation gap instead — whether
  the identity fold becomes the eval default remains open.)
- `edit`'s default is a *generic* fold computed from the shape of `F`
  alone — rows for products, a choice widget for sums, a list widget
  for lists — which is why the default editor needs no authoring.

The memo table in `eval` marks where change propagation makes the
fold incremental.

## Sums are sorts, not nodes

A sum type like `Expr = Add | Mul | Lit` contributes no constructor
of its own — it's a **sort**: a name for the set of constructors
allowed to fill a position, the way an interface names the set of
classes that may fill a field. A slot typed `Expr` admits any node
whose constructor's declared result sort is `Expr`.

Membership is open-world: the variant claims the sort, so a new
dialect adds variants without editing the sort's declaration —
closer to a registry than a sealed trait. The dropdown surface asks
the inverse question: which constructors land in `Expr`?

## Derived definitions are algebras-as-data

A **native** definition binds its clauses to host code. A
derived definition is clauses encoded in the object language itself:
each clause is an open meaning — a term tree over Σ — *evaluated*
against the arguments it is applied to. So `eval` is the
interpretation that interprets the others:
a fold that produces folds, the way an interpreter written in its own
language turns source into behavior. The fold over instances runs on
algebras obtained by folding definitions — this staging is why `eval`
is privileged among meanings.

## Incrementality is tabulation

The catamorphism law — `fold(A) ∘ in = A ∘ F(fold(A))` — says the
fold's value at a node is a function of that node's level and
nothing else: same subterm, same value, wherever it sits. Initiality
forces *context-freedom*, and context-freedom is exactly what makes
caching sound — the memo table is a partial tabulation of `fold(A)`
itself, and the incremental engine's correctness claim is that the
diagram commutes: incremental fold after an edit equals the full
fold of the edited tree. The batch fold stays the oracle.

An edit splits the tree into a changed subterm and its context — a
*one-hole context*: the tree with a hole where the subterm was.
One-hole contexts of a recursive type are its **derivative** `∂F`
(Huet's zipper; the derivative of a regular type is its type of
one-hole contexts). The dirty cone is the zipper's spine: re-fold
the new subterm, then re-fold each level walking the spine to the
root — work proportional to change plus path, never to tree size.
Invalidation generally: dependency edges form a poset, and the dirty
set is the *upward closure* of the edited positions — ref edges (a
node's fold consults its definition's clause) are just more edges in
the same poset.

Two bonuses from the same toolbox:

- **Banana split** (Meijer et al.): two catamorphisms fuse —
  `fold(A) △ fold(B) = fold(A △ B)` — so several visible meanings
  can be tabulated in one traversal rather than one memo each.
- **Artifacts are tabulated values**: a `compile` result is a pure
  function of (term, algebra), so it is soundly content-addressable —
  "cached optimized transforms" is memoization persisting across
  sessions instead of within one.

The qualification: clauses see node ids and resolve refs, so the
real object is a fold over the term *store* with a recorded
read-set, not a pure `WΣ -> V`. The homomorphism states the
destination; the read-set tracking is what makes the engine reach
it. Priority tiers — `edit` per frame, `compile` in the background —
are scheduling over one tabulation engine: laziness restricts the
tabulation to what observation demands.

## Bootstrap is a self-encoding signature

Bootstrap completes when Σ can describe itself — a type language in
which declarations, shapes, and open meanings are all trees over Σ,
surfaced and evaluated by the same folds. A schema expressed in its
own data format. The natives are the algebra clauses that can't be
trees; everything else is a term.

The deferred features sit outside this picture deliberately: the
store, version pins, history, and sync are structure over the term
*store* — they change which trees exist, never what a tree means.

---

*Further reading for the curious:* the classic paper on folds and
their siblings over recursive data is Meijer, Fokkinga & Paterson,
*Functional Programming with Bananas, Lenses, Envelopes and Barbed
Wire* (1991); the whole field goes by the name **recursion schemes**.
