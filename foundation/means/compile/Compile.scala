package opelan.foundation.means.compile

import opelan.foundation.document._
import opelan.foundation.grammar._
import opelan.foundation.means._

// Compile a rule set to a parser (DESIGN.md): operator-
// shaped rules join the operator table in binding-list order; every
// other rule compiles to a sequence and serves as an operand.
//
//   compileRules(rules, leafAtom, termTag, "standard", lexicals)
//
// A named `where` term, as compileRules sees it: `where` binds a
// placeholder to one by its anchored ref. `parser` is the term's token-level
// production — a sequence placeholder bound to it reads the
// production's token. A *check-only* term has none (`value`): it
// reads no token, so a bound placeholder still parses an expression
// and `check` constrains the bound tree after — in a sequence the
// violation fails the piece for recovery, and an operator operand
// bound to any term is checked after binding (a violation surfaces
// the whole application as a gap). Which leaves stand alone as
// operands is authored, not a leaf property: a lone-placeholder rule
// bound through `where` (`n means n where n: number`) is the operand
// declaration — except a term that flags itself `operand`, the
// foundation's way of giving every language a builtin operand without an
// authored rule (`gap`, the workbench's gap leaf).
case class LexicalTerm(
    parser: Option[Parser],
    check: NodeData => Boolean,
    operand: Boolean = false)

// `atom` supplies the operand fallback rules don't describe —
// the recovering `unrecognized` run — while leaf tokens and
// anything narrower come from the rules themselves: `where`
// constraints bind placeholders to named leaf productions in
// `lexicals` (the def's builtin leaf vocabulary), and a lone-
// placeholder rule bound that way (`n means n where n: number`) is
// an operand production of its own. `tag` turns a constructor name
// into node data (DefLanguage.termTag), so built nodes name their
// construct by reference. `name` is the rule the parser memoizes
// under: every unbound placeholder recurses through it, so a
// language change can invalidate by name like the combinator
// grammar's `named`/`use` pair. Callers wrap the result in `phrase`
// for to-EOF recovery, like any grammar.
//
// Compiles as far as it can (Never Broken): rules the binding list
// forgot join loosest, a pattern a sequence can't compile (leading
// placeholder — `a , b , c` would left-recurse) is skipped, and a
// malformed meaning degrades to a gap at apply time. Associativity
// reads from worked examples — left by default, `a ^ b ^ c means
// a ^ (b ^ c)` selects right (Associativity.scala). A `where`
// term `lexicals` doesn't name leaves the placeholder unconstrained,
// and `where` on an operator's operands is carried but not yet
// enforced — operands there parse through the whole grammar.
def compileRules(
    set: RuleSet,
    atom: Parser,
    tag: String => NodeData,
    name: RuleName,
    lexicals: Map[ExternalNodeReference, LexicalTerm] = Map.empty
    ): Parser = {
  // `self` is the parser placeholders recurse through — a `rule`-named
  // parser, so recursion memoizes and records the call for invalidation.
  // The
  // inner lambda keeps its initialization trivial: `compiled` forces
  // `operand`, which names `self`, so `self` must be set first.
  lazy val self: Parser = rule(name)((in, pos) => compiled(in, pos))
  lazy val compiled: Parser = operatorTable(operand, operatorTiers)
  lazy val operand: Parser =
    choice(sequences.map(sequenceParser) ++ leafOperands ++
      builtinOperands :+ atom*)
  lazy val operatorTiers: List[List[Operator]] =
    orderedOperatorRules(set).map(_.filterNot(operandBound))
      .filter(_.nonEmpty).map(_.map(toOperator))
  lazy val sequences: List[Rule] =
    set.rules.filter(r => isSequencePattern(r.pattern) || operandBound(r))
  lazy val leafOperands: List[Parser] =
    set.rules.flatMap(leafOperand)
  // Terms flagged `operand` join the operand choice after the
  // authored leaf rules — the foundation's `gap` term makes the
  // workbench's gap token an operand in every language, no `g
  // means g where g: gap` rule required (an authored rule still
  // wins, being tried first).
  lazy val builtinOperands: List[Parser] =
    lexicals.values.toList.flatMap(t => t.parser.filter(_ => t.operand))

  // This rule's `where` constraints resolved to leaf terms — a
  // placeholder slot's bound production when the constraint's term
  // ref is one `lexicals` knows (the stored ref first, else the
  // name's registered ref), the constraint dropped otherwise. A
  // constraint names its placeholders; the rule's own pieces resolve
  // each name to its slot.
  def boundLexicals(theRule: Rule): Map[Int, LexicalTerm] = {
    val pieces = theRule.pattern.placeholderPieces
    theRule.where.flatMap(c =>
      c.termRef.orElse(lexicalRefs.get(c.term)).toList.flatMap(ref =>
        lexicals.get(ref).toList.flatMap(t =>
          c.placeholders.flatMap(n =>
            pieces.indices.find(pieces(_).name == n).map(_ -> t))))).toMap
  }

  // A literal-led rule whose placeholders are all `where`-bound to
  // *token-reading* terms is lexical, not an operator — `-n means
  // literal(neg(n)) where n: number` is an operand production like
  // the hand-written signum: its placeholders read tokens, never
  // sub-expressions, so no precedence applies to them. A check-only
  // binding (`a: value`) reads a sub-expression, so the rule keeps
  // operator precedence. Operator-shaped by its edges, it compiles
  // to a sequence instead.
  def operandBound(theRule: Rule): Boolean =
    isOperatorPattern(theRule.pattern) &&
      theRule.pattern.pieces.head.isInstanceOf[Piece.Literal] &&
      theRule.pattern.placeholderPieces.indices.forall(i =>
        boundLexicals(theRule).get(i).exists(_.parser.isDefined))

  // A lone-placeholder rule bound to a leaf production is an
  // operand: the production's token applies, then the meaning —
  // `n means n` passes the token's leaf through `use`. An unbound
  // lone placeholder stays dead rather than recursing into itself.
  def leafOperand(theRule: Rule): Option[Parser] =
    theRule.pattern.pieces match {
      case List(p: Piece.Placeholder) =>
        boundLexicals(theRule).get(0)
          .flatMap(_.parser).map { bound =>
            (in: ParseInput, pos: Int) => {
              val parsed = bound(in, pos)
              if (!parsed.applied) parsed
              else parsed.copy(tree = ruleTree(theRule,
                Map(0 -> parsed.tree), in, parsed.tree.from,
                parsed.tree.to, tag))
            }
          }
      case _ => None
    }

  def toOperator(theRule: Rule): Operator = {
    val ps = theRule.pattern.placeholderPieces
    val bound = boundLexicals(theRule)
    Operator(
      name = theRule.pattern.key.mkString(" "),
      shape = theRule.shape match {
        case Shape.Infix   => OperatorShape.Infix
        case Shape.Postfix => OperatorShape.Postfix
        case _             => OperatorShape.Prefix
      },
      literals = theRule.pattern.pieces.collect {
        case Piece.Literal(text, _) => text },
      assoc = operatorAssoc(set, theRule),
      build = (operands, in, from, to) =>
        // An operand bound against a `where` term is checked after
        // binding: a violation makes the whole application the gap.
        if (ps.indices.exists(i =>
              bound.get(i).exists(lt => !lt.check(operands(i).data))))
          gapNode(in, from, to)
        else ruleTree(theRule, bindingsOf(ps, operands),
          in, from, to, tag))
  }

  def sequenceParser(theRule: Rule): Parser =
    sequenceRule(theRule, self, tag, boundLexicals(theRule))

  self
}
