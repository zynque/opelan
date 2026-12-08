package opelan.foundation.interpreter

import opelan.foundation.document.Detached
import opelan.foundation.document.DetachedNode
import opelan.foundation.document.Document
import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference
import opelan.foundation.document.buildDocument
import opelan.foundation.document.store.Store

import scala.collection.mutable

val foundationUrl = "opelan:foundation"
val addDefId = 0
val intDefId = 1
val evalDefId = 2
val addDefRef = ExternalNodeReference(foundationUrl, 0, addDefId)
val intDefRef = ExternalNodeReference(foundationUrl, 0, intDefId)
val evalDefRef = ExternalNodeReference(foundationUrl, 0, evalDefId)

// The eval perspective: the meaning of an expression is the evaluated term
// tree itself, so run is the identity projection — the fold already produced
// the answer.
val evalPerspective: Perspective[Meaning] = new Perspective {
  val id = evalDefRef
  def run(meaning: Meaning): Meaning = meaning
  def compiled(ref: ExternalNodeReference) = ???
}

// A minimal foundational vocabulary: `int` and `add`. Foundational types are
// seeded into the foundation's referents cache — they never decode through
// typePerspective. `add` is a native def: its eval implementation is bound code
// on the Referent rather than an open term in Type.meanings.
val intType = Type(Shape.Product(Nil), intDefRef, Map.empty)

val addInterpreter = new NodeInterpreter {
  def interpret(ref: ExternalNodeReference, children: List[Meaning]): Meaning = {
    val operands = children.map(_.data).collect { case NodeData.IntData(n) => n }
    DetachedNode.leaf(NodeData.IntData(operands.sum))
  }
}

val addType = Type(Shape.Product(List(intDefRef, intDefRef)), addDefRef, Map.empty)

// A stub document for the foundation: referents are seeded, so its nodes are
// never actually read — it exists so foundational refs have a home.
val foundationDocument: Document[NodeData] =
  buildDocument(Detached.n(Detached.s("foundation"), Detached.sl("add"), Detached.sl("int"), Detached.sl("eval")))

// A runtime with the foundation seeded: resolution of `add`/`int` hits the
// pre-populated referents and never decodes a document.
def seededRuntimeCache(store: Store): RuntimeCache = {
  val cache = RuntimeCache(store)
  cache.documentCaches((foundationUrl, 0)) =
    RuntimeDocumentCache(foundationUrl, 0, foundationDocument,
      referents = mutable.Map(
        addDefId -> Referent.Native(addType, Map(evalDefRef -> addInterpreter)),
        intDefId -> Referent.Native(intType, Map.empty)))
  cache
}
