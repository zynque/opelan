package opelan.foundation.langdef

import opelan.foundation.document.{DetachedNode, ExternalNodeReference,
  NodeData, NodeDataText, Document}
import opelan.foundation.document.store.Store
import opelan.foundation.interpreter._
import opelan.foundation.means.engine.{evalView, valueText}
import opelan.foundation.native.seededRuntimeCache
import opelan.foundation.view.ViewTree._

// The step-1 dual-run (PLAN, the interpretation path): the eval pane
// shows the means engine's result beside the interpreter's — the old
// engine the comparison oracle, the new machine resolving constructs
// through seeded natives until def decode lands (step 2).
def dualEvalView(
    reading: RuleReading,
    termName: ExternalNodeReference => Option[String],
    store: Store,
    nativeSeeds: Map[String, Map[Int, Referent]])(
    doc: Document[NodeData], id: Int,
    docUrl: Option[String]): DetachedNode[NodeData] = {
  val cache = seededRuntimeCache(store, nativeSeeds)
  // The shown document is live and unversioned: registered under the
  // working slot so its nodes address like any document's.
  val url = docUrl.getOrElse("opelan:working/unnamed")
  cache.putWorking(url, doc)
  val interpreted = interpret(
    ExternalNodeReference(url, workingVersion, id), evalPerspective, cache)
  block(
    evalView(reading.semantics, reading.terms, termName)(doc, id),
    from(id, interpretedResult(interpreted)))
}

// The second line of the pair — a value's text or the gap the new
// machine stopped at, labeled so the two reads stay distinguishable.
private def interpretedResult(meaning: Meaning): DetachedNode[NodeData] =
  meaning match {
    case DetachedNode(NodeData.GapData(text), Nil) =>
      gap(s"interpret: $text")
    case _ => txt(s"interpret: ${meaningText(meaning)}")
  }

// A closed meaning's text form — leaf data as a value, a node as a
// compact application — until a print perspective exists.
private def meaningText(meaning: Meaning): String = meaning.data match {
  case data if meaning.children.isEmpty => valueText(data)
  case data => meaning.children.map(meaningText)
      .mkString(s"${NodeDataText.show(data)}(", ", ", ")")
}
