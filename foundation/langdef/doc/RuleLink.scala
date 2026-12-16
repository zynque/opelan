package opelan.foundation.langdef.doc

import opelan.foundation.document._
import opelan.foundation.document.typed._
import opelan.foundation.langdef.{ambientRefs, LanguageDef}
import opelan.foundation.means.{Pattern, Piece}

// The binding links inside a `definition` that text can't carry —
// written after commit, when the pattern's piece nodes have ids:
//
//   operands    — each meaning's `use`/`source`/`builtin`/`literal`
//                 operand names the placeholder piece it binds; a
//                 `literal` argument that isn't a name (a `neg`
//                 subtree) isn't a string leaf, so the name check
//                 below skips it.
//   constraints — a `where` clause's placeholder names bind the same
//                 pieces, so a slot's declared type decodes by
//                 reference.
//   slots       — the pattern gains a `Bind` leaf per placeholder
//                 piece, in order: the slot table a folded meaning
//                 reads to map an operand's bound piece to `use(i)`.
//
// The operand decodes through the piece's projected name leaf, so a
// placeholder rename heals every use. Works on pending markers
// (mid-build in encodeDef) and resolved refs (after a committed edit)
// alike — hosts run it on the subtree a rule-line commit rewrote.
def linkRuleUses(
    doc: Document[NodeData], root: Int): Document[NodeData] =
  doc.subtreeIds(root)
    .filter(id => metaTag(doc, id).contains("definition"))
    .foldLeft(doc) { (d, ruleId) =>
      val pieces = pieceIdsFor(d, ruleId)
      linkPatternSlots(linkConstraints(linkOperands(d, ruleId, pieces),
        ruleId, pieces), ruleId)
    }

// `use`/`source`/`builtin`/`literal` operands → `Bind` to the piece.
private def linkOperands(
    doc: Document[NodeData], ruleId: Int,
    pieces: Map[String, Int]): Document[NodeData] =
  doc.childrenOf(ruleId)
    .filter(id => metaTag(doc, id).contains("meaning"))
    .flatMap(m => doc.subtreeIds(m))
    .filter(id => metaTag(doc, id)
      .exists(Set("use", "source", "builtin", "literal")))
    .flatMap(id => doc.childrenOf(id))
    .foldLeft(doc) { (d2, leafId) =>
      doc.getNode(leafId).map(_.data) match {
        case Some(NodeData.StringData(name)) =>
          pieces.get(name).flatMap(t =>
            updateNodeData(leafId, NodeData.bindRef(t), d2)
              .toOption).getOrElse(d2)
        case _ => d2
      }
    }

// A `where` clause's placeholder names → `Bind` to the piece — the
// term child keeps its ref or name (it binds a term, not a piece).
private def linkConstraints(
    doc: Document[NodeData], ruleId: Int,
    pieces: Map[String, Int]): Document[NodeData] =
  doc.childrenOf(ruleId)
    .filter(id => metaTag(doc, id).contains("where"))
    .flatMap(w => doc.childrenOf(w))
    .filter(id => metaTag(doc, id).contains("constraint"))
    .flatMap(c => doc.childrenOf(c).dropRight(1))
    .foldLeft(doc) { (d, leafId) =>
      doc.getNode(leafId).map(_.data) match {
        case Some(NodeData.StringData(name)) =>
          pieces.get(name).flatMap(t =>
            updateNodeData(leafId, NodeData.bindRef(t), d)
              .toOption).getOrElse(d)
        case _ => d
      }
    }

// The pattern's slot table: a `Bind` leaf per placeholder piece, in
// order, appended after the pieces — re-derived each pass, so stale
// slot leaves from a previous link drop first.
private def linkPatternSlots(
    doc: Document[NodeData], ruleId: Int): Document[NodeData] =
  doc.childrenOf(ruleId)
    .filter(id => metaTag(doc, id).contains("pattern"))
    .foldLeft(doc) { (d, patternId) =>
      val pieces = d.childrenOf(patternId)
        .filter(id => metaTag(d, id).contains("placeholder"))
      val kept = d.childrenOf(patternId)
        .filter(id => !isBindLeaf(d, id))
      updateNodeChildIds(patternId, kept, d).toOption
        .map { d2 =>
          pieces.foldLeft(d2) { (d3, pieceId) =>
            insertNode(DetachedNode.leaf(NodeData.bindRef(pieceId)),
              patternId, d3.childrenOf(patternId).length, d3)
              .toOption.getOrElse(d3)
          }
        }
        .getOrElse(d)
    }

private def isBindLeaf(doc: Document[NodeData], id: Int): Boolean =
  doc.getNode(id).map(_.data) match {
    case Some(NodeData.Ref(NodeData.RefKind.Bind, _)) =>
      doc.childrenOf(id).isEmpty
    case _ => false
  }

