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
                    perspective: ExternalNodeReference,
                    visiting: Set[ExternalNodeReference],
                    documentCache: RuntimeDocumentCache,
                    cache: RuntimeCache): Meaning =
  referent match {
    case Referent.Definition(t) =>
      t.meanings.get(perspective) match {
        case Some(definitionMeaning) =>
          val children = documentCache.document.childrenOf(ref.nodeId)
            .map(id => interpretInDocument(
              ref.copy(nodeId = id), perspective, visiting, documentCache, cache))
            .toVector
          evaluateMeaning(definitionMeaning, children, perspective, visiting, cache)
        case None => gapMeaning(InterpretationGap.MissingPerspective(ref, perspective))
      }
    case Referent.Gap(gap) => gapMeaning(gap)
  }

def evaluateMeaning(meaning: Meaning, arguments: Vector[Meaning], perspective: ExternalNodeReference, visiting: Set[ExternalNodeReference], cache: RuntimeCache): Meaning = {
  // TODO: eval args/children only on demand with lazy-env/thunks
  // TODO: need to guard against cycles in evaluation
  import foundationEvaluators._
  meaning.data match {
    case NodeData.ExternalNodeRef(`use`) => getArgumentAtIndex(meaning, arguments)
    case NodeData.ExternalNodeRef(`quote`) => getSingularChild(meaning)
    case NodeData.ExternalNodeRef(ref) =>
      val evaluatedArgs = meaning.children.map(evaluateMeaning(_, arguments, perspective, visiting, cache)).toVector
      val referent = dereferenceExternal(ref, visiting, cache)
      referent match {
        case Referent.Definition(t) =>
          t.meanings.get(perspective) match {
            case Some(refMeaning) =>
              evaluateMeaning(refMeaning, evaluatedArgs, perspective, visiting, cache)
            case None => gapMeaning(InterpretationGap.MissingPerspective(ref, perspective))
          }
        case Referent.Gap(gap) => gapMeaning(gap)
      }
    case _ => meaning
  }
}

def getArgumentAtIndex(meaning: Meaning, arguments: Vector[Meaning]): Meaning = {
  meaning.children match {
    case child::Nil => child.data match {
      case NodeData.IntData(value) =>
        arguments.lift(value)
          .getOrElse(gapMeaning(InterpretationGap.ExpectedChildAtIndex(meaning, value)))
      case _ => gapMeaning(InterpretationGap.ExpectedSingleChildWithIntData(meaning))
    }
    case _ => gapMeaning(InterpretationGap.ExpectedSingleChildWithIntData(meaning))
  }
}

def getSingularChild(meaning: Meaning): Meaning = {
  meaning.children match {
    case child::Nil => child
    case _ => gapMeaning(InterpretationGap.ExpectedSingleChild(meaning))
  }
}

object foundationEvaluators {
  val use = ExternalNodeReference("com.opelan:foundation", 0, 0)
  val quote = ExternalNodeReference("com.opelan:foundation", 0, 1)
}
