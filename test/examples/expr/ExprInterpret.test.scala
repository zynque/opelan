package opelan.examples.expr

import opelan.examples.{exprSampleDoc, languageFromDef}
import opelan.foundation.document._
import opelan.foundation.document.store._
import opelan.foundation.document.typed._
import opelan.foundation.interpreter._
import opelan.foundation.langdef.defRuntimeCache
import opelan.foundation.langdef.doc.{docImportsRef, docTitleRef}

// The interpretation path (PLAN, step 2): working documents evaluate
// through the interpreter — registered versionless in the runtime
// cache, their construct refs chasing import entries into the expr
// lang doc, whose defs decode to Types for real.
class ExprInterpretSuite extends munit.FunSuite {

  private val lang = languageFromDef(decodedExprDef)
  private val url = "opelan:docs/expr-working"

  private def interpretDoc(doc: Document[NodeData]): Meaning =
    interpretAt(doc, contentId(doc)
      .getOrElse(fail("typed doc has no content")))

  private def interpretAt(doc: Document[NodeData], nodeId: Int): Meaning = {
    val (store, _) = Store.empty.put(exprTypeRef.documentUrl, exprDoc)
    val cache = defRuntimeCache(store)
    cache.putWorking(url, doc)
    interpret(ExternalNodeReference(url, workingVersion, nodeId),
      evalPerspective, cache)
  }

  private def interpretText(text: String): Meaning =
    interpretDoc(makeTyped(exprTypeRef,
      NodeData.applyRef(docTitleRef),
      NodeData.applyRef(docImportsRef),
      NodeData.StringData("test"),
      lang.parse(text).getOrElse(fail(s"no parse: $text"))))

  test("the sample document evaluates through the interpreter") {
    assertEquals(interpretDoc(exprSampleDoc).data,
      NodeData.IntData(4): NodeData)
  }

  test("arithmetic natives evaluate under the seeded anchors") {
    // Division always floats — `8 / 2` is 4.0, so the sum is too.
    assertEquals(interpretText("(2 * 3) + (8 / 2)").data,
      NodeData.FloatData(10.0): NodeData)
    assertEquals(interpretText("-5 + 3").data,
      NodeData.IntData(-2): NodeData)
    assertEquals(interpretText("4 * 1.2").data,
      NodeData.FloatData(4.8): NodeData)
  }

  test("unparsable content evaluates to a gap meaning, not a throw") {
    assert(interpretText("1 +").data.isInstanceOf[NodeData.GapData])
  }

  // A `use:` leaf is a transparent indirection — its meaning is the
  // target's own fold (the sheet's `ref` projection relies on this).
  // Post-order ids: the literal is node 0, the use leaf node 1.
  test("use refs evaluate through the document") {
    val doc = buildDocument(DetachedNode(
      NodeData.applyRef(exprTerms("*")), List(
        DetachedNode.leaf(NodeData.IntData(5)),
        DetachedNode.leaf(NodeData.useRef(0)))))
    assertEquals(interpretAt(doc, doc.rootId).data, NodeData.IntData(25): NodeData)
  }

  // A use cycle folds to a CyclicReference gap rather than diverging —
  // the use leaf (post-order node 0) names itself.
  test("a use cycle gaps") {
    val doc = buildDocument(DetachedNode(
      NodeData.applyRef(exprTerms("*")), List(
        DetachedNode.leaf(NodeData.useRef(0)),
        DetachedNode.leaf(NodeData.IntData(3)))))
    assert(interpretAt(doc, doc.rootId).data.isInstanceOf[NodeData.GapData])
  }

  // An apply-ref anchored at a non-definition — `ref:N` naming a
  // literal — is a malformed application: an ExpectedDefinition gap,
  // Never Broken (the old engine's kind-agnostic chase is gone).
  test("an apply-ref to a non-definition gaps") {
    assert(interpretText("ref:1 + 1").data.isInstanceOf[NodeData.GapData])
  }
}
