package opelan.foundation.interpreter

import opelan.foundation.document.DetachedNode
import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference

// Hand-written conception of core concepts
// integration into the larger project is in progress

/* Interpretation
   Documents are abstract syntax trees with stable node identifiers.
   Interpretation of a document uses those stable identifiers
   to aggressively cache results, and produces a document's meaning,
   represented as a detached tree
*/

def interpret[T](ref: ExternalNodeReference,
                 perspective: Perspective[T],
                 cache: RuntimeCache): T =
  perspective.run(interpretRef(ref, perspective.id, Set.empty, cache))

def interpretRef(ref: ExternalNodeReference,
                 perspective: ExternalNodeReference,
                 visiting: Set[ExternalNodeReference],
                 cache: RuntimeCache): Meaning =
  cache.documentCacheFor(ref) match {
    case Some(documentCache) =>
      interpretInDocument(ref, perspective, visiting, documentCache, cache)
    case None =>
      gapMeaning(InterpretationGap.MissingDocument(ref.documentUrl))
  }

def interpretInDocument(ref: ExternalNodeReference,
                        perspective: ExternalNodeReference,
                        visiting: Set[ExternalNodeReference],
                        documentCache: RuntimeDocumentCache,
                        cache: RuntimeCache): Meaning = {
  if (visiting.contains(ref)) gapMeaning(InterpretationGap.CyclicReference(ref))
  else documentCache.meanings.getOrElseUpdate(
    (ref.nodeId, perspective),
    interpretNode(ref, perspective, visiting + ref, documentCache, cache))
}

def interpretNode(ref: ExternalNodeReference,
             perspective: ExternalNodeReference,
             visiting: Set[ExternalNodeReference],
             documentCache: RuntimeDocumentCache,
             cache: RuntimeCache): Meaning = {
  // A Bind is not dereferenced: it folds to the reference itself,
  // re-externalized (the meaning is detached, so an internal target
  // becomes this document's external ref) — "this node references
  // that node" survives the fold for the structure that decodes it.
  def bindMeaning(target: ExternalNodeReference): Meaning =
    DetachedNode(
      NodeData.bindRef(target),
      documentCache.document.childrenOf(ref.nodeId).map(id =>
        interpretInDocument(ref.copy(nodeId = id), perspective,
          visiting, documentCache, cache)))

  def interpret(data: NodeData): Meaning = data match {
    case NodeData.Ref(NodeData.RefKind.Bind,
        NodeData.RefTarget.Internal(targetId)) =>
      bindMeaning(ExternalNodeReference(
        documentCache.documentUrl, documentCache.documentVersionId,
        targetId))
    case NodeData.Ref(NodeData.RefKind.Bind,
        NodeData.RefTarget.External(targetRef)) =>
      bindMeaning(targetRef)
    // A use is transparent: its meaning is the target node's own
    // folded meaning (an imports entry resolves to what it names).
    case NodeData.Ref(NodeData.RefKind.Use,
        NodeData.RefTarget.Internal(targetId)) =>
      interpretInDocument(ref.copy(nodeId = targetId), perspective,
        visiting, documentCache, cache)
    case NodeData.Ref(NodeData.RefKind.Use,
        NodeData.RefTarget.External(targetRef)) =>
      interpretRef(targetRef, perspective, visiting, cache)
    case NodeData.Ref(NodeData.RefKind.Apply, NodeData.RefTarget.Internal(targetId)) =>
      val referent = dereferenceInternal(targetId, visiting, documentCache, cache)
      applyInterpreter(referent, ref, perspective, visiting, documentCache, cache)
    case NodeData.Ref(NodeData.RefKind.Apply, NodeData.RefTarget.External(targetRef)) =>
      val referent = dereferenceExternal(targetRef, visiting, cache)
      applyInterpreter(referent, ref, perspective, visiting, documentCache, cache)
    case value => DetachedNode.leaf(value)
  }

  documentCache.document.getNode(ref.nodeId) match {
    case None => gapMeaning(InterpretationGap.MissingNode(ref))
    case Some(node) => interpret(node.data)
  }
}

def dereferenceExternal(ref: ExternalNodeReference,
                        visiting: Set[ExternalNodeReference],
                        cache: RuntimeCache): Referent =
  cache.documentCacheFor(ref) match {
    case None => Referent.Gap(InterpretationGap.MissingDocument(ref.documentUrl))
    case Some(documentCache) => dereferenceInternal(ref.nodeId, visiting, documentCache, cache)
  }

