package opelan.examples

import opelan.examples.sheet.{SheetLanguage, sheetDef}
import opelan.examples.expr.{
  decodedExprDef, exprDoc, exprReading, exprTypeRef}
import opelan.foundation.document._
import opelan.foundation.grammar.RuleName
import opelan.foundation.document.store._
import opelan.foundation.document.typed._
import opelan.foundation.langdef._
import opelan.foundation.langdef.doc._
import opelan.foundation.langdef.syntax._
import opelan.foundation.langdef.view._
import opelan.foundation.language.{InputSessions, TextSession}
import opelan.foundation.means.{Meaning, Pattern, Piece}
import opelan.foundation.means.engine.{foundationRefs, foundationalOf}
import opelan.foundation.means.text.{printPattern, printRule, readRuleOrGap}
import opelan.foundation.document.Detached._
import munit.FunSuite

// The def-doc format: encoding and reading must round-trip, and the
// seeded lang: docs (exprDoc / SheetLanguage.langDoc) must decode back
// to the in-memory defs they describe (plus the term identities the
// encoding assigns — withTermRefs).
class LangDefDocSuite extends FunSuite {

  // A meta construct, written inline (makeTyped imports it).
  private def meta(name: String): NodeData = er(metaRef(name).get)

  // A def stripped of document anchors — vocabulary refs, rule ids,
  // meaning references — so defs whose identities live in differently
  // numbered documents compare by content.
  private def unanchored(d: LanguageDef): LanguageDef =
    d.copy(
      vocabulary = d.vocabulary.map(t => t.copy(ref = None)),
      syntax = d.syntax.map(s => s.copy(rules = s.rules.map(set =>
        set.copy(rules = set.rules.map(r => r.copy(
          id = None, meaning = unanchorRefs(r.meaning),
          pattern = Pattern(r.pattern.pieces.map {
            case p: Piece.Placeholder => p.copy(reference = None)
            case p                    => p
          }),
          where = r.where.map(c => c.copy(termRef = None)))))))))

  private def unanchorRefs(m: Meaning): Meaning =
    m.copy(reference = None,
      arguments = m.arguments.map(unanchorRefs))

  test("decodedExprDef round-trips through the document encoding") {
    val url = decodedExprDef.typeRef.documentUrl
    val doc = langDefDoc(decodedExprDef)
    assertEquals(
      unanchored(langDefFromDocument(url, doc)),
      unanchored(decodedExprDef))
  }

  test("constructs are stored by reference, never by name") {
    val doc = langDefDoc(decodedExprDef)
    val strings = doc.nodes.map(_.data).collect { case NodeData.StringData(t) => t }.toSet
    assert(!strings.contains("vocabulary") && !strings.contains("term"), strings)
    // Every meta construct use goes through the imports section.
    val imported = importEntries(doc).map(_._2)
    assert(imported.contains(metaRef("definition").get))
    assert(imported.forall(r => Set(langDefTypeRef.documentUrl,
      "opelan:foundation/arithmetic", "opelan:foundation/lexical",
      "opelan:foundation/placeholders")(r.documentUrl)))
  }

  test("means rules encode as structure and decode back") {
    // Each `definition` node carries `pattern` + `meaning` sections —
    // the
    // line's text is a projection, not the storage.
    val doc = langDefDoc(decodedExprDef)
    val ruleIds = ruleNodeIds(doc)
    assertEquals(ruleIds.length, exprReading.rules.rules.length)
    ruleIds.foreach { id =>
      val parts = doc.childrenOf(id).flatMap(metaConsOf(doc, _))
      assert(parts.contains("pattern") && parts.contains("meaning"),
        parts.mkString(","))
    }
    assertEquals(
      langDefFromDocument(decodedExprDef.typeRef.documentUrl, doc)
        .syntax.get.rules,
      withTermRefs(decodedExprDef).syntax.get.rules)
  }

