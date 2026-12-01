package opelan.foundation

import opelan.foundation.document.NodeData.ExternalNodeRef
import opelan.foundation.document.Document
import opelan.foundation.document.NodeData
import opelan.foundation.document.store.Store
import opelan.foundation.document.DetachedNode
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

case class Meaning(tree: DetachedNode[NodeData])

trait NodeInterpreter {
  def interpret(ref: ExternalNodeReference, children: List[Meaning]): Meaning
}

trait Type {
  val shape: Shape
  def interpreters: Map[Int, NodeInterpreter]
}

enum InterpretationGap {
  case MissingNode(ref: ExternalNodeReference)
  case MissingPerspective(ref: ExternalNodeReference, perspectiveId: Int)
  case ExpectedReference(ref: ExternalNodeReference)
  case BadTypeDefinition(ref: ExternalNodeReference, defn: BadDefinition)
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
  runtimeInterpretInDocument(ref, perspectiveId, gapHandler, documentCache, cache)
}

def runtimeInterpretInDocument(ref: ExternalNodeReference,
                        perspectiveId: Int, 
                        gapHandler: InterpretationGap => Meaning, 
                        documentCache: RuntimeDocumentCache, 
                        cache: RuntimeCache): Meaning = {
  documentCache.meanings.getOrElseUpdate(
    (ref.nodeId, perspectiveId), interpretInDocument(ref, perspectiveId, gapHandler, documentCache, cache))
  // TODO: apply to (global) cache
}

def interpretInDocument(ref: ExternalNodeReference,
                        perspectiveId: Int, 
                        gapHandler: InterpretationGap => Meaning, 
                        documentCache: RuntimeDocumentCache, 
                        cache: RuntimeCache): Meaning = {
  inline def interpretChild(childId: Int): Meaning =
    runtimeInterpretInDocument(ref.copy(nodeId = childId), perspectiveId, gapHandler, documentCache, cache)
  
  val gapOrResult = for {
    interpreter <- getInterpreter(ref, perspectiveId, gapHandler, documentCache, cache)
    interpretedChildren = documentCache.document.childrenOf(ref.nodeId).map(interpretChild)
    interpretation = interpreter.interpret(ref, interpretedChildren)
  } yield interpretation

  gapOrResult.merge
}

def getInterpreter(ref: ExternalNodeReference,
                   perspectiveId: Int,
                   gapHandler: InterpretationGap => Meaning,
                   documentCache: RuntimeDocumentCache,
                   cache: RuntimeCache): Either[Meaning, NodeInterpreter] =
  documentCache.document.getNode(ref.nodeId) match {
    case Some(node) =>
      node.data match {
        case InternalNodeRef(referencedId) => getInterpreter(ref.copy(nodeId = referencedId), perspectiveId, gapHandler, documentCache, cache)
        case ExternalNodeRef(ref) =>
          for {
            t <- typeOfRef(ref, cache, gapHandler)
            i <- getInterpreterForType(ref, t, perspectiveId, gapHandler, documentCache, cache)
          } yield i
        case _ => Left(gapHandler(
          InterpretationGap.ExpectedReference(
            ExternalNodeReference(documentCache.documentUrl, documentCache.documentVersionId, ref.nodeId))))
      }
    case None => Left(gapHandler(
      InterpretationGap.MissingNode(
        ExternalNodeReference(documentCache.documentUrl, documentCache.documentVersionId, ref.nodeId))))
  }

def getInterpreterForType(ref: ExternalNodeReference, t: Type, perspectiveId: Int, gapHandler: InterpretationGap => Meaning, documentCache: RuntimeDocumentCache, cache: RuntimeCache): Either[Meaning, NodeInterpreter] = {
  t.interpreters.get(perspectiveId) match {
    case Some(interpreter) => Right(interpreter)
    case None => Left(gapHandler(InterpretationGap.MissingPerspective(ref, perspectiveId)))
  }
}

def typeOfRef(ref: ExternalNodeReference, cache: RuntimeCache, gapHandler: InterpretationGap => Meaning): Either[Meaning, Type] = {
  // Foundational types are pre-populated in the cache,
  // so if it is not found, it must be interpreted
  cache.types.getOrElseUpdate(ref, interpretType(ref, cache))
    .left.map(defn => gapHandler(InterpretationGap.BadTypeDefinition(ref, defn)))
}

def interpretType(ref: ExternalNodeReference, cache: RuntimeCache): Either[BadDefinition, Type] = {
  interpret(ref, typePerspective)
}

// -- 

case class RuntimeDocumentCache(
  documentUrl: String,
  documentVersionId: Int,
  document: Document[NodeData],
  types: mutable.Map[Int, Either[BadDefinition, Type]],
  meanings: mutable.Map[(Int, Int), Meaning]
)

case class RuntimeCache(
  types: mutable.Map[ExternalNodeReference, Either[BadDefinition, Type]],
  meanings: mutable.Map[(ExternalNodeReference, Int), Meaning],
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

// Temporary placeholder for malformed definitions
case class BadDefinition(message: String)

val typePerspective: Perspective[Either[BadDefinition, Type]] = new Perspective[Either[BadDefinition, Type]] {
  def id: Int = 1
  def run(meaning: Meaning): Either[BadDefinition, Type] = ???
  def compiled(ref: ExternalNodeReference): Vector[Either[BadDefinition, Type]] => Either[BadDefinition, Type] = ???
}