def dereferenceInternal(targetNodeId: Int,
                        visiting: Set[ExternalNodeReference],
                        documentCache: RuntimeDocumentCache,
                        cache: RuntimeCache): Referent = {
  def dereference(): Referent = {
    val ref = ExternalNodeReference(documentCache.documentUrl, documentCache.documentVersionId, targetNodeId)

    if (visiting.contains(ref)) Referent.Gap(InterpretationGap.CyclicReference(ref))
    else documentCache.document.getNode(targetNodeId) match {
      case None => Referent.Gap(InterpretationGap.MissingNode(ref))
      case Some(node) =>
        node.data match {
          // A use is a transparent indirection — chase to the node it
          // names.
          case NodeData.Ref(NodeData.RefKind.Use,
              NodeData.RefTarget.Internal(target)) =>
            dereferenceInternal(target, visiting + ref, documentCache, cache)
          case NodeData.Ref(NodeData.RefKind.Use,
              NodeData.RefTarget.External(targetRef)) =>
            dereferenceExternal(targetRef, visiting + ref, cache)
          // A bind-headed node stands for its target — an operand IS
          // its bound piece, a term use IS its declaration.
          case NodeData.Ref(NodeData.RefKind.Bind,
              NodeData.RefTarget.Internal(target)) =>
            dereferenceInternal(target, visiting + ref, documentCache, cache)
          case NodeData.Ref(NodeData.RefKind.Bind,
              NodeData.RefTarget.External(targetRef)) =>
            dereferenceExternal(targetRef, visiting + ref, cache)
          // Any other node is a definition — apply-refs anchor at the
          // `definition` node itself; a target that isn't one has no
          // referent. Not `visiting + ref`: the fold adds this node
          // itself.
          case _ => interpretNodeAsType(ref, visiting, cache)
        }
    }
  }

  documentCache.referents.getOrElseUpdate(targetNodeId, dereference())
}

// A referent target is a `definition` node — the anchor of every
// construct. The node's type-fold decodes to its Type; a target that
// doesn't read as a definition is simply not a referent (a stale or
// hand-anchored ref gaps `ExpectedDefinition` — the anchor is wrong,
// not the enclosing node).
def interpretNodeAsType(ref: ExternalNodeReference,
                        visiting: Set[ExternalNodeReference],
                        cache: RuntimeCache): Referent =
  cache.documentCacheFor(ref) match {
    case None => Referent.Gap(InterpretationGap.MissingDocument(ref.documentUrl))
    case Some(_) =>
      cache.typePerspective.run(
        interpretRef(ref, typePerspectiveRef, visiting, cache)) match {
        case Right(typ) => Referent.Definition(typ.copy(
          definition = ref,
          // Synthesize the type-meaning — `form(quote(def),
          // use(0), …)`: an application evaluates to "applies this
          // definition" — the projection the def decode reads. A
          // declared type-meaning wins (++).
          meanings = Map(typePerspectiveRef -> selfProjectionMeaning(
            ref, arityOf(typ))) ++ typ.meanings))
        case Left(BadDefinition.NotDefinition) =>
          Referent.Gap(InterpretationGap.ExpectedDefinition(ref))
        case Left(bad) =>
          Referent.Gap(InterpretationGap.BadTypeDefinition(ref, bad))
      }
  }

def applyInterpreter(referent: Referent,
                    ref: ExternalNodeReference,
                    perspective: ExternalNodeReference,
                    visiting: Set[ExternalNodeReference],
                    documentCache: RuntimeDocumentCache,
                    cache: RuntimeCache): Meaning =

  def interpretChildren(): Vector[Meaning] = {
    documentCache.document.childrenOf(ref.nodeId)
      .map(id => interpretInDocument(
        ref.copy(nodeId = id), perspective, visiting, documentCache, cache))
      .toVector
  }

  referent match {
    case Referent.Definition(t) =>
      val children = interpretChildren()
      applyDefMeaning(ref, t, Map.empty, children, perspective,
        visiting, cache)
    case Referent.Native(t, natives) =>
      val children = interpretChildren()
      applyDefMeaning(ref, t, natives, children, perspective,
        visiting, cache)
    case Referent.Gap(gap) => gapMeaning(gap)
  }
