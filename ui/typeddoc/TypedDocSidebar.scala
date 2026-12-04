package opelan.ui.typeddoc

import opelan.foundation.document._
import opelan.foundation.language.Language
import opelan.examples.languageForDoc
import opelan.ui.fp._
import opelan.ui.fp.Dsl._
import opelan.ui.view._

// The live right-hand column: every view the document's language
// provides, stacked and re-rendered on each document change — `edit`
// on top (the source text), the language's own below. Views render
// through the single view-tree interpreter: gaps show as chips, and
// fragments tagged with SourceRef provenance select their producing
// node when clicked.
def typedDocSidebar(m: TypedDocModel): View[TypedDocInput] = {
  val sections = languageForDoc(m.doc, m.store).toList.flatMap(lang =>
    lang.views.map(v => section(lang, v, m)))
  // Hidden when a derived view fills the pane — the app is alone — and
  // for raw/untyped documents, which have no language and thus no views.
  val solo = m.view.isInstanceOf[DocView.Derived]
  els("div",
    style(s"width: 220px; flex-shrink: 0; border-left: 1px solid ${theme.border}; " +
      s"overflow: auto; background: ${theme.panel}; color: ${theme.text};" +
      hidden(sections.isEmpty || solo)))(
    sections)
}

private def section(
    lang: Language, viewName: String, m: TypedDocModel): View[TypedDocInput] =
  els("div",
    style(s"padding: 10px 12px; border-bottom: 1px solid ${theme.border};"))(
    Vector(
      el("div",
        style(s"font-family: ${theme.fontUi}; font-size: 11px; " +
          s"color: ${theme.textMuted}; " +
          "text-transform: uppercase; letter-spacing: 0.6px; margin-bottom: 6px;"))(
        text(viewName)),
      el("div",
        style(s"font-family: ${theme.fontMono}; font-size: 16px; " +
          "white-space: pre-wrap;"))(
        body(lang.renderWith(viewName, m.doc, m.gapRetry, m.docUrl)))))

private[typeddoc] def body(
    r: Either[String, DetachedNode[NodeData]]): View[TypedDocInput] =
  r match {
    case Right(tree) =>
      viewTree(tree,
        id => TypedDocInput.SelectSource(id),
        (id, t) => TypedDocInput.CommitInputText(id, t),
        (id, c) => TypedDocInput.CommitAction(id, c))
    case Left(err)   =>
      el("span", style(s"color: ${theme.danger};"))(text(s"error: $err"))
  }