  test("foundational imports decode to the foundation's refs without a section") {
    // A rule-bearing def writes no `vocabulary` section for the
    // terms the ambient layer already names — they resolve through
    // ambientRefs/ambientTermOf, so a decoded `add` IS the
    // foundational `add`, no stored entries involved.
    val doc = langDefDoc(decodedExprDef)
    assert(
      !doc.nodes.indices.exists(metaConsOf(doc, _).contains("vocabulary")))
    val d = langDefFromDocument(decodedExprDef.typeRef.documentUrl, doc)
    // Ambient refs never appear in the decoded vocabulary — the
    // rules' meanings still decode to the foundational tags.
    assert(d.vocabulary.flatMap(_.ref)
      .forall(r => foundationalOf(r).isEmpty))
    assertEquals(
      d.syntax.get.rules.get.rules
        .filter(_.meaning.tag == "add").map(_.meaning.reference),
      List(Some(foundationRefs("add"))))
    // The unused `div` stays referenceable — the audience can add
    // `a / b means div(a, b)` and the name resolves through the
    // ambient registry.
    assertEquals(ambientRefs("div"), foundationRefs("div"))
  }

  test("a committed construct name heals to the def's import") {
    // A meaning landing as a bare `add` — written without its
    // reference — relinks to the foundation's term through the
    // ambient floor, the link `linkCommitted` applies after a
    // text-surface commit.
    val doc = langDefDoc(decodedExprDef)
    val cid = contentId(doc).get
    val addUse = doc.subtreeIds(cid)
      .filter(id => metaConsOf(doc, id).contains("meaning"))
      .flatMap(doc.childrenOf)
      .find(id => externalRefOf(doc, id)
        .contains(foundationRefs("add"))).get
    val named = updateNodeData(addUse, s("add"), doc).toOption.get
    val healed = DocLanguage.linkCommitted(named, cid)
    assertEquals(healed.getNode(addUse).map(_.data),
      Some(NodeData.applyRef(foundationRefs("add"))))
  }

  test("rule meanings reference their declaring nodes by identity") {
    // `a / b means div(a, b)` decodes to a construct whose reference
    // is the foundational `div` entry — the by-reference encoding.
    val doc = langDefDoc(decodedExprDef)
    val d = langDefFromDocument(decodedExprDef.typeRef.documentUrl, doc)
    val div = d.syntax.get.rules.get.rules
      .find(_.meaning.tag == "div").get.meaning
    assertEquals(div.reference, Some(foundationRefs("div")))
    assertEquals(div.arguments.map(_.tag), List("use", "use"))
  }

  test("renaming a term entry renames the meanings that use it") {
    // The meaning's data is the def's ref, never the name — so the
    // decoded tag follows a rename of the term's spelling (the literal
    // piece's name leaf — the projection, not the identity).
    // `pair` is locally declared (its pattern is a construct
    // application), so it has a renameable local definition — the
    // arithmetic terms are foundational references, not local terms.
    val localRules = exprReading.rules.copy(rules =
      exprReading.rules.rules :+ readRuleOrGap("pair(a, b) means pair(a, b)"))
    val local = decodedExprDef.copy(
      vocabulary = decodedExprDef.vocabulary :+
        NodeTerm("pair", NodeShape.Fixed(2)),
      syntax = decodedExprDef.syntax.map(s => s.copy(rules = Some(localRules))))
    val doc = langDefDoc(local)
    val pairId = termRefs(withTermRefs(local))("pair").nodeId
    // The literal piece's name leaf under the definition's pattern —
    // renaming it renames the term (the def node keeps the identity).
    val nameLeaf = doc.childrenOf(pairId)
      .filter(metaConsOf(doc, _).contains("pattern"))
      .flatMap(doc.childrenOf)
      .filter(metaConsOf(doc, _).contains("literal"))
      .flatMap(doc.childrenOf).head
    val renamed = updateNodeData(nameLeaf, s("couple"), doc).toOption.get
    val d = langDefFromDocument(
      decodedExprDef.typeRef.documentUrl, renamed)
    assert(d.syntax.get.rules.get.rules
      .exists(_.meaning.tag == "couple"))
  }

  test("renaming a pattern placeholder renames its meaning uses") {
    // `use` operands point at the piece node, so the name they decode
    // to follows the placeholder's name leaf.
    val doc = langDefDoc(decodedExprDef)
    val url = decodedExprDef.typeRef.documentUrl
    val div = langDefFromDocument(url, doc)
      .syntax.get.rules.get.rules.find(_.meaning.tag == "div").get
    // The operand `a` of div(a, b) carries the `a` piece's node id.
    val pieceId = div.meaning.arguments.head
      .arguments.head.reference.get.nodeId
    val renamed = updateNodeData(
      doc.childrenOf(pieceId).head, s("x"), doc).toOption.get
    val useA = langDefFromDocument(url, renamed)
      .syntax.get.rules.get.rules.find(_.meaning.tag == "div").get
      .meaning.arguments.head
    assertEquals(useA.arguments.flatMap(Meaning.nameOf), List("x"))
  }

