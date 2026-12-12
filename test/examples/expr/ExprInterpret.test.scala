package opelan.examples.expr

import opelan.examples.{exprSampleDoc, languageFromDef}
import opelan.foundation.document._
import opelan.foundation.document.store._
import opelan.foundation.document.typed._
import opelan.foundation.interpreter._
import opelan.foundation.langdef.doc.{docImportsRef, docTitleRef}
import opelan.foundation.native.seededRuntimeCache

// The step-1 dual-run path (PLAN, the interpretation path): working
// documents evaluate through the interpreter — registered versionless
// in the runtime cache, their construct refs chasing import entries
// into the expr lang doc, whose anchors the seeded natives resolve.
class ExprInterpretSuite extends munit.FunSuite {

  private val lang = languageFromDef(decodedExprDef)
  private val url = "opelan:docs/expr-working"

  private def interpretDoc(doc: Document[NodeData]): Meaning = {
    val (store, _) = Store.empty.put(exprTypeRef.documentUrl, exprDoc)
    val cache = seededRuntimeCache(store, exprNativeSeeds)
    cache.putWorking(url, doc)
    interpret(
      ExternalNodeReference(url, workingVersion,
        contentId(doc).getOrElse(fail("typed doc has no content"))),
      evalPerspective, cache)
  }

  private def interpretText(text: String): Meaning =
    interpretDoc(makeTyped(exprTypeRef,
      NodeData.ExternalNodeRef(docTitleRef),
      NodeData.ExternalNodeRef(docImportsRef),
      NodeData.StringData("test"),
      lang.parse(text).getOrElse(fail(s"no parse: $text"))))

  test("the sample document evaluates through the interpreter") {
    assertEquals(interpretDoc(exprSampleDoc).data,
      NodeData.IntData(4): NodeData)
  }

  test("arithmetic natives evaluate under the seeded anchors") {
    assertEquals(interpretText("(2 * 3) + (8 / 2)").data,
      NodeData.IntData(10): NodeData)
    assertEquals(interpretText("-5 + 3").data,
      NodeData.IntData(-2): NodeData)
  }

  test("unparsable content evaluates to a gap meaning, not a throw") {
    assert(interpretText("1 +").data.isInstanceOf[NodeData.GapData])
  }
}
