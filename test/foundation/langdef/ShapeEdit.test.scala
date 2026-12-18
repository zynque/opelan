package opelan.foundation.langdef

import opelan.examples.expr.{decodedExprDef, exprDoc, exprTypeRef}
import opelan.examples.markdown.MarkdownLanguage
import opelan.examples.sheet.SheetLanguage
import opelan.examples.{exprSampleDoc, languageFromDef}
import opelan.foundation.document._
import opelan.foundation.document.store._
import opelan.foundation.document.typed._
import opelan.foundation.interpreter._
import opelan.foundation.langdef.doc.{docImportsRef, docTitleRef}
import opelan.foundation.view.ViewTree

// The shape-derived universal editor (PLAN, step 3): a document's
// content rendered as structured fields by each node's Type, edited
// through `shape:`-namespaced document ops — no language required.
class ShapeEditSuite extends munit.FunSuite {

  private val url = "opelan:docs/expr-working"
  private val lang = languageFromDef(decodedExprDef)

  private def store: Store =
    Store.empty.put(exprTypeRef.documentUrl, exprDoc)._1

  private def typedDoc(text: String): Document[NodeData] =
    makeTyped(exprTypeRef,
      NodeData.applyRef(docTitleRef),
      NodeData.applyRef(docImportsRef),
      NodeData.StringData("test"),
      lang.parse(text).getOrElse(fail(s"no parse: $text")))

  private def viewOf(doc: Document[NodeData]): DetachedNode[NodeData] =
    shapeEditView(store)(doc, contentId(doc).get, Some(url))

  private def tagOf(t: DetachedNode[NodeData]): Option[String] =
    t.data match {
      case NodeData.StringData(s) => Some(s)
      case _                      => None
    }

  private def countTag(t: DetachedNode[NodeData], tag: String): Int =
    (if (tagOf(t).contains(tag)) 1 else 0) +
      t.children.map(countTag(_, tag)).sum

  private def tagsIn(t: DetachedNode[NodeData]): Set[String] =
    tagOf(t).toSet ++ t.children.flatMap(tagsIn)

  test("a product renders a named grid of slot editors") {
    val tree = viewOf(typedDoc("1 + 2"))
    // `1 + 2` applies the `a + b` def — a 2-slot Product: a heading
    // naming the construct, a grid of two field rows, each an `input`
    // over the literal child. Unconstrained slots are `any` — no
    // label column for those.
    assertEquals(flatten(tree), "+\n1\n2")
    assertEquals(countTag(tree, "input"), 2)
    assert(tagsIn(tree).contains("heading"))
    assert(tagsIn(tree).contains("grid"))
  }

  test("a nested application nests product editors") {
    val tree = viewOf(typedDoc("1 + 2 * 3"))
    // `2 * 3` is itself a product — its own grid inside the `+` slot.
    assertEquals(countTag(tree, "grid"), 2)
    assertEquals(countTag(tree, "input"), 3)
  }

  test("missing slots render gaps with insert affordances") {
    val doc = buildDocument(DetachedNode(
      NodeData.applyRef(ExternalNodeReference(
        exprTypeRef.documentUrl, 0, 65)),
      List(DetachedNode.leaf(NodeData.IntData(1)))))
    val tree = shapeEditView(store)(doc, doc.rootId, None)
    assert(tagsIn(tree).exists(_.startsWith("action:shape:insert|")))
    assertEquals(flatten(tree).count(_ == '?'), 1)
  }

  test("shape:insert adds a gap child at the slot") {
    val doc = typedDoc("1 + 2")
    val cid = contentId(doc).get
    val updated = shapeAction(doc, cid, "shape:insert|1")
      .getOrElse(fail("no action"))
    assertEquals(updated.childrenOf(cid).length, 3)
    assertEquals(updated.getNode(updated.childrenOf(cid)(1)).map(_.data),
      Some(NodeData.GapData(""): NodeData))
  }

  test("shape:remove and shape:up/down edit the child list") {
    val doc = typedDoc("1 + 2")
    val cid = contentId(doc).get
    val List(a, b) = doc.childrenOf(cid)
    val moved = shapeAction(doc, a, "shape:down")
      .getOrElse(fail("no move"))
    assertEquals(moved.childrenOf(cid), List(b, a))
    val cut = shapeAction(doc, b, "shape:remove")
      .getOrElse(fail("no remove"))
    assertEquals(cut.childrenOf(cid), List(a))
  }

  test("shape:choose rewrites the node's head to the variant ref") {
    val doc = typedDoc("1 + 2")
    val cid = contentId(doc).get
    val variant = ExternalNodeReference("opelan:docs/x", 3, 9)
    val updated = shapeAction(doc, cid,
      s"shape:choose|${variant.documentUrl}@${variant.documentVersionId}#${variant.nodeId}")
      .getOrElse(fail("no choose"))
    assertEquals(updated.getNode(cid).map(_.data),
      Some(NodeData.applyRef(variant): NodeData))
  }

  test("sheet and markdown universal views show term names instead of node ids") {
    val fullStore = store
      .put(SheetLanguage.typeRef.documentUrl, SheetLanguage.langDoc)._1
      .put(MarkdownLanguage.typeRef.documentUrl, MarkdownLanguage.langDoc)._1

    val sheetDoc = SheetLanguage.sampleDoc
    val sheetText = flatten(shapeEditView(fullStore)(
      sheetDoc, contentId(sheetDoc).get, None))
    assert(!sheetText.contains("&"), s"raw ref leaked in sheet view:\n$sheetText")
    assert(sheetText.contains("sheet"))
    assert(sheetText.contains("hrow"))
    assert(sheetText.contains("ref"))
    assert(sheetText.contains("column"))

    val mdDoc = MarkdownLanguage.sampleDoc
    val mdText = flatten(shapeEditView(fullStore)(
      mdDoc, contentId(mdDoc).get, None))
    assert(!mdText.contains("&"), s"raw ref leaked in markdown view:\n$mdText")
    assert(mdText.contains("markdown"))
    assert(mdText.contains("list"))
    assert(mdText.contains("runs"))
    assert(mdText.contains("bold"))
  }

  private def flatten(t: DetachedNode[NodeData]): String =
    ViewTree.flatten(t)
}