  test("decoded rules carry their node ids") {
    val doc = langDefDoc(decodedExprDef)
    val rules = langDefFromDocument(decodedExprDef.typeRef.documentUrl, doc)
      .syntax.get.rules.get.rules
    assert(rules.forall(_.id.isDefined))
  }

  test("a placeholder rename keeps the session — node ids survive renames") {
    val url = decodedExprDef.typeRef.documentUrl
    val doc = langDefDoc(decodedExprDef)
    val d0 = langDefFromDocument(url, doc)
    // The `(a)` rule's `use` operand points at its placeholder piece —
    // rename the piece's name leaf, as the use-rename test does.
    val parentheses = d0.syntax.get.rules.get.rules
      .find(_.meaning.tag == "use").get
    val pieceId = parentheses.meaning.arguments.head.reference.get.nodeId
    val renamed = updateNodeData(
      doc.childrenOf(pieceId).head, s("x"), doc).toOption.get
    val d1 = langDefFromDocument(url, renamed)
    // Same node id, consistently renamed content — the compiled
    // parser is identical, so nothing invalidates.
    assertEquals(syntaxChanges(d0.syntax.get, d1.syntax.get),
      Set.empty[RuleName])
    val text = "(7 + 2)"
    val s0 = TextSession.start(languageFromDef(d0).textSyntax.get, text)
    val s1 = s0.retext(languageFromDef(d1).textSyntax.get, text)
    val fresh = TextSession.start(languageFromDef(d1).textSyntax.get, text)
    assert(s1.evaluations < fresh.evaluations,
      s"${s1.evaluations} vs ${fresh.evaluations}")
    assertEquals(Some(s1.content), languageFromDef(d1).parse(text))
  }

  test("the edit view projects rule fields as inputs bound to their nodes") {
    val doc = langDefDoc(decodedExprDef)
    val bound = inputSourceIds(defView(doc, contentId(doc).get)).toSet
    // A structured definition binds pattern and meaning inputs to their
    // own
    // nodes — each field commits separately; binding patterns and
    // example fields still bind to their text leaves.
    ruleNodeIds(doc).foreach(id => doc.childrenOf(id).foreach(k =>
      assert(metaConsOf(doc, k).forall(c => !Set("pattern", "meaning")(c) ||
        bound.contains(k)), s"no input bound to rule section $k")))
    Set("a * b", "1 + 2 * 3", "1 + (2 * 3)")
      .foreach(text => assert(
        bound.contains(stringLeafId(doc, text)),
        s"no input bound to leaf \"$text\""))
  }

  test("a rule line commits as structured nodes through commitMetaInput") {
    val url = decodedExprDef.typeRef.documentUrl
    val doc = langDefDoc(decodedExprDef)
    val ruleId = ruleNodeIds(doc)(2) // a / b means div(a, b)
    val content = commitMetaInput(doc, url, ruleId,
      "a % b means add(a, b)").get._1
    val updated = commitContent(ruleId, content, doc).toOption.get
    val d = langDefFromDocument(url, updated)
    assert(d.syntax.get.rules.get.rules.map(r => printRule(r))
      .contains("a % b means add(a, b)"))
    // And the edited language really parses with the new rule: `6 % 4`
    // commits the `%` construct the pattern declares — a ref anchored
    // at the rule's literal piece inside the def document.
    val parsed = languageFromDef(d).parse("6 % 4").get
    parsed.data match {
      case NodeData.Ref(NodeData.RefKind.Apply, NodeData.RefTarget.External(r)) =>
        assertEquals(r.documentUrl, url)
      case d => fail(s"expected the `%` construct's ref, got $d")
    }
    // The committed construct stores its foundational reference —
    // meanings never hold bare names.
    assert(updated.subtreeIds(ruleId).exists(k =>
      updated.getNode(k).exists(
        _.data == NodeData.applyRef(foundationRefs("add")))))
    // And `use` operands point at the pattern's piece nodes — the
    // `a` placeholder's node kept its id through the commit.
    val aLeaf = updated.subtreeIds(ruleId).find(k =>
      updated.getNode(k).exists(
        _.data == NodeData.StringData("a"))).get
    val aPieceId = updated.getNode(aLeaf).get.parentId.get
    assert(updated.subtreeIds(ruleId).exists(k =>
      updated.getNode(k).exists(
        _.data == NodeData.bindRef(aPieceId))))
  }