// Placeholder name → its piece node id, within a `definition` node's
// pattern — the operand link targets.
private[langdef] def pieceIdsFor(
    doc: Document[NodeData], ruleId: Int): Map[String, Int] =
  doc.childrenOf(ruleId)
    .filter(id => metaTag(doc, id).contains("pattern"))
    .flatMap(doc.childrenOf)
    .filter(id => metaTag(doc, id).contains("placeholder"))
    .flatMap(pid => doc.childrenOf(pid).headOption
      .flatMap(k => doc.getNode(k).map(_.data)
        .collect { case NodeData.StringData(s) => s })
      .map(_ -> pid))
    .toMap

// A node's meta construct — pending-marker or resolved ref alike, so
// the pass runs mid-build and post-commit without two variants.
private[langdef] def metaTag(doc: Document[NodeData], id: Int): Option[String] =
  doc.getNode(id).map(_.data).flatMap(pendingName)
    .orElse(metaConsOf(doc, id))

// The names a def's construct uses resolve against: the ambient
// registry (foundation primitives + placeholders), then the terms of
// the definition documents the doc already imports — each resolved
// through `resolve`. A committed rule's construct names heal against
// these first, so an imported or ambient name never becomes a local
// declaration.
private[langdef] def termImports(
    doc: Document[NodeData], cid: Int,
    resolve: ExternalNodeReference => Option[LanguageDef] = _ => None
    ): Map[String, ExternalNodeReference] = {
  // The vocabularies of the def documents this doc imports — a name in
  // a means body resolves to the ref its definition declares. (The
  // ambient layer is name-only: it needs no document.)
  val imported = importEntries(doc).map(_._2.documentUrl).distinct
    .flatMap(u => resolve(ExternalNodeReference(u, 0, 0)).toList
      .flatMap(d => d.vocabulary.flatMap(t => t.ref.map(t.name -> _))))
    .toMap
  ambientRefs ++ imported
}

// A `definition` node's pattern as a Piece list — enough to name the
// term it declares (Pattern.constructForm); glued flags and slot
// binds don't reach naming. Pending-marker and committed forms alike.
private[langdef] def patternOf(doc: Document[NodeData], defId: Int): Pattern =
  Pattern((for {
    patternId <- doc.childrenOf(defId)
      .filter(id => metaTag(doc, id).contains("pattern"))
    pieceId <- doc.childrenOf(patternId)
    tag <- metaTag(doc, pieceId)
    text <- doc.childrenOf(pieceId).headOption
      .flatMap(k => doc.getNode(k).map(_.data)
        .collect { case NodeData.StringData(s) => s })
    piece <- tag match {
      case "placeholder" => Some(Piece.Placeholder(text))
      case "literal"     => Some(Piece.Literal(text))
      case _             => None
    }
  } yield piece).toList)

// Term name → the `definition` node whose pattern declares it: a
// construct's identity is its definition, so apply-refs anchor there —
// the pattern's literal piece is only the term's spelling in one
// projection.
private[langdef] def deriveTermIds(
    doc: Document[NodeData], cid: Int): Map[String, Int] =
  doc.subtreeIds(cid)
    .filter(id => metaTag(doc, id).contains("definition"))
    .flatMap(id => patternOf(doc, id).constructForm.map(_._1 -> id))
    // The first declaration in doc order wins — `+n` and `a + b`
    // share the spelling `+`; the vocabulary's name is arity-blind.
    .distinctBy(_._1).toMap

// The term a `definition` declares — its construct-form name — so a
// ref anchored at the definition prints its construct's name.
private[langdef] def defTermName(
    doc: Document[NodeData], defId: Int): Option[String] =
  patternOf(doc, defId).constructForm.map(_._1)

// Point each term use at its definition — an apply-ref to the
// `definition` node whose pattern declares the name. An imported
// name's use is an apply-ref to the imported definition instead,
// like any applied construct; a name declared nowhere keeps its
// text (Never Broken).
private[langdef] def linkTerms(
    doc: Document[NodeData], root: Int,
    ids: Map[String, Int],
    imports: Map[String, ExternalNodeReference] = Map.empty): Document[NodeData] = {
  // Term positions — meaning children and nested construct
  // arguments: meta-tagged subtrees (use/literal/reparse/quote/…)
  // don't use terms, so their name operands are never touched.
  var uses = List.empty[Int]
  def term(id: Int): Unit =
    if (metaTag(doc, id).isEmpty) {
      doc.getNode(id).map(_.data) match {
        case Some(NodeData.StringData(_)) => uses ::= id
        case _ => ()
      }
      doc.childrenOf(id).foreach(term)
    }
  doc.subtreeIds(root)
    .filter(id => metaTag(doc, id).contains("meaning"))
    .foreach(m => doc.childrenOf(m).foreach(term))
  uses.foldLeft(doc) { (d, id) =>
    doc.getNode(id).map(_.data) match {
      case Some(NodeData.StringData(name)) =>
        imports.get(name).map(r => NodeData.applyRef(r))
          .orElse(ids.get(name).map(t => NodeData.applyRef(t)))
          .flatMap(data => updateNodeData(id, data, d).toOption)
          .getOrElse(d)
      case _ => d
    }
  }
}
