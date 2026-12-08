package opelan.foundation.interpreter

import opelan.foundation.document.Detached._
import opelan.foundation.document.DetachedNode
import opelan.foundation.document.Document
import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference
import opelan.foundation.document.buildDocument
import opelan.foundation.document.store.Store
import opelan.foundation.native.{addDefRef, seededRuntimeCache}

class InterpretSuite extends munit.FunSuite {

  val expressionUrl = "opelan:docs/expr"

  def evaluate(doc: Document[NodeData], nodeId: Int): Meaning = {
    val (store, version) = Store.empty.put(expressionUrl, doc)
    val cache = seededRuntimeCache(store)
    interpret(ExternalNodeReference(expressionUrl, version, nodeId), evalPerspective, cache)
  }

  test("add of int literals via inline external ref") {
    val doc = buildDocument(n(er(addDefRef), il(1), il(2)))
    assertEquals(evaluate(doc, doc.rootId), DetachedNode.leaf(NodeData.IntData(3): NodeData))
  }

  test("add of int literals via an internal ref to an import entry") {
    // post-order ids: 0 = i(1), 1 = i(2), 2 = the use, 3 = the import entry, 4 = root
    val doc = buildDocument(n(s("expr"),
      n(NodeData.InternalNodeRef(3), il(1), il(2)),
      DetachedNode.leaf(NodeData.Import(addDefRef))))
    assertEquals(evaluate(doc, 2), DetachedNode.leaf(NodeData.IntData(3): NodeData))
  }

  test("nested add evaluates bottom-up") {
    val doc = buildDocument(n(er(addDefRef), n(er(addDefRef), il(1), il(2)), il(3)))
    assertEquals(evaluate(doc, doc.rootId), DetachedNode.leaf(NodeData.IntData(6): NodeData))
  }

  test("a leaf node is its own meaning") {
    val doc = buildDocument(n(s("expr"), il(42)))
    assertEquals(evaluate(doc, 0), DetachedNode.leaf(NodeData.IntData(42): NodeData))
  }

  test("unresolvable refs produce gap meanings, not exceptions") {
    val missingDef = ExternalNodeReference(foundationUrl, 0, 99)
    val doc = buildDocument(n(er(missingDef), il(1)))
    assert(evaluate(doc, doc.rootId).data.isInstanceOf[NodeData.GapData])

    val missingDoc = ExternalNodeReference("opelan:docs/nowhere", 0, 0)
    val doc2 = buildDocument(n(er(missingDoc), il(1)))
    assert(evaluate(doc2, doc2.rootId).data.isInstanceOf[NodeData.GapData])
  }
}