  test("a meaning field commits as terms through the language's own rules") {
    val url = decodedExprDef.typeRef.documentUrl
    val doc = langDefDoc(decodedExprDef)
    val ruleId = ruleNodeIds(doc)(4) // a - b means sub(a, b)
    val meaningId = doc.childrenOf(ruleId)
      .find(metaConsOf(doc, _).contains("meaning")).get
    val patternId = doc.childrenOf(ruleId)
      .find(metaConsOf(doc, _).contains("pattern")).get
    val content = commitMetaInput(doc, url, meaningId,
      "a / 100", impls = implsFor(decodedExprDef)).get._1
    val updated = commitContent(meaningId, content, doc).toOption.get
    val rule = langDefFromDocument(url, updated)
      .syntax.get.rules.get.rules(4)
    // The phrase parsed at entry: the `/` construct term by ref,
    // `a` as use, the literal `100` quoted — and the rule's pattern
    // is untouched.
    assertEquals(rule.meaning.tag, "/")
    assertEquals(rule.meaning.arguments.map(_.tag), List("use", "quote"))
    assertEquals(printPattern(rule.pattern), "a - b")
    // The `use` operand links to the pattern's `a` piece node.
    val aPiece = doc.childrenOf(patternId)
      .find(id => metaConsOf(doc, id).contains("placeholder") &&
        doc.childrenOf(id).exists(k =>
          doc.getNode(k).exists(_.data == NodeData.StringData("a")))).get
    assertEquals(rule.meaning.arguments(0).arguments.head.reference,
      Some(ExternalNodeReference(url, 0, aPiece)))
    // And the language really parses with the stored meaning —
    // the pattern is still `a - b`, so `5 - 3` builds the `-`
    // construct node — an apply-ref to the `a - b` definition node —
    // whose new meaning interprets as `a / 100`.
    val parsed = languageFromDef(
      langDefFromDocument(url, updated)).parse("5 - 3").get
    assertEquals(parsed.data,
      NodeData.applyRef(ExternalNodeReference(url, 0, ruleId)))
  }

  test("a meaning field re-edit reparses through its input session") {
    val url = decodedExprDef.typeRef.documentUrl
    val doc = langDefDoc(decodedExprDef)
    val meaningId = doc.childrenOf(ruleNodeIds(doc)(4))
      .find(metaConsOf(doc, _).contains("meaning")).get
    val (c0, s0) = commitMetaInput(doc, url, meaningId,
      "a / 100", impls = implsFor(decodedExprDef)).get
    assert(s0.sessions.contains(meaningId))
    // A second commit carries the session — re-edit reparses in
    // proportion to the keystroke.
    val (c1, s1) = commitMetaInput(doc, url, meaningId,
      "a / 200", s0, implsFor(decodedExprDef)).get
    assert(s1.sessions.contains(meaningId))
    val updated = commitContent(meaningId, c1, doc).toOption.get
    val rule = langDefFromDocument(url, updated)
      .syntax.get.rules.get.rules(4)
    assertEquals(rule.meaning.arguments(1).quoted.map(_.data),
      Some(NodeData.IntData(200)))
  }

  test("a malformed rule line commit lands as a gap rule") {
    val url = decodedExprDef.typeRef.documentUrl
    val doc = langDefDoc(decodedExprDef)
    val ruleId = ruleNodeIds(doc).last // any rule slot serves the commit
    val content =
      commitMetaInput(doc, url, ruleId, "means only").get._1
    val updated = commitContent(ruleId, content, doc).toOption.get
    val d = langDefFromDocument(url, updated)
    assert(d.syntax.get.rules.get.rules.exists(_.pattern.pieces.isEmpty))
    assert(languageFromDef(d).parse("1 + 2").isDefined)
  }

