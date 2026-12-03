package opelan.foundation

import opelan.foundation.document.DetachedNode
import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference

// Currently unused, hand-written conception of core concepts

def interpret[T](ref: ExternalNodeReference,
                 perspective: Perspective[T],
                 cache: RuntimeCache): T =
  perspective.run(interpretRef(ref, perspective.id, Set.empty, cache))

def interpretRef(ref: ExternalNodeReference,
                 perspectiveId: Int,
                 visiting: Set[ExternalNodeReference],
                 cache: RuntimeCache): Meaning =
  cache.documentCacheFor(ref) match {
    case Some(documentCache) =>
      interpretInDocument(ref, perspectiveId, visiting, documentCache, cache)
    case None =>
      gapMeaning(InterpretationGap.MissingDocument(ref.documentUrl))
  }

def interpretInDocument(ref: ExternalNodeReference,
                        perspectiveId: Int,
                        visiting: Set[ExternalNodeReference],
                        documentCache: RuntimeDocumentCache,
                        cache: RuntimeCache): Meaning = {
  if (visiting.contains(ref)) gapMeaning(InterpretationGap.CyclicReference(ref))
  else documentCache.meanings.getOrElseUpdate(
    (ref.nodeId, perspectiveId),
    interpretNode(ref, perspectiveId, visiting + ref, documentCache, cache))
}

def interpretNode(ref: ExternalNodeReference,
             perspectiveId: Int,
             visiting: Set[ExternalNodeReference],
             documentCache: RuntimeDocumentCache,
             cache: RuntimeCache): Meaning = {
  def interpret(data: NodeData): Meaning = data match {
    case NodeData.Import(targetRef) =>
      val referent = dereferenceExternal(targetRef, visiting, cache)
      applyInterpreter(referent, ref, perspectiveId, visiting, documentCache, cache)
    case NodeData.InternalNodeRef(targetNodeId) =>
      val referent = dereferenceInternal(targetNodeId, visiting, documentCache, cache)
      applyInterpreter(referent, ref, perspectiveId, visiting, documentCache, cache)
    case NodeData.ExternalNodeRef(targetRef) =>
      val referent = dereferenceExternal(targetRef, visiting, cache)
      applyInterpreter(referent, ref, perspectiveId, visiting, documentCache, cache)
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

    documentCache.document.getNode(targetNodeId) match {
      case None => Referent.Gap(InterpretationGap.MissingNode(ref))
      case Some(node) =>
        node.data match {
          case NodeData.Import(targetRef) =>
            dereferenceExternal(targetRef, visiting, cache)
          case NodeData.InternalNodeRef(_) | NodeData.ExternalNodeRef(_) =>
            interpretNodeAsType(ref, visiting, cache)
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
                    perspectiveId: Int,
                    visiting: Set[ExternalNodeReference],
                    documentCache: RuntimeDocumentCache,
                    cache: RuntimeCache): Meaning =
  referent match {
    case Referent.Definition(t) =>
      t.interpreters.get(perspectiveId) match {
        case Some(interpreter) =>
          val children = documentCache.document.childrenOf(ref.nodeId)
            .map(id => interpretInDocument(
              ref.copy(nodeId = id), perspectiveId, visiting, documentCache, cache))
          interpreter.interpret(ref, children)
        case None => gapMeaning(InterpretationGap.MissingPerspective(ref, perspectiveId))
      }
    case Referent.Gap(gap) => gapMeaning(gap)
  }
