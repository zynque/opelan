package opelan.foundation.document

// The data contained in a document node:
//   a primitive value such as string or int,
//   or a reference to another node,
//   or, in a derived tree, a reference back to the source node
//   TODO: enum?
//   TODO: separate the definitional data types from the rest
//         refs, gaps, and possibly sourcerefs can exist on internal nodes or leaves
//         the rest can only exist on leaves
//         this enforces that every node with children must declare its type
sealed trait NodeData

object NodeData {
  case class StringData(value: String) extends NodeData
  case class IntData(value: Int) extends NodeData
  case class FloatData(value: Double) extends NodeData

  // How a node references — the semantics interpretation reads, never
  // part of the referenced node's identity. The same node is Applied
  // by one referrer, Bound by another, Used by a third.
  enum RefKind {
    // The node's head — what construct it applies. The meaning of the
    // node is the referenced definition applied to its children.
    case Apply
    // A binding reference: "this node references that node" — an
    // operand bound to a pattern piece, a term use bound to its
    // declaration. Interpretation preserves Binds — a folded meaning
    // carries the reference — so structure read over the subtree (a
    // definition's slot bindings, a lambda's bound occurrences)
    // resolves against node identity, not names.
    case Bind
    // A transparent indirection: "use that node" — the node IS its
    // target's value. Imports-section entries are Uses, deduplicating
    // external refs; an internal Use is an in-document alias.
    case Use
  }

  // Where a reference points: a node in the same document or in
  // another (an ExternalNodeReference — the address itself, kind-free).
  enum RefTarget {
    case Internal(nodeId: Int)
    case External(ref: ExternalNodeReference)
  }

  case class Ref(kind: RefKind, target: RefTarget) extends NodeData

  def applyRef(nodeId: Int): Ref =
    Ref(RefKind.Apply, RefTarget.Internal(nodeId))
  def applyRef(ref: ExternalNodeReference): Ref =
    Ref(RefKind.Apply, RefTarget.External(ref))
  def bindRef(nodeId: Int): Ref =
    Ref(RefKind.Bind, RefTarget.Internal(nodeId))
  def bindRef(ref: ExternalNodeReference): Ref =
    Ref(RefKind.Bind, RefTarget.External(ref))
  def useRef(nodeId: Int): Ref =
    Ref(RefKind.Use, RefTarget.Internal(nodeId))
  def useRef(ref: ExternalNodeReference): Ref =
    Ref(RefKind.Use, RefTarget.External(ref))

  // The node a Ref names, if the data is a Ref — kind-agnostic.
  def refTarget(data: NodeData): Option[RefTarget] = data match {
    case Ref(_, target) => Some(target)
    case _              => None
  }

  // Provenance in a derived tree (e.g. a view tree produced by
  // Language.render): the id of the node in the *source* document this
  // node was derived from. Not a Ref — the source document is a
  // different address space, so compact never remaps it.
  // TODO: Consider a distinct derived tree NodeData type
  case class SourceRef(nodeId: Int) extends NodeData

  // A typed gap: text that did not fit the language's grammar, kept
  // verbatim so it can heal when reparsing later accepts it. May carry
  // children holding any sub-fragments that did parse.
  case class GapData(text: String) extends NodeData

  // Remap internal node references using the given id translation.
  // Needed after operations like compaction that rewrite node ids.
  def remapInternalRefs(data: NodeData, f: Int => Int): NodeData = data match {
    case Ref(kind, RefTarget.Internal(nodeId)) =>
      Ref(kind, RefTarget.Internal(f(nodeId)))
    case other => other
  }
}

// TODO: collapse into NodeData branch
case class ExternalNodeReference(
  documentUrl: String,
  documentVersionId: Int,
  nodeId: Int
)