  test("a phrase meaning commits desugared — terms, not reparse") {
    val url = decodedExprDef.typeRef.documentUrl
    val doc = langDefDoc(decodedExprDef)
    val ruleId = ruleNodeIds(doc)(4) // a - b means sub(a, b)
    val content = commitMetaInput(doc, url, ruleId,
      "a % means a / 100", impls = implsFor(decodedExprDef)).get._1
    val updated = commitContent(ruleId, content, doc).toOption.get
    val rule = langDefFromDocument(url, updated)
      .syntax.get.rules.get.rules(4)
    // The phrase parsed through the language's own rules at entry —
    // the stored meaning is the desugared term tree.
    assertEquals(rule.meaning.tag, "/")
    assertEquals(rule.meaning.arguments.map(_.tag), List("use", "quote"))
    // And the edit view projects the authored display back through
    // the language's own printer, not the constructor's.
    val view = defView(updated, contentId(updated).get)
    val text = opelan.foundation.view.ViewTree.flatten(view)
    assert(text.contains("a % means a / 100"), text)
  }

  test("a phrase the set can't read stays a quoted gap and heals on arrival") {
    val url = decodedExprDef.typeRef.documentUrl
    val doc = demoExprDoc // the seeded encoding: no `/` rule yet
    val pctId = ruleNodeIds(doc)(1)   // a * b means mul(a, b)
    val pct = commitMetaInput(doc, url, pctId,
      "a % means a / 100", impls = implsFor(decodedExprDef)).get._1
    val withPct = commitContent(pctId, pct, doc).toOption.get
    // The unparseable phrase stores as a quoted gap — `a / 100`
    // keeps its text and prints back marked as a gap.
    val pctRule = langDefFromDocument(url, withPct)
      .syntax.get.rules.get.rules(1)
    assertEquals(pctRule.meaning.tag, "quote")
    assertEquals(printRule(pctRule), "a % means a / 100")
    // Committing `/` into another slot gives the phrase its rule; the
    // interpretation-time rephrase retries — the stored gap produces
    // real terms and `5 %` parses as div(5, 100).
    val subId = ruleNodeIds(withPct)(3) // a - b means sub(a, b)
    val withDiv = commitContent(subId,
      commitMetaInput(withPct, url, subId,
        "a / b means div(a, b)", impls = implsFor(decodedExprDef)).get._1,
      withPct).toOption.get
    val d2 = langDefFromDocument(url, withDiv)
    val parsed = languageFromDef(d2).parse("5 %").get
    // `5 %` commits the `%` construct — a ref into the def document,
    // the bound `5` its only child (the `100` is the meaning's quote).
    parsed.data match {
      case NodeData.Ref(NodeData.RefKind.Apply, NodeData.RefTarget.External(r)) =>
        assertEquals(r.documentUrl, url)
      case d => fail(s"expected the `%` construct's ref, got $d")
    }
    assertEquals(parsed.children.map(_.data),
      List(NodeData.IntData(5)))
  }

  // The SourceRef ids of every `input` element in a view tree.
  private def inputSourceIds(t: DetachedNode[NodeData]): List[Int] = t match {
    case DetachedNode(NodeData.StringData("input"), children) =>
      children.collect { case DetachedNode(NodeData.SourceRef(id), _) => id } ++
        children.flatMap(inputSourceIds)
    case _ => t.children.flatMap(inputSourceIds)
  }

  // GapData leaves in a view tree — the gap chips a check reports.
  private def gapChips(t: DetachedNode[NodeData]): List[String] = t match {
    case DetachedNode(NodeData.GapData(s), _) => List(s)
    case _ => t.children.flatMap(gapChips)
  }

  // The live example check needs the doc's stored identity — a def
  // doc's URL is the language it defines — and a way to interpret it.
  private def checkCtx: ViewContext = ViewContext(
    interpretDef = d => Some(languageFromDef(d)),
    docUrl = Some(decodedExprDef.typeRef.documentUrl))

  test("a worked example that holds renders unmarked") {
    val doc = langDefDoc(decodedExprDef)
    val view = defView(doc, contentId(doc).get, checkCtx)
    assert(!gapChips(view).exists(_.startsWith("reads as")))
  }

  test("a worked example that fails marks itself with what it read as") {
    val doc = langDefDoc(decodedExprDef)
    val input = stringLeafId(doc, "1 + 2 * 3")
    val broken = updateNodeData(input, s("1 - 2 * 3"), doc).toOption.get
    val view = defView(broken, contentId(broken).get, checkCtx)
    assertEquals(gapChips(view).filter(_.startsWith("reads as")),
      List("reads as 1 - 2 * 3"))
  }

  test("without an interpretation context examples stay unmarked") {
    // Never Broken: no way to check means no claim of failure.
    val doc = langDefDoc(decodedExprDef)
    val view = defView(doc, contentId(doc).get)
    assert(!gapChips(view).exists(_.startsWith("reads as")))
  }

