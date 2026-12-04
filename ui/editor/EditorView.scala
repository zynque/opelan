package opelan.ui.editor

import org.scalajs.dom
import opelan.foundation.document._
import opelan.ui.fp._
import opelan.ui.fp.Dsl._
import opelan.ui.widgets._

private val theme = Theme.dark

// Pure view: model => desired DOM tree. Focus is declared via the
// data-focus attribute — the outline while navigating, the input while
// editing — and the runtime applies it after patching.
def editorView(m: EditorModel): View[EditorInput] =
  el("div", style("height: 100%; display: flex; flex-direction: column;"))(
    toolbar(m),
    el("div", style("flex: 1; display: flex; min-height: 0;"))(
      outline(m),
      historyView(m)),
    statusBar(m))

private def outline(m: EditorModel): View[EditorInput] = {
  val rows = m.outlineRows.map { case (id, depth) =>
    row(m, id, depth)
  }
  els("div",
    attrs = Map(
      "id" -> "doc-outline",
      "tabindex" -> "0",
      "style" -> (s"flex: 1; overflow: auto; padding: 8px; outline: none; " +
        s"font-family: ${theme.fontMono}; font-size: 14px; cursor: default; " +
        s"background: ${theme.surface}; color: ${theme.text};")) ++
      (if (m.editingId.isEmpty && m.claimFocus)
        Map("data-focus" -> "true") else Map.empty),
    events = Map("keydown" -> keyHandler(m)))(rows)
}

// Handled keys are consumed here (preventDefault); the edit input stops
// its own keys from reaching this handler.
private def keyHandler(m: EditorModel)(e: dom.Event): Option[EditorInput] =
  if (m.editingId.nonEmpty) None
  else
    keyToInput(e.asInstanceOf[dom.KeyboardEvent]) match {
      case some @ Some(_) => e.preventDefault(); some
      case None           => None
    }

private def statusBar(m: EditorModel): View[EditorInput] = {
  val reachable = reachableIds(m.doc).size
  val detached = m.doc.nodes.length - reachable
  val detachedText = if (detached > 0) s", $detached detached" else ""
  footerBar(theme)(
    text(s"${m.status} — $reachable nodes$detachedText — " +
      s"root #${m.doc.rootId} — v#${m.versionId}"))
}

private def toolbar(m: EditorModel): View[EditorInput] =
  toolBar(theme)(
    button("New", EditorInput.NewDocument, theme = theme),
    button("Sample", EditorInput.LoadSample, theme = theme),
    button("Compact", EditorInput.Compact, theme = theme),
    button(if (m.rawLabels) "Named refs" else "Raw refs",
      EditorInput.ToggleRaw, theme = theme),
    el("span", style(s"color: ${theme.textMuted}; margin-left: 10px;"))(
      text("Enter: sibling · Shift+Enter: child · Tab/S-Tab: indent/outdent · " +
        "F2/dbl-click: edit · Del: remove · ^X/^C/^V · ^Z/^Y · ^Enter: follow ref")))
