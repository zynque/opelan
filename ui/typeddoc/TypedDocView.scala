package opelan.ui.typeddoc

import org.scalajs.dom
import opelan.foundation.document._
import opelan.foundation.document.store._
import opelan.foundation.document.typed._
import opelan.foundation.langdef.autoUpdateEnabled
import opelan.examples.languageForDoc
import opelan.ui.fp._
import opelan.ui.fp.Dsl._
import opelan.ui.text.CodeMirror
import opelan.ui.widgets._

private val theme = Theme.dark

// Pure view: a toolbar choosing the editing surface, a split body — the
// structural editor on the left, the language's live derived views in
// the sidebar on the right — and a status bar. The editor mount stays
// mounted in every mode; hiding with display:none keeps the child's
// DOM — and its focus/edit state — intact. The `edit` derived view
// mounts the marked text surface (remounting only when textEpoch
// changes — external doc edits); the bare `raw text` surface it
// replaced is gone, `edit` being the same surface decorated.
def typedDocView(m: TypedDocModel): View[TypedDocInput] =
  el("div", style("height: 100%; display: flex; flex-direction: column;"))(
    toolbar(m),
    el("div", style("flex: 1; display: flex; min-height: 0;"))(
      editorPane(m),
      derivedPane(m),
      typedDocSidebar(m)),
    statusBar(m))

private def editorPane(m: TypedDocModel): View[TypedDocInput] =
  el("div", style(s"flex: 1; overflow: auto; background: ${theme.surface}; " +
    s"color: ${theme.text};" + hidden(m.view != DocView.Editor)))(
    mount)

// A derived view fills the pane — the app surface alone, no editor.
// The bar carries the two navigations out: Raw tree shows this
// document's own representation (the structural editor); Definition
// (F12) follows
// the type ref to the language document. The pane is focusable so F12
// works anywhere; a click that didn't land inside an editor focuses it.
private def derivedPane(m: TypedDocModel): View[TypedDocInput] = {
  // The view actually shown: if the doc's language doesn't offer the
  // requested view — e.g. its definition was edited — fall back to the
  // language's default perspective rather than rendering an error.
  val lang = languageForDoc(m.doc, m.store)
  val active: Option[String] = m.view match {
    case DocView.Derived(n) => lang match {
      case Some(l) if l.views.contains(n) ||
          (n == "edit" && l.offersEdit)   => Some(n)
      case Some(l)                        => l.defaultView.orElse(Some(n))
      case None                           => Some(n)
    }
    case _ => None
  }
  val keydown: dom.Event => Option[TypedDocInput] = e =>
    if (e.asInstanceOf[dom.KeyboardEvent].key == "F12") {
      e.preventDefault()
      Some(TypedDocInput.GoToDefinition)
    } else None
  val click: dom.Event => Option[TypedDocInput] = e => {
    val t = e.target.asInstanceOf[dom.Element]
    if (!t.isInstanceOf[dom.HTMLInputElement] && t.querySelector("input") == null
        && t.closest(".cm-editor") == null)
      e.currentTarget.asInstanceOf[dom.HTMLElement].focus()
    None
  }
  els("div",
    attrs = Map(
      "tabindex" -> "0",
      "style" -> (s"flex: 1; display: flex; flex-direction: column; " +
        s"min-height: 0; outline: none; background: ${theme.surface}; " +
        s"color: ${theme.text};" + hidden(active.isEmpty))),
    events = Map("keydown" -> keydown, "click" -> click))(
    active.toList.flatMap(name => Vector(derivedBar(name),
      if (name == "edit") editPane(m) else derivedBody(name, m))))
}

// The `edit` view is a language's free-text editing surface: the
// document's text in a decorated editor — keystrokes commit through
// TextEdited and the decorations paint what each line read as (the
// impls' marks when it names them — lang:'s constructs and gaps,
// markdown's markup — else the grammar-derived leaf/gap marks). A
// surface may also name a preview view rendered beside the editor,
// live; a language with no edit surface falls back to the view's own
// tree.
private def editPane(m: TypedDocModel): View[TypedDocInput] = {
  val lang = languageForDoc(m.doc, m.store)
  lang.flatMap(_.editSurface) match {
    case Some(surface) =>
      els("div", style("flex: 1; display: flex; min-height: 0;"))(
        Vector(
          el("div",
            style("flex: 1; overflow: hidden; display: flex; " +
              "flex-direction: column;"))(
            managed[TypedDocInput](
              s"cm-edit-${m.textEpoch}-${m.docUrl.getOrElse("")}") {
              (host, emit) =>
                CodeMirror.mountMarked(host, m.text,
                  t => emit(TypedDocInput.TextEdited(t)),
                  text => surface.marks(text).map(lm => (lm.kind, lm.spans)))
                ()
            })) ++
        surface.preview.toList.map(name =>
          el("div",
            style(s"flex: 1; overflow: auto; padding: 12px; " +
              s"border-left: 1px solid ${theme.border};"))(
            body(lang
              .map(_.renderWith(name, m.doc, m.gapRetry, m.docUrl))
              .getOrElse(Left("no language for this document"))))))
    case None => derivedBody("edit", m)
  }
}