  private def stringLeafId(doc: Document[NodeData], text: String): Int =
    doc.nodes.indices.find(id => doc.getNode(id)
      .exists(_.data == NodeData.StringData(text))).get

  private def ruleNodeIds(doc: Document[NodeData]): List[Int] =
    doc.nodes.indices.filter(id =>
      !importEntries(doc).exists(_._1 == id) &&
        metaConsOf(doc, id).contains("definition")).toList

  test("a definition node missing its pattern decodes as a gap rule") {
    // Never Broken for rules too: a malformed definition becomes a gap
    // rule
    // that never applies, and the rest of the set still compiles.
    val doc = langDefDoc(decodedExprDef)
    val ruleId = ruleNodeIds(doc)(2) // a / b means div(a, b)
    val broken = updateNodeChildIds(
      ruleId, doc.childrenOf(ruleId).tail, doc).toOption.get
    val d = langDefFromDocument(decodedExprDef.typeRef.documentUrl, broken)
    assert(d.syntax.get.rules.get.rules.exists(_.pattern.pieces.isEmpty))
    assert(languageFromDef(d).parse("1 + 2").isDefined)
  }

  test("a text-form definition still decodes — the transitional encoding") {
    // A `definition` node whose first child is a string reads through
    // readRuleOrGap, as docs written before the structured form did.
    val doc = langDefDoc(decodedExprDef)
    val ruleId = ruleNodeIds(doc)(2)
    val texty = commitContent(ruleId,
      n(meta("definition"), sl("a / b means div(a, b)")), doc).toOption.get
    val d = langDefFromDocument(decodedExprDef.typeRef.documentUrl, texty)
    assert(d.syntax.get.rules.get.rules.map(r => printRule(r))
      .contains("a / b means div(a, b)"))
  }

  test("meta constructs are placeholders — refs name themselves") {
    // `definition`/`meaning`/… are placeholder terms
    // (PlaceholderTerms):
    // a def doc stores their placeholder refs, and both directions —
    // metaNameOf at decode, ambientRefs at commit — run through the
    // registry, not through a stored vocabulary entry.
    val doc = langDefDoc(decodedExprDef)
    val ruleIds = doc.nodes.indices.filter(id =>
      !importEntries(doc).exists(_._1 == id) &&
      externalRefOf(doc, id).contains(metaRef("definition").get))
    assert(ruleIds.nonEmpty)
    assert(ruleIds.forall(id => metaConsOf(doc, id).contains("definition")))
    assertEquals(
      langDefFromDocument(decodedExprDef.typeRef.documentUrl, doc).vocabulary.map(_.name),
      decodedExprDef.vocabulary.map(_.name))
  }

  test("sheetDef round-trips, including the input language ref") {
    val url = sheetDef.typeRef.documentUrl
    val doc = langDefDoc(sheetDef)
    val back = langDefFromDocument(url, doc)
    // The grid terms are ambient placeholders — with no `vocabulary`
    // section at all the decoded vocabulary holds only what rules
    // declare, and a rule-less def declares nothing.
    assertEquals(back, withTermRefs(sheetDef).copy(vocabulary = List()))
    // The input grammar really does name the expression language.
    assertEquals(
      back.inputParser,
      Some(InputParserDef.Language(
        exprTypeRef, InputFallback.Label)))
  }

  test("the seeded lang docs decode to their defs") {
    // exprDoc parses from text, so its node ids follow parse order
    // rather than the canonical encoding's — compare by content.
    assertEquals(
      unanchored(langDefFromDocument("opelan:languages/int-expression",
        exprDoc)),
      unanchored(withTermRefs(decodedExprDef)))
    assertEquals(
      langDefFromDocument("opelan:languages/sheet",
        SheetLanguage.langDoc),
      withTermRefs(sheetDef).copy(vocabulary = List()))
  }

