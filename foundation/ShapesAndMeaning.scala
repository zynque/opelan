package opelan.foundation

import opelan.foundation.document.Document
import opelan.foundation.document.DetachedNode
import opelan.foundation.document.NodeData
import opelan.foundation.document.NodeData.ExternalNodeRef
import opelan.foundation.document.NodeData.InternalNodeRef
import opelan.foundation.document.NodeData.GapData
import opelan.foundation.document.ExternalNodeReference
import opelan.foundation.document.store.Store

import scala.collection.mutable

// Currently unused, hand-written conception of core concepts

enum Shape {
  case Product(elements: List[ExternalNodeReference])
  case Sum(variants: List[ExternalNodeReference])
  case ListOf(element: ExternalNodeReference)
}

// TODO: use ExternalNodeReference instead of Int for perspective IDs
case class Type(shape: Shape, interpreters: Map[Int, NodeInterpreter])

type Meaning = DetachedNode[NodeData]

case class BadDefinition(message: String)

enum InterpretationGap {
  case MissingNode(ref: ExternalNodeReference)
  case MissingPerspective(ref: ExternalNodeReference, perspectiveId: Int)
  case BadTypeDefinition(ref: ExternalNodeReference, defn: BadDefinition)
  case MissingDocument(documentUrl: String)
  case CyclicReference(ref: ExternalNodeReference)
  case ExpectedDefinition(ref: ExternalNodeReference)
}

trait NodeInterpreter {
  def interpret(ref: ExternalNodeReference, children: List[Meaning]): Meaning
}

trait Perspective[T] {
  def id: Int
  def run(meaning: Meaning): T
  def compiled(ref: ExternalNodeReference): Vector[T] => T
}

// What a reference resolves to
enum Referent {
  case Definition(t: Type)
  case Gap(gap: InterpretationGap)
}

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
          case _ =>
            // we must interpret the node to get its referent
            val result = typePerspective.run(interpretRef(ref, typePerspective.id, visiting, cache))
            result match {
              case Right(typ) => Referent.Definition(typ)
              case Left(gap) => Referent.Gap(InterpretationGap.BadTypeDefinition(ref, gap))
            }
        }
    }
  }

  documentCache.referents.getOrElseUpdate(targetNodeId, dereference())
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

// The machine-owned meta-perspective: a definition node folded under it
// yields the Type it declares. All other perspectives are parameters from
// outside or calls authored inside clauses.
val typePerspective: Perspective[Either[BadDefinition, Type]] = new Perspective {
  val id = 0
  def run(meaning: Meaning): Either[BadDefinition, Type] = ??? // decode the type-vocabulary tree
  def compiled(ref: ExternalNodeReference) = ???
}

// Refs of the foundational definitional constructs, populated at bootstrap.
// In a fuller model a Type would know whether its construct is definitional,
// making this a property of the referent's type rather than a ref set.
val definitionalConstructs: Set[ExternalNodeReference] = Set.empty

// Gaps render uniformly at the tree level — a gap-bearing node — so this is
// one function, not a parameter. Per-perspective gap presentation is
// Perspective.run's job: the meaning carries the gap, the carrier styles it.
def gapMeaning(gap: InterpretationGap): Meaning =
  DetachedNode.leaf(GapData(gap.toString))

case class RuntimeDocumentCache(
  documentUrl: String,
  documentVersionId: Int,
  document: Document[NodeData],
  meanings: mutable.Map[(Int, Int), Meaning] = mutable.Map.empty,
  referents: mutable.Map[Int, Referent] = mutable.Map.empty)

// TODO: working documents have a url but no version — they need a separate
// cache lifecycle (document replaced, dirty-cone meanings evicted on edit).
// TODO: Cache a None to avoid repeatedly checking store for missing document?
case class RuntimeCache(
    var store: Store,
    documentCaches: mutable.Map[(String, Int), RuntimeDocumentCache] = mutable.Map.empty) {

  def getFromStore(ref: ExternalNodeReference): Option[RuntimeDocumentCache] =
    store.get(ref.documentUrl, ref.documentVersionId).map { document =>
      RuntimeDocumentCache(ref.documentUrl, ref.documentVersionId, document)
    }
  
  def documentCacheFor(ref: ExternalNodeReference): Option[RuntimeDocumentCache] =
    documentCaches.getOrElseMaybeUpdate((ref.documentUrl, ref.documentVersionId), getFromStore(ref))
}

extension [K, V](mutableMap: mutable.Map[K, V]) {
  def getOrElseMaybeUpdate(key: K, default: => Option[V]): Option[V] = {
    mutableMap.get(key) match {
      case Some(value) => Some(value)
      case None =>
        default match {
          case Some(value) => 
            mutableMap.update(key, value)
            Some(value)
          case None => None
        }
    }
  }
}
