package opelan.foundation.langdef

import opelan.foundation.document.{
  DetachedNode, ExternalNodeReference, NodeData}
import opelan.foundation.interpreter._
import opelan.foundation.langdef.doc.metaNameOf
import opelan.foundation.means.lexicalRefs

// The seeded type decode (PLAN, the interpretation path): a
// `definition` node's folded meaning — the structural projection the
// type fold produces — decodes into the Type it declares.
//
// The projection's shape: the def node's head reassembled to the
// meta `definition` ref, its section children theirs; `Bind` data
// survives the fold as this document's external bind refs —
//
//   definition
//     pattern   placeholder("a") literal("+") …  bind(piece) …
//     meaning   the term tree — `use` operands carry bind(piece)
//     where     constraint(bind(piece) …, term)
//
// — so the pattern's trailing binds ARE the slot table: operand i's
// `use` is the piece the i-th bind names. The decoded meaning is an
// open meaning: `use` operands become the foundation `use` ref +
// slot index, `quote` the foundation `quote` ref, term uses apply
// the `definition` node that declares them (evaluating one applies
// that definition's own meanings).
val defTypePerspective: Perspective[Either[BadDefinition, Type]] =
  new Perspective {
    val id = typePerspectiveRef
    def run(meaning: Meaning): Either[BadDefinition, Type] =
      decodeDefinition(meaning)
    def compiled(ref: ExternalNodeReference) = ???
  }


private def decodeDefinition(m: Meaning): Either[BadDefinition, Type] =
  if (!metaHead(m).contains("definition")) Left(BadDefinition.NotDefinition)
  else {
    val pieces = meaningSection(m, "pattern").toList.flatMap(_.children
      .collect { case DetachedNode(
          NodeData.Ref(NodeData.RefKind.Bind,
            NodeData.RefTarget.External(r)), _) => r })
    val slots = pieces.zipWithIndex.toMap
    // where: piece → its declared term ref
    val slotTypes = meaningSection(m, "where").toList
      .flatMap(_.children)
      .filter(c => metaHead(c).contains("constraint"))
      .flatMap(c => {
        val term = c.children.lastOption.flatMap(termRef)
          .getOrElse(anyDefRef)
        c.children.dropRight(1).flatMap(boundPiece).map(_ -> term)
      })
      .toMap
    val eval = meaningSection(m, "meaning").flatMap(_.children.headOption)
      .map(t => decodeTerm(t, slots))
    Right(Type(
      Shape.Product(pieces.map(p => slotTypes.getOrElse(p, anyDefRef))),
      // The def's own anchor isn't in its detached tree — the caller
      // (interpretNodeAsType) knows which node decoded and fills it.
      typeDefRef,
      eval.map(m => Map(evalPerspectiveRef -> m)).getOrElse(Map.empty)))
  }

private def metaHead(m: Meaning): Option[String] = m.data match {
  case NodeData.Ref(NodeData.RefKind.Apply,
      NodeData.RefTarget.External(r)) => metaNameOf(r)
  case _ => None
}

private def meaningSection(m: Meaning, name: String): Option[Meaning] =
  m.children.find(metaHead(_).contains(name))

// The piece a bind names, for a slot-table entry, an operand, or a
// constraint's placeholder.
private def boundPiece(m: Meaning): Option[ExternalNodeReference] =
  m.data match {
    case NodeData.Ref(NodeData.RefKind.Bind,
        NodeData.RefTarget.External(r)) => Some(r)
    case _ => None
  }

// A constraint's term child — the declared slot type by ref (a
// lexical builtin, an imported or declared term) or `any` when it
// names nothing.
private def termRef(m: Meaning): Option[ExternalNodeReference] =
  m.data match {
    case NodeData.Ref(_, NodeData.RefTarget.External(r)) => Some(r)
    case NodeData.StringData(s) => lexicalRefs.get(s)
    case _ => None
  }

private def decodeTerm(m: Meaning,
    slots: Map[ExternalNodeReference, Int]): Meaning = metaHead(m) match {
  case Some("use") =>
    m.children.headOption.flatMap(boundPiece)
      .map(useSlot(_, slots))
      .getOrElse(gapMeaning(InterpretationGap.ExpectedSingleChild(m)))
  case Some("quote") =>
    DetachedNode(NodeData.applyRef(quoteDefRef), m.children)
  case Some("source" | "builtin" | "literal") =>
    DetachedNode(m.data, m.children.map(decodeOperand(_, slots)))
  case _ =>
    DetachedNode(m.data, m.children.map(decodeTerm(_, slots)))
}

// An operand is the bound piece's `use(i)` slot — or a nested term.
private def decodeOperand(m: Meaning,
    slots: Map[ExternalNodeReference, Int]): Meaning =
  boundPiece(m).map(useSlot(_, slots))
    .getOrElse(decodeTerm(m, slots))

private def useSlot(piece: ExternalNodeReference,
    slots: Map[ExternalNodeReference, Int]): Meaning =
  slots.get(piece)
    .map(i => DetachedNode(NodeData.applyRef(useDefRef),
      List(DetachedNode.leaf(NodeData.IntData(i)))))
    .getOrElse(gapMeaning(InterpretationGap.MissingNode(piece)))
