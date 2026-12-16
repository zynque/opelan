package opelan.examples.expr

import opelan.examples.{exprSampleDoc, languageForDoc, languageFromDef}
import opelan.foundation.document._
import opelan.foundation.document.store._
import opelan.foundation.document.typed._
import opelan.foundation.document.Detached._
import opelan.foundation.language.applyDocText
import opelan.foundation.means.print.{leafText, printWith}
import opelan.foundation.view.ViewTree

class ExprSuite extends munit.FunSuite {

  // The language the seed document reads back — decodedExprDef
  // interpreted, exactly what a stored lang: expression resolves to.
  // `seeded` gives its interpretation runtime the expr lang document.
  private lazy val lang = languageFromDef(decodedExprDef, seeded)
  private val seeded =
    Store.empty.put(exprTypeRef.documentUrl, exprDoc)._1
  private def langFor(d: Document[NodeData]) = languageForDoc(d, seeded)

  private def parse(input: String): DetachedNode[NodeData] =
    lang.parse(input).getOrElse(fail(s"no parse: $input"))

  // The derived printer over the parsed tree (printViewWith's string
  // sibling — the same rule set and tiers drive the document's `print`
  // view).
  private def printExpr(text: String): String =
    printWith(exprReading.rules, exprTag, leafText)(parse(text))

  test("print uses minimal parentheses") {
    assertEquals(printExpr("1 + 2 - (3 - 4)"), "1 + 2 - (3 - 4)")
    assertEquals(printExpr("1 - 2 - 3"), "1 - 2 - 3")
    assertEquals(printExpr("1 + (2 + 3)"), "1 + (2 + 3)")
    assertEquals(printExpr("42"), "42")
    assertEquals(printExpr(""), "?")
    assertEquals(printExpr("1 + foo"), "1 + foo")
  }

  test("print respects * and / precedence") {
    assertEquals(printExpr("2 + 3 * 4"), "2 + 3 * 4")
    assertEquals(printExpr("(2 + 3) * 4"), "(2 + 3) * 4")
    assertEquals(printExpr("8 * 2 / (4 * 1)"), "8 * 2 / (4 * 1)")
    assertEquals(printExpr("1.5 * 2"), "1.5 * 2")
    assertEquals(printExpr("ref:9"), "ref:9")
  }

  test("a node no rule claims displays as leaf text") {
    assertEquals(
      printWith(exprReading.rules, exprTag, leafText)(sl("hello")), "hello")
  }

  test("the seeded language evaluates a typed document's content") {
    val doc = exprSampleDoc
    assert(languageForDoc(doc, seeded).isDefined)
    assertEquals(
      lang.render("eval", doc).map(ViewTree.flatten),
      Right("4"))
    assertEquals(
      lang.render("print", doc).map(ViewTree.flatten),
      Right("1 + 2 - (3 - 4)"))
  }

  test("rendered views keep gaps as gap nodes") {
    val doc = applyDocText(exprSampleDoc, langFor, "1 + abc").toOption.get
    assertEquals(
      gaps(lang.render("eval", doc).toOption.get),
      List("abc"))
    assertEquals(
      gaps(lang.render("print", doc).toOption.get), List("abc"))
  }

  test("view trees tag emitted pieces with their source nodes") {
    val doc = exprSampleDoc
    val cid = contentId(doc).get
    assertEquals(
      lang.render("eval", doc),
      Right(ViewTree.from(cid, ViewTree.txt("4"))))
    // A gap blocking eval shows at the content node.
    val gappy = applyDocText(exprSampleDoc, langFor, "1 + abc").toOption.get
    val gcid = contentId(gappy).get
    assertEquals(
      lang.render("eval", gappy),
      Right(ViewTree.from(gcid, ViewTree.gap("abc"))))
  }

  test("the derived print view prints text the rules read back") {
    // printViewWith derives minimal-parentheses printing from the rule
    // set; each input's flattened view is its own display.
    val expected = List(
      "1 + 2 - 3"   -> "1 + 2 - 3",
      "(1 + 2) * 3" -> "(1 + 2) * 3",
      "1.5 * 2"     -> "1.5 * 2",
      "ref:3 + 1"   -> "ref:3 + 1",
      "-4 + 5"      -> "-4 + 5",
      "1 - 2 - 3"   -> "1 - 2 - 3",
      "1 + (2 - 3)" -> "1 + (2 - 3)",
      "1 + abc"     -> "1 + abc",
      "1 +"         -> "1 + ?",
      "(1 2)"       -> "(1 2)",
      "abc"         -> "abc",
      "8 / 4 / 2"   -> "8 / 4 / 2")
    expected.foreach { case (t, printed) =>
      val doc =
        applyDocText(exprSampleDoc, langFor, t).toOption.get
      assertEquals(
        lang.render("print", doc).map(ViewTree.flatten),
        Right(printed), s"print: $t")
    }
  }

  private def gaps(t: DetachedNode[NodeData]): List[String] =
    (t.data match {
      case NodeData.GapData(text) => List(text)
      case _                    => Nil
    }) ++ t.children.flatMap(gaps)

  test("the language reports documents without expression content") {
    val raw = beginDocument(s("root"))
    assert(lang.render("eval", raw).isLeft)
  }
}
