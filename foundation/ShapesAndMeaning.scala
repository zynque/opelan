package opelan.foundation

import opelan.foundation.document.NodeData.ExternalNodeRef
import opelan.foundation.document.Document
import opelan.foundation.document.NodeData
import opelan.foundation.document.store.Store
import opelan.foundation.document.DetachedNode
import opelan.foundation.document.Detached
import opelan.foundation.document.Node
import opelan.foundation.document.NodeData.InternalNodeRef
import opelan.foundation.document.ExternalNodeReference

import scala.collection.mutable

// Currently unused, hand-written conception of core concepts

enum Shape {
  case Product(types: List[ExternalNodeRef])
  case Sum
  case ListOf(element: ExternalNodeRef)
}

type Meaning = DetachedNode[NodeData]

// Temporary placeholder for malformed definitions
case class BadDefinition(message: String)

enum InterpretationGap {
  case MissingNode(ref: ExternalNodeReference)
  case MissingPerspective(ref: ExternalNodeReference, perspectiveId: Int)
  case ExpectedReference(ref: ExternalNodeReference)
  case BadTypeDefinition(ref: ExternalNodeReference, defn: BadDefinition)
  case MissingDocument(documentUrl: String)
}

enum NodeInterpretation {
  case Type(shape: Shape, interpreters: Map[Int, NodeInterpreter])
  case Value(meaning: Meaning)
  case Gap(gap: InterpretationGap)
}

trait NodeInterpreter {
  def interpret(ref: ExternalNodeReference, children: List[Meaning]): Meaning
}

// TODO: gapHandler probably won't need to be a parameter because gaps will
//       be represented as trees in a universal way
//       only the final Meaning -> T need differ in its presentation of gaps
def interpretRef(ref: ExternalNodeReference,
                 perspectiveId: Int,
                 gapHandler: InterpretationGap => Meaning,
                 cache: RuntimeCache): Meaning = {

  def interpret(): Meaning = {
    val documentCache = cache.documentCaches(ref.documentUrl, ref.documentVersionId)
    interpretRefInDocument(ref, perspectiveId, gapHandler, documentCache, cache)
  }
  
  cache.meanings.getOrElseUpdate((ref, perspectiveId), interpret())
}

def interpretRefInDocument(ref: ExternalNodeReference,
                        perspectiveId: Int, 
                        gapHandler: InterpretationGap => Meaning, 
                        documentCache: RuntimeDocumentCache, 
                        cache: RuntimeCache): Meaning = {

  inline def interpretChild(childId: Int): Meaning =
    interpretRefInDocument(ref.copy(nodeId = childId), perspectiveId, gapHandler, documentCache, cache)

  def interpret(): Meaning = {
    val interpretation = resolveNode(ref, perspectiveId, gapHandler, documentCache, cache)
    interpretation match {
      case NodeInterpretation.Type(shape, interpreters) =>
        val interpreter = interpreters.get(perspectiveId)
        interpreter match {
          case Some(interpreter) =>
            val interpretedChildren = documentCache.document.childrenOf(ref.nodeId).map(interpretChild)
            interpreter.interpret(ref, interpretedChildren)
          case None => gapHandler(InterpretationGap.MissingPerspective(ref, perspectiveId))
        }
      case NodeInterpretation.Value(meaning) => meaning
      case NodeInterpretation.Gap(gap) => gapHandler(gap)
    }
  }

  documentCache.meanings.getOrElseUpdate(
    (ref.nodeId, perspectiveId), interpret())

  // TODO: apply to (global) cache
}

def resolveNode(ref: ExternalNodeReference,
                perspectiveId: Int,
                gapHandler: InterpretationGap => Meaning,
                documentCache: RuntimeDocumentCache,
                cache: RuntimeCache): NodeInterpretation =
  documentCache.document.getNode(ref.nodeId) match {
    case Some(node) =>
      node.data match {
        case InternalNodeRef(referencedId) => resolveNode(ref.copy(nodeId = referencedId), perspectiveId, gapHandler, documentCache, cache)
        case ExternalNodeRef(ref) => resolveExternalRef(ref, perspectiveId, cache, gapHandler)
        case value => NodeInterpretation.Value(Detached.n(value))
      }
    case None =>
      NodeInterpretation.Gap(InterpretationGap.MissingNode(ref))
  }

def resolveExternalRef(ref: ExternalNodeReference, perspectiveId: Int, cache: RuntimeCache, gapHandler: InterpretationGap => Meaning): NodeInterpretation = {
  // Note: Foundational nodes are pre-populated in the cache

  def interpret(ref: ExternalNodeReference, perspectiveId: Int, cache: RuntimeCache): NodeInterpretation = {
    val documentCache = cache.documentCaches.get((ref.documentUrl, ref.documentVersionId))
    documentCache match {
      case Some(docCache) => resolveNode(ref, perspectiveId, gapHandler, docCache, cache)
      // TODO: pull from document store
      case None => NodeInterpretation.Gap(InterpretationGap.MissingDocument(ref.documentUrl))
    }
  }

  cache.interpretations.getOrElseUpdate(ref, interpret(ref, perspectiveId, cache))
}


// -- 

case class RuntimeDocumentCache(
  documentUrl: String,
  documentVersionId: Int,
  document: Document[NodeData],
  meanings: mutable.Map[(Int, Int), Meaning],
  interpretations: mutable.Map[(Int, Int), NodeInterpretation]
)

case class RuntimeCache(
  meanings: mutable.Map[(ExternalNodeReference, Int), Meaning],
  interpretations: mutable.Map[ExternalNodeReference, NodeInterpretation],
  documentCaches: mutable.Map[(String, Int), RuntimeDocumentCache]
)

trait Perspective[T] {
  def id: Int
  def run(meaning: Meaning): T
  def compiled(ref: ExternalNodeReference): Vector[T] => T
}

def interpret[T](ref: ExternalNodeReference, perspective: Perspective[T]): T = {
  // TODO: implement
  ???
}



