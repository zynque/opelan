package opelan.foundation.interpreter

import opelan.foundation.document.DetachedNode
import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference
import opelan.foundation.document.typed.isImportEntry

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
    // TODO: RefKind.Use vs RefKind.Apply?
    case NodeData.Ref(_, NodeData.RefTarget.Internal(targetId)) =>
      val referent = dereferenceInternal(targetId, visiting, documentCache, cache)
      applyInterpreter(referent, ref, perspective, visiting, documentCache, cache)
    case NodeData.Ref(_, NodeData.RefTarget.External(targetRef)) =>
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
          // An imports-section entry written before the Use kind —
          // still an apply-marked external leaf; the position check
          // stands in until adoption marks them.
          case NodeData.Ref(_, NodeData.RefTarget.External(targetRef))
              if isImportEntry(documentCache.document, targetNodeId) =>
            dereferenceExternal(targetRef, visiting + ref, cache)
          // A bind-headed node stands for its target — an operand IS
          // its bound piece, a term use IS its declaration.
          case NodeData.Ref(NodeData.RefKind.Bind,
              NodeData.RefTarget.Internal(target)) =>
            dereferenceInternal(target, visiting + ref, documentCache, cache)
          case NodeData.Ref(NodeData.RefKind.Bind,
              NodeData.RefTarget.External(targetRef)) =>
            dereferenceExternal(targetRef, visiting + ref, cache)
          case NodeData.Ref(_, _) =>
            interpretNodeAsType(ref, visiting + ref, cache)
          case _ => Referent.Gap(InterpretationGap.ExpectedDefinition(ref))
        }
    }
  }

  documentCache.referents.getOrElseUpdate(targetNodeId, dereference())
}

def interpretNodeAsType(ref: ExternalNodeReference,
                        visiting: Set[ExternalNodeReference],
                        cache: RuntimeCache): Referent = {
  val result = typePerspective.run(interpretRef(ref, typePerspective.id, visiting, cache))
  result match {
    case Right(typ) => Referent.Definition(typ)
    case Left(gap) => Referent.Gap(InterpretationGap.BadTypeDefinition(ref, gap))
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
      applyDefMeaning(ref, t, Map.empty, children, perspective, visiting, cache)
    case Referent.Native(t, natives) =>
      val children = interpretChildren()
      applyDefMeaning(ref, t, natives, children, perspective, visiting, cache)
    case Referent.Gap(gap) => gapMeaning(gap)
  }
