package opelan.foundation.langdef

import opelan.foundation.document.{
  DetachedNode, Document, ExternalNodeReference, NodeData, buildDocument}
import opelan.foundation.document.store.Store
import opelan.foundation.document.Detached.sl
import opelan.foundation.interpreter._
import opelan.foundation.native.foundationDefs
import opelan.foundation.means.lexicalTermNames
import opelan.foundation.native.{checkedDiv, numsDef}

// The runtime composition the def decode needs: the seeded type
// perspective, plus document caches for the foundation's other
// address tables — the placeholder registry, and the arithmetic and
// lexical urls stored documents actually reference. Each is a stub
// document whose referents are pre-seeded, so its nodes are never
// read — the same treatment the foundation doc itself gets
// (native/Foundation.scala).
def defRuntimeCache(
    store: Store,
    nativeSeeds: Map[String, Map[Int, Referent]] = Map.empty)
    : RuntimeCache = {
  val cache = opelan.foundation.native.seededRuntimeCache(
    store, nativeSeeds, defTypePerspective)
  cache.documentCaches((placeholderUrl, 0)) = RuntimeDocumentCache(
    placeholderUrl, 0, placeholderDoc,
    referents = mutableMap(placeholderReferents))
  cache.documentCaches((arithmeticUrl, 0)) = RuntimeDocumentCache(
    arithmeticUrl, 0, namedDoc("foundation: arithmetic",
      foundationDefs.map(_.name)),
    referents = mutableMap(arithmeticReferents))
  cache.documentCaches((lexicalUrl, 0)) = RuntimeDocumentCache(
    lexicalUrl, 0, namedDoc("foundation: lexical", lexicalTermNames),
    referents = mutableMap(lexicalReferents))
  cache
}

private val arithmeticUrl = "opelan:foundation/arithmetic"
private val lexicalUrl = "opelan:foundation/lexical"

// The arithmetic table's ops — the interpreter's numsDef impls keyed
// to the urls documents store (means' address table, append-only).
private val arithmeticReferents: Map[Int, Referent] = {
  val impls: Map[String, (List[Int] => Int, List[Double] => Double)] = Map(
    "add" -> ((_.sum), (_.sum)),
    "sub" -> ((_.reduce(_ - _)), (_.reduce(_ - _))),
    "mul" -> ((_.product), (_.product)),
    "div" -> ((_.reduce(_ / _)), checkedDiv),
    "neg" -> ((xs => -xs.head), (xs => -xs.head)))
  foundationDefs.flatMap(d =>
    impls.get(d.name).map { case (fi, fd) => numsDef(
      d.ref, fi, fd, arity = d.arity, alwaysFloat = d.name == "div") })
    .toMap
}

// Lexical terms anchor where-constraint types — Any-typed natives
// whose seeded type-meaning reassembles a node to its own ref.
private val lexicalReferents: Map[Int, Referent] =
  lexicalTermNames.zipWithIndex.map { case (name, i) =>
    val ref = ExternalNodeReference(lexicalUrl, 0, i + 1)
    ref.nodeId -> Referent.Native(Type(Shape.Any, ref, Map.empty),
      Map(typePerspectiveRef -> typeProjection(ref)))
  }.toMap

// A browsable stub: a title plus name leaves — anchored(i + 1) means
// node 0 is a spacer (post-order numbering, root last), matching the
// anchor tables both registries use.
private def namedDoc(
    title: String, names: List[String]): Document[NodeData] =
  buildDocument(DetachedNode(NodeData.StringData(title),
    sl("") +: names.map(sl)))

private def mutableMap[A, B](m: Map[A, B]) =
  scala.collection.mutable.Map(m.toSeq*)
