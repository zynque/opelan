package opelan.foundation

import opelan.foundation.document.NodeData.ExternalNodeRef
import opelan.foundation.document.Document
import opelan.foundation.document.NodeData
import opelan.foundation.document.store.Store
import opelan.foundation.document.DetachedNode
import opelan.foundation.document.Node
import opelan.foundation.document.NodeData.InternalNodeRef
import opelan.foundation.document.ExternalNodeReference

import scala.collection.mutable.Map

// Currently unused, hand-written conception of core concepts

enum Shape {
  case Product(types: List[ExternalNodeRef])
  case Sum
  case ListOf(element: ExternalNodeRef)
}

case class Meaning(tree: DetachedNode[NodeData])

trait NodeInterpreter {
  def interpret(children: List[Meaning]): Meaning
}

trait Type {
  val shape: Shape
  def interpreters: Map[Int, NodeInterpreter]
}

enum InterpretationGap {
  case MissingNode(ref: ExternalNodeReference)
  case MissingPerspective(ref: ExternalNodeReference, perspectiveId: Int)
  case ExpectedReference(ref: ExternalNodeReference)
}

def runtimeInterpret(ref: ExternalNodeReference,
              perspectiveId: Int,
              gapHandler: InterpretationGap => Meaning,
              cache: RuntimeCache): Meaning =
  cache.meanings.getOrElseUpdate((ref, perspectiveId), interpret(ref, perspectiveId, gapHandler, cache))

def interpret(ref: ExternalNodeReference,
              perspectiveId: Int,
              gapHandler: InterpretationGap => Meaning,
              cache: RuntimeCache): Meaning = {
  val documentCache = cache.documentCaches(ref.documentUrl, ref.documentVersionId)
  runtimeInterpretInDocument(ref.nodeId, perspectiveId, gapHandler, documentCache, cache)
}

def runtimeInterpretInDocument(nodeId: Int,
                        perspectiveId: Int, 
                        gapHandler: InterpretationGap => Meaning, 
                        documentCache: RuntimeDocumentCache, 
                        cache: RuntimeCache): Meaning = {
  documentCache.meanings.getOrElseUpdate(
    (nodeId, perspectiveId), interpretInDocument(nodeId, perspectiveId, gapHandler, documentCache, cache))
  // TODO: apply to (global) cache
}

def interpretInDocument(nodeId: Int,
                        perspectiveId: Int, 
                        gapHandler: InterpretationGap => Meaning, 
                        documentCache: RuntimeDocumentCache, 
                        cache: RuntimeCache): Meaning = {
  inline def interpretChild(childId: Int): Meaning =
    runtimeInterpretInDocument(childId, perspectiveId, gapHandler, documentCache, cache)
  
  val gapOrResult = for {
    interpreter <- getInterpreter(nodeId, perspectiveId, gapHandler, documentCache, cache)
    interpretedChildren = documentCache.document.childrenOf(nodeId).map(interpretChild)
    interpretation = interpreter.interpret(interpretedChildren)
  } yield interpretation

  gapOrResult.merge
}

def getInterpreter(nodeId: Int,
                   perspectiveId: Int,
                   gapHandler: InterpretationGap => Meaning,
                   documentCache: RuntimeDocumentCache,
                   cache: RuntimeCache): Either[Meaning, NodeInterpreter] = {

  documentCache.document.getNode(nodeId) match {
    case Some(node) =>
      node.data match {
        case InternalNodeRef(referencedId) => getInterpreter(referencedId, perspectiveId, gapHandler, documentCache, cache)
        case ExternalNodeRef(ref) => ??? // what if it's meaning denotes a type?
        case _ => Left(gapHandler(
          InterpretationGap.ExpectedReference(
            ExternalNodeReference(documentCache.documentUrl, documentCache.documentVersionId, nodeId))))
      }
    case None => Left(gapHandler(
      InterpretationGap.MissingNode(
        ExternalNodeReference(documentCache.documentUrl, documentCache.documentVersionId, nodeId))))
  }

}

// -- 

case class RuntimeDocumentCache(
  documentUrl: String,
  documentVersionId: Int,
  document: Document[NodeData],
  types: Map[Int, Type],
  meanings: Map[(Int, Int), Meaning]
)

case class RuntimeCache(
  types: Map[ExternalNodeReference, Type],
  meanings: Map[(ExternalNodeReference, Int), Meaning],
  documentCaches: Map[(String, Int), RuntimeDocumentCache]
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
