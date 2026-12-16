package opelan.foundation.means

import opelan.foundation.document.{ExternalNodeReference, NodeData}
import opelan.foundation.grammar.ParseTree

// The model behind `pattern means meaning` language definitions
// (DESIGN.md):
//
//   a + b  means  add(a, b)  where a, b: number
//
// A pattern is a sequence of literal and placeholder pieces. `glued`
// records that no whitespace preceded the piece in the source, so
// `-a` and `ref:c,r` print back as written; it never affects identity
// (see Pattern.key).
enum Piece {
  def glued: Boolean
  case Literal(text: String, glued: Boolean = false)
  // `reference` is the placeholder's document identity — the
  // pattern-piece node's ref once the rule is read from a document
  // (the same ref `linkRuleUses` writes into `use`/`source` operands).
  // It serves linking and diffing, not binding: an operand's bound
  // slot is positional (Meaning.binding).
  case Placeholder(name: String, glued: Boolean = false,
      reference: Option[ExternalNodeReference] = None)
}

case class Pattern(pieces: List[Piece]) {
  // Identity modulo spacing — how the binding list names a rule.
  def key: List[String] = pieces.map {
    case Piece.Literal(text, _)        => s"'$text"
    case Piece.Placeholder(name, _, _) => name
  }

  def placeholders: List[String] =
    placeholderPieces.map(_.name)

  // The pattern's placeholder pieces in order — a construct
  // declaration's parameter list. A placeholder's slot is its
  // position here: `use`/`source` operands bind by it (Bindings.scala),
  // not by name or document ref.
  def placeholderPieces: List[Piece.Placeholder] =
    pieces.collect { case p: Piece.Placeholder => p }

  // A construct-application pattern — `square(a, b)`, `a * b`, `-n` —
  // the token-spine display of a tree pattern matching that
  // construct: it declares the construct under its literal name and
  // binds its children to the placeholders positionally. `ref:c,r` is
  // not one (`ref:` isn't followed by `(`); `(a)` is punctuation, not
  // a named construct.
  def constructForm: Option[(String, List[String])] = pieces match {
    case Piece.Literal(name, _) :: Piece.Literal("(", _) :: rest =>
      formArgs(rest).map(name -> _)
    // `a * b` — a binary operator construct named by its literal.
    case List(
        Piece.Placeholder(l, _, _),
        Piece.Literal(name, _),
        Piece.Placeholder(r, _, _)) => Some((name, List(l, r)))
    // `+n` — a unary operator construct (prefix or postfix).
    case List(Piece.Literal(name, _), Piece.Placeholder(arg, _, _)) =>
      Some((name, List(arg)))
    case List(Piece.Placeholder(arg, _, _), Piece.Literal(name, _)) =>
      Some((name, List(arg)))
    case _ => None
  }

  private def formArgs(rest: List[Piece]): Option[List[String]] =
    rest match {
      case Piece.Literal(")", _) :: Nil => Some(Nil)
      case Piece.Placeholder(name, _, _) :: Piece.Literal(")", _) :: Nil =>
        Some(List(name))
      case Piece.Placeholder(name, _, _) :: Piece.Literal(",", _) :: tail =>
        formArgs(tail).map(name :: _)
      case _ => None
    }
}

// What a pattern stands for — a term, evaluated
// (foundation/means/compile/DESIGN.md, *A meaning is a term,
// evaluated*): `add(a, b)` applies a construct of
// the defined language; a bare `a` reads as `use(a)`, the bound tree
// itself; a phrase like `a / 100` desugars at entry — read with the
// language's own rules into term trees (`use`, constructs, `quote`),
// never stored as text. `use`, `source`, `builtin`, `quote`,
// `literal` are meaning-language builtins — `lang:`'s own
// constructs: they operate on bound values and never materialize a
// node of their own.
//
// Names here are labels, as in NodeTerm: in a `lang:`
// document a constructor is a ref to its term's vocabulary entry and a
// placeholder use an internal ref to the pattern's placeholder node
// (foundation/document/typed/DESIGN.md, *Everything by reference*).
// `reference` carries that
// identity once a rule is read from a document — a construct's
// vocabulary entry, a placeholder's pattern piece; rules written in code or text
// have none until encoded, and a placeholder resolves by name within
// its rule. `binding` is a bound operand's resolved slot — the
// pattern position a `use`/`source`/`literal` operand reads, assigned
// when the rule is read (Bindings.scala); operands built in code have
// none and resolve against the pattern at the binding site. `quoted`
// holds a `quote` term's subtree — concrete content
// a phrase desugared to, stored as a parse tree whose children's offsets
// are relative, ready to re-span onto a match. A quoted gap is the
// stored form of a phrase the set couldn't yet read (Never Broken).
case class Meaning(
    tag: String,
    arguments: List[Meaning] = Nil,
    reference: Option[ExternalNodeReference] = None,
    quoted: Option[ParseTree] = None,
    binding: Option[Int] = None)

