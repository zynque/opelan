package opelan.foundation.langdef

import opelan.foundation.document.{DetachedNode, ExternalNodeReference,
  NodeData, NodeDataText, valueText, Document}
import opelan.foundation.document.store.Store
import opelan.foundation.interpreter._
import opelan.foundation.view.ViewTree._

// The "eval" view: a document's content interpreted under the eval
// perspective (PLAN, the interpretation path) — the def docs its
// constructs apply decode to Types through the runtime cache, the
// seeded natives compute. The shown document is live and unversioned:
// registered under the working slot so its nodes address like any
// document's.
def evalView(
    store: Store,
    nativeSeeds: Map[String, Map[Int, Referent]])(
    doc: Document[NodeData], id: Int,
    docUrl: Option[String]): DetachedNode[NodeData] = {
  val cache = defRuntimeCache(store, nativeSeeds)
  cache.putWorking(docUrl.getOrElse("opelan:working/unnamed"), doc)
  from(id, resultView(interpret(
    ExternalNodeReference(docUrl.getOrElse("opelan:working/unnamed"),
      workingVersion, id), evalPerspective, cache)))
}

// A value's text or the gap interpretation stopped at.
private def resultView(meaning: Meaning): DetachedNode[NodeData] =
  meaning match {
    case DetachedNode(NodeData.GapData(text), Nil) => gap(text)
    case _ => txt(meaningText(meaning))
  }

// A closed meaning's text form — leaf data as a value, a node as a
// compact application — until a print perspective exists.
def meaningText(meaning: Meaning): String = meaning.data match {
  case data if meaning.children.isEmpty => valueText(data)
  case data => meaning.children.map(meaningText)
      .mkString(s"${NodeDataText.show(data)}(", ", ", ")")
}
