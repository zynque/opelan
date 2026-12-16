package opelan.foundation.langdef.syntax

import opelan.foundation.document._
import opelan.foundation.grammar._
import opelan.foundation.langdef._
import opelan.foundation.means.compile.LexicalTerm
import opelan.foundation.means.lexicalRefs

// A named leaf production a `where` term binds to — which token
// kinds it accepts and how their text becomes leaf node data, as
// an ordered list of alternatives (first applies). This is the
// Tok pairing of the old operand atom, named so rules can name
// it: `n means n where n: number` makes number tokens operands,
// and `pick n ... where n: whole number` narrows a sequence
// placeholder to the production's tokens. Foundation builtins in
// Impls, beside the lexicons — a small fixed set. Which leaves
// stand alone as operands is authored by operand rules, not
// derived here; user-defined leaf productions are deferred past
// the means series (PLAN, *Authored leaf productions*).
case class LeafDef(productions: List[(String, LeafKind)])

// One leaf production as a token-level parser — its alternatives
// tried in order, each token mapped through its LeafKind.
def leafParser(theLeaf: LeafDef): Parser =
  choice(theLeaf.productions.map { case (kind, leaf) =>
    token(kind)(t => leafData(leaf, t))
  }*)

// Whether a bound tree satisfies a leaf production — the `where`
// enforcement on bound operands: `number` accepts IntData and
// FloatData, `ref` an internal apply-ref, and so on. A bound gap
// violates every production but `gap` itself.
def leafAccepts(theLeaf: LeafDef): NodeData => Boolean =
  data => theLeaf.productions.exists { case (_, leaf) =>
    dataMatches(leaf, data) }

private def dataMatches(leaf: LeafKind, data: NodeData): Boolean =
  (leaf, data) match {
    case (LeafKind.IntLit, NodeData.IntData(_))           => true
    case (LeafKind.FloatLit, NodeData.FloatData(_))       => true
    case (_: LeafKind.RefLit,
          NodeData.Ref(_, NodeData.RefTarget.Internal(_))) => true
    case (LeafKind.GapLeaf, _: NodeData.GapData)         => true
    case (LeafKind.Text, NodeData.StringData(_))          => true
    case _                                                => false
  }

// Every leaf an Impls names as a LexicalTerm, plus the foundation's
// standard `where` terms — the `where` table compileRules binds
// constraint terms through, keyed by the terms' anchored refs
// (means/LexicalRefs): a constraint's `erl` is the lookup. Operand
// status is not a leaf property:
// a lone-placeholder rule bound to the production (`n means n where
// n: number`) is what makes tokens operands, unless the term flags
// itself an operand as the foundation's `gap` does. An Impls leaf
// naming a standard term overrides it.
def lexicalTerms(impls: Impls): Map[ExternalNodeReference, LexicalTerm] =
  standardTerms ++
    impls.productions.map { case (name, t) => lexicalRef(name) -> t } ++
    impls.leaves.map { case (name, theLeaf) =>
      lexicalRef(name) -> LexicalTerm(
        Some(leafParser(theLeaf)), leafAccepts(theLeaf)) }

// An impls term name's anchored identity — every impls-declared leaf
// or production must be a registered builtin (lexicalTermNames)
// until authored leaf productions land (PLAN, *Authored leaf
// productions*).
private def lexicalRef(name: String): ExternalNodeReference =
  lexicalRefs.getOrElse(name,
    throw new IllegalArgumentException(
      s"impls names an unanchored lexical term: '$name'"))

// The workbench's gap leaf: the `gap` token reads as a gap.
private val gapLeaf = LeafDef(List("gap" -> LeafKind.GapLeaf))

// The standard leaf vocabulary — the productions a dialect's `where`
// terms name (`where n: number`, `where r: ref`), tokenized by
// standardLexicon (StandardLexicon.scala). `number` accepts float
// then int — alternatives try in order; `whole number`/`int`/`float`/
// `literal` are narrowing names (`where a, b: int`); `ref` binds the
// foundation's `ref:N` leaf — an internal apply-ref.s text form.
private val numberLeaf = LeafDef(List(
  "float" -> LeafKind.FloatLit, "int" -> LeafKind.IntLit))
private val intLeaf   = LeafDef(List("int"   -> LeafKind.IntLit))
private val floatLeaf = LeafDef(List("float" -> LeafKind.FloatLit))
private val refLeaf   = LeafDef(List("ref"   -> LeafKind.RefLit("ref:")))

private def leafTerm(theLeaf: LeafDef): LexicalTerm =
  LexicalTerm(Some(leafParser(theLeaf)), leafAccepts(theLeaf))

// The `where` terms every language gets, foundation-provided. `gap` is
// the builtin operand: the workbench's gap token stands alone as a
// gap operand in every language with no authored rule (gaps are
// foundation machinery, not language content — a language may opt out
// later, for now none can). `value` is a check-only constraint on a
// bound tree that reads no token of its own: "a real value of the
// language" — a bound cell ref (an internal ref) or provenance ref
// (SourceRef) is a workbench leaf, not a value; a bound gap
// satisfies provisionally — its value is unknown, not wrong (Never
// Broken).
val standardTerms: Map[ExternalNodeReference, LexicalTerm] =
  Map(
    lexicalRefs("gap") -> LexicalTerm(
      Some(leafParser(gapLeaf)), leafAccepts(gapLeaf), operand = true),
    lexicalRefs("value") -> LexicalTerm(None, {
      case NodeData.Ref(_, NodeData.RefTarget.Internal(_)) |
           _: NodeData.SourceRef => false
      case _                                                  => true
    }),
    lexicalRefs("number")       -> leafTerm(numberLeaf),
    lexicalRefs("whole number") -> leafTerm(intLeaf),
    lexicalRefs("int")          -> leafTerm(intLeaf),
    lexicalRefs("float")        -> leafTerm(floatLeaf),
    lexicalRefs("literal")      -> leafTerm(numberLeaf),
    lexicalRefs("ref")          -> leafTerm(refLeaf))

// How a token's text becomes leaf node data — the mapping a leaf
// production's alternatives use.
private[langdef] def leafData(leaf: LeafKind, t: Token): NodeData =
  leaf match {
    case LeafKind.IntLit =>
      t.text.toIntOption.map(NodeData.IntData(_))
        .getOrElse(NodeData.GapData(t.text))
    case LeafKind.FloatLit =>
      t.text.toDoubleOption.map(NodeData.FloatData(_))
        .getOrElse(NodeData.GapData(t.text))
    case LeafKind.RefLit(prefix) =>
      t.text.drop(prefix.length).toIntOption
        .map(NodeData.applyRef(_))
        .getOrElse(NodeData.GapData(t.text))
    case LeafKind.GapLeaf => NodeData.GapData(t.text)
    case LeafKind.Text     => NodeData.StringData(t.text)
  }