  test("the def text surface's line marks paint what each line read as") {
    val doc = langDefDoc(decodedExprDef)
    val text = defDocLines(
      doc, decodedExprDef.typeRef.documentUrl, contentId(doc).get).mkString("\n")
    val marks = defDocLineMarks(text)
    assertEquals(marks.length, text.split("\n", -1).length)
    val byLine = text.split("\n", -1).zip(marks)
    def kindOf(prefix: String) =
      byLine.collectFirst {
        case (l, m) if l.trim.startsWith(prefix) => m.kind }
    assertEquals(kindOf("dialect"), Some("cm-meta"))
    assertEquals(kindOf("syntax"), Some("cm-meta"))
    assertEquals(kindOf("\"standard\""), Some("cm-string"))
    assertEquals(kindOf("a + b"), Some("cm-rule"))
    // A rule line's spans mark `means` as a keyword and its
    // placeholders — offsets relative to the line, not the trimmed text.
    val rule = byLine.find(_._1.trim.startsWith("a + b means")).get
    assert(rule._2.spans.exists { case (_, _, c) => c == "cm-keyword" })
    assert(rule._2.spans.exists { case (f, t, c) =>
      c == "cm-placeholder" && rule._1.substring(f, t) == "a" })
  }

  test("failing rule lines and bare words mark as gap and unmatched") {
    val text = "dialect\n  syntax\n    \"expr\"\n    definitions\n" +
      "      a + b means add(a, b)\n      total garbage here\n"
    val marks = defDocLineMarks(text)
    assertEquals(marks(4).kind, "cm-rule")
    assertEquals(marks(5).kind, "cm-gap")
    // Outside `definitions`, a bare word the meta vocabulary doesn't
    // declare
    // paints as unmatched (it commits as a string — not a pattern), a
    // meta word as a construct line, a `ref:` payload as a reference.
    val outside = defDocLineMarks(
      "dialect\n  vocabulary\n    ref:opelan:foundation/arithmetic@0#1\n    bogusword\n")
    assertEquals(outside(1).kind, "cm-meta")
    assertEquals(outside(2).kind, "cm-ref")
    assertEquals(outside(3).kind, "cm-unmatched")
  }

  test("encoding is deterministic") {
    assertEquals(
      render(langDefDoc(decodedExprDef)),
      render(langDefDoc(decodedExprDef)))
  }

  test("a damaged def doc still decodes — unknown grammar nodes become gaps") {
    val doc = makeTyped(langDefTypeRef, er(docTitleRef), er(docImportsRef),
      s("lang: broken"),
      n(meta("dialect"),
        n(meta("description"), sl("a half-typed def")),
        n(meta("syntax"), sl("standard"), sl("flibble"))))
    // The damaged doc claims the expression language's URL — the
    // "standard" lexicon it names resolves foundation-side.
    val d = langDefFromDocument(
      exprTypeRef.documentUrl, doc)
    assertEquals(d.name, "lang: broken") // falls back to the title
    assertEquals(d.syntax.map(_.rules), Some(None))
    // A rule-less syntax parses nothing — total, not thrown.
    assertEquals(
      languageFromDef(d).parse("1 + 2").map(_.data),
      Some(NodeData.GapData("1 + 2")))
  }

  test("a cyclic document decodes without looping") {
    // A malformed Document can list a node as its own descendant —
    // node 3's only child is itself.
    val cyc: Document[NodeData] = Document(0, Vector(
      Node(0, NodeData.StringData("lang: cyc"), List(1), None),
      Node(0, meta("syntax"), List(2, 3), Some(0)),
      Node(0, NodeData.StringData("standard"), Nil, Some(1)),
      Node(0, meta("term"), List(3), Some(1))))
    val d = langDefFromDocument("opelan:docs/cyc", cyc)
    assertEquals(d.syntax.map(_.rules), Some(None))
  }

  test("sheet input parsing goes through the language ref") {
    // The sheet's input grammar names lang: expression by ref — the
    // seed store supplies the document it resolves to.
    val seeded = Store.empty.put(exprTypeRef.documentUrl, exprDoc)._1
    val defed = languageFromDef(sheetDef, seeded)
    val inputs = List("Apples", "4", "1.5", "ref:5", "ref:1 * 2",
      "?stuck", "", "a b", "1 +")
    inputs.foreach { t =>
      assertEquals(defed.parseInput(t), SheetLanguage.parseInput(t),
        s"input: ${"\"" + t + "\""}")
    }
  }

  test("DefLanguage(sheetDef) renders identically to SheetLanguage") {
    val seeded = Store.empty.put(exprTypeRef.documentUrl, exprDoc)._1
    val defed = languageFromDef(sheetDef, seeded)
    val doc = SheetLanguage.sampleDoc
    assertEquals(
      defed.render("sheet", doc),
      SheetLanguage.render("sheet", doc))
    assertEquals(
      defed.render("formulas", doc),
      SheetLanguage.render("formulas", doc))
  }
}
