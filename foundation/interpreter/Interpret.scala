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
  def interpret(data: NodeData): Meaning = data match {
    case NodeData.Import(targetRef) =>
      val referent = dereferenceExternal(targetRef, visiting, cache)
      applyInterpreter(referent, ref, perspective, visiting, documentCache, cache)
    case NodeData.InternalNodeRef(targetNodeId) =>
      val referent = dereferenceInternal(targetNodeId, visiting, documentCache, cache)
      applyInterpreter(referent, ref, perspective, visiting, documentCache, cache)
    case NodeData.ExternalNodeRef(targetRef) =>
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
          case NodeData.Import(targetRef) =>
            dereferenceExternal(targetRef, visiting + ref, cache)
          // An imports-section entry is an alias leaf — dereference
          // through it to the node it names. Entries still carry plain
          // ExternalNodeRef until step 2 gives internalizeRefs the
          // Import arm (PLAN); the position check stands in for it.
          case NodeData.ExternalNodeRef(targetRef)
              if isImportEntry(documentCache.document, targetNodeId) =>
            dereferenceExternal(targetRef, visiting + ref, cache)
          case NodeData.InternalNodeRef(_) | NodeData.ExternalNodeRef(_) =>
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