object Meaning {
  // The meaning-language's vocabulary — `lang:`'s own constructs, never
  // the defined language's terms (so a `use` must never reach
  // vocabularyFrom). `builtin` names a foundational definition in an
  // evaluation-time meaning (Eval.scala); `quote` carries a
  // desugared phrase's concrete subtree — including the gap a phrase
  // that didn't read lands as; `literal` evaluates a value
  // term to leaf data (`-n means literal(neg(n))`, parse-time values).
  val builtins: Set[String] =
    Set("use", "source", "builtin", "quote", "literal")

  def isBuiltin(tag: String): Boolean = builtins(tag)
  def isConstruct(m: Meaning): Boolean = !builtins(m.tag)

  // `add(a, b)` — a construct of the defined language.
  def construct(tag: String, arguments: List[Meaning] = Nil,
      reference: Option[ExternalNodeReference] = None): Meaning =
    Meaning(tag, arguments, reference)

  // A bare name's term — `use`/`source`/`builtin`'s operand; its
  // `reference` is the pattern piece's identity once rules are read
  // from a document.
  def nameTerm(name: String): Meaning = Meaning(name)

  def use(name: String): Meaning = Meaning("use", List(nameTerm(name)))
  def source(name: String): Meaning = Meaning("source", List(nameTerm(name)))

  // A quoted subtree — concrete content a phrase desugared to
  // (`a / 100`'s `100`). At apply the stored subtree is the value,
  // re-spanned onto the match.
  def quote(node: ParseTree): Meaning = Meaning("quote", quoted = Some(node))

  // A quoted gap — the stored form of a meaning a reader couldn't
  // interpret (a phrase with no language context, or one the set can't
  // yet read): it prints back as its text and heals by re-reading.
  def gap(text: String): Meaning =
    quote(ParseTree(NodeData.GapData(text), text, 0, text.length))

  // The name a bare term carries — `use`/`source`'s operand — or None
  // for a term that isn't a name leaf.
  def nameOf(m: Meaning): Option[String] =
    if (isBuiltin(m.tag) || m.arguments.nonEmpty) None else Some(m.tag)

  // The placeholder names a meaning binds — `use`/`source` operands
  // (a `quote` holds concrete content only, never bindings).
  def placeholders(meaning: Meaning): List[String] = meaning.tag match {
    case "use" | "source" => meaning.arguments.flatMap(nameOf)
    case _                => meaning.arguments.flatMap(placeholders)
  }
}

// `where c, r: whole number` — what may fill the named placeholders.
// `term` is the authored name; `termRef` the term's identity — the
// anchored ref of a builtin lexical term or a declared term's
// definition node, attached when the constraint is read from a
// document or resolved at encode (Meaning carries `reference` the
// same way).
case class Constraint(
    placeholders: List[String], term: String,
    termRef: Option[ExternalNodeReference] = None)

// `id` is the rule's stable identity — its `definition` node's id in
// the
// `lang:` document it was decoded from (foundation/grammar/DESIGN.md,
// *Incremental parsing*: the memo key survives renames and only real changes
// invalidate). Rules written in code or read from text have none and
// are named by pattern key.
case class Rule(
    pattern: Pattern,
    meaning: Meaning,
    where: List[Constraint] = Nil,
    id: Option[Int] = None) {
  def shape: Shape = shapeOf(pattern)
}

// One line of the binding list: patterns that bind equally tightly.
case class Tier(patterns: List[Pattern])

// A worked example — concrete text in the language and what it means,
// e.g. `1 + 2 * 3 means 1 + (2 * 3)`. Checked later against the rules.
case class Example(input: String, expected: String)

// A language's rules, its binding list (tightest first), and examples.
case class RuleSet(
    rules: List[Rule],
    tiers: List[Tier] = Nil,
    examples: List[Example] = Nil)