private def derivedBar(name: String): View[TypedDocInput] =
  toolBar(theme)(
    el("span", style(s"color: ${theme.textMuted}; margin-right: 12px;"))(
      text(s"view: $name")),
    button("Definition (F12)", TypedDocInput.GoToDefinition, theme = theme),
    button("Raw tree", TypedDocInput.SwitchView(DocView.Editor), theme = theme))

private def derivedBody(name: String, m: TypedDocModel): View[TypedDocInput] = {
  val rendered = languageForDoc(m.doc, m.store)
    .map(_.renderWith(name, m.doc, m.gapRetry, m.docUrl))
    .getOrElse(Left("no language for this document"))
  el("div",
    style(s"flex: 1; overflow: auto; padding: 12px; " +
      s"background: ${theme.surface}; color: ${theme.text};"))(
    body(rendered))
}

private def toolbar(m: TypedDocModel): View[TypedDocInput] =
  toolBar(theme)(
    (Vector(
      viewButton("raw tree", DocView.Editor, m)) ++
      languageForDoc(m.doc, m.store).toList.flatMap(l =>
        // `edit` is the opening surface but needn't be a listed view —
        // surface the button when the menu lacks it (markdown).
        Option.when(l.offersEdit && !l.views.contains("edit"))(
          viewButton("edit", DocView.Derived("edit"), m)).toList ++
        l.views.map(v => viewButton(v, DocView.Derived(v), m))) ++
      Vector(
        el("span", style(s"color: ${theme.textMuted}; margin: 0 10px;"))(
          text(s"type: ${typeLabel(m)}"))) ++
      pendingControls(m))*)

// Pending pin updates + the auto-update opt-in: the accept button
// appears only when a ref pins behind a head; the toggle writes the
// flag into the document itself. A ref whose node is gone at the head
// can't be bumped — it surfaces as a broken count, not an update.
private def pendingControls(m: TypedDocModel): Vector[View[TypedDocInput]] = {
  val n = pendingUpdates(m.doc, m.store).length
  val broken = brokenRefs(m.doc, m.store)
  (if (n == 0) Vector.empty
   else Vector(button(s"Update ($n)", TypedDocInput.AcceptUpdates,
     ButtonStyle.Primary, theme = theme))) ++
  Vector(button(
    s"auto-update: ${if (autoUpdateEnabled(m.doc)) "on" else "off"}",
    TypedDocInput.ToggleAutoUpdate,
    active = autoUpdateEnabled(m.doc), theme = theme)) ++
    brokenChip(broken)
}

private def brokenChip(
    broken: List[(Int, ExternalNodeReference, Int)])
    : Vector[View[TypedDocInput]] =
  if (broken.isEmpty) Vector.empty
  else Vector(els[TypedDocInput]("span",
    attrs = Map(
      "style" -> s"color: ${theme.danger}; margin-left: 6px;",
      "title" -> broken.map { case (_, r, v) =>
        s"${r.documentUrl}@${r.documentVersionId}#${r.nodeId} " +
          s"pins a node gone at v$v"
      }.mkString("\n")))(
    Vector(text(s"broken: ${broken.length}"))))


private def viewButton(
    label: String, v: DocView, m: TypedDocModel): View[TypedDocInput] =
  button(label, TypedDocInput.SwitchView(v),
    active = m.view == v, theme = theme)

private def typeLabel(m: TypedDocModel): String =
  languageForDoc(m.doc, m.store).map(_.name).getOrElse {
    typeRefOf(m.doc)
      .map(r => s"unknown: ${r.documentUrl}#${r.nodeId}")
      .getOrElse("raw document")
  }

private def statusBar(m: TypedDocModel): View[TypedDocInput] =
  footerBar(theme)(text(s"${m.status} — root #${m.doc.rootId}"))

private[typeddoc] def hidden(condition: Boolean): String =
  if (condition) " display: none;" else ""
