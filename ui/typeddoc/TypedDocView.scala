package opelan.ui.typeddoc

import org.scalajs.dom
import opelan.foundation.document._
import opelan.foundation.document.store._
import opelan.foundation.document.typed._
import opelan.foundation.langdef.{autoUpdateEnabled, shapeEditView}
import opelan.examples.languageForDoc
import opelan.ui.fp._
import opelan.ui.fp.Dsl._
import opelan.ui.text.CodeMirror
import opelan.ui.view._
import opelan.ui.widgets._

private val theme = Theme.dark

// Pure view: a toolbar choosing the surface and a second bar for the
// document actions, one pane — the structural editor or the selected
// derived view — and a status bar. The editor mount stays
// mounted in every mode; hiding with display:none keeps the child's
// DOM — and its focus/edit state — intact. The `edit` derived view
// mounts the marked text surface (remounting only when textEpoch
// changes — external doc edits); the bare `raw text` surface it
// replaced is gone, `edit` being the same surface decorated.
def typedDocView(m: TypedDocModel): View[TypedDocInput] =
  el("div", style("height: 100%; display: flex; flex-direction: column;"))(
    toolbar(m),
    docBar(m),
    el("div", style("flex: 1; display: flex; min-height: 0;"))(
      editorPane(m),
      derivedPane(m)),
    statusBar(m))

private def editorPane(m: TypedDocModel): View[TypedDocInput] =
  el("div", style(s"flex: 1; overflow: auto; background: ${theme.surface}; " +
    s"color: ${theme.text};" + hidden(m.view != DocView.Editor)))(
    mount)

// A derived view fills the pane — the app surface alone, no editor.
// The pane is focusable so F12 (go to definition) works anywhere; a
// click that didn't land inside an editor focuses it.
private def derivedPane(m: TypedDocModel): View[TypedDocInput] = {
  // The view actually shown: if the doc's language doesn't offer the
  // requested view — e.g. its definition was edited — fall back to the
  // language's default perspective rather than rendering an error.
  val lang = languageForDoc(m.doc, m.store)
  val active: Option[DocView] = m.view match {
    case DocView.Universal  => Some(DocView.Universal)
    case DocView.Derived(n) => lang match {
      case Some(l) if l.views.contains(n) ||
          (n == "edit" && l.offersEdit)   => Some(DocView.Derived(n))
      case Some(l)                        => l.defaultView
        .map(DocView.Derived(_)).orElse(Some(DocView.Derived(n)))
      case None                           => Some(DocView.Derived(n))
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
    active.toList.map {
      case DocView.Derived("edit") => editPane(m)
      case DocView.Derived(n)      => derivedBody(n, m)
      case _                       => universalBody(m)
    })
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

// The universal editor's pane: the shape-derived view over the doc's
// content root — the store is the whole resolution context it needs.
private def universalBody(m: TypedDocModel): View[TypedDocInput] =
  el("div",
    style(s"flex: 1; overflow: auto; padding: 12px; " +
      s"background: ${theme.surface}; color: ${theme.text};"))(
    body(contentId(m.doc).map(id =>
      Right(shapeEditView(m.store)(m.doc, id, m.docUrl)))
      .getOrElse(Left("untyped document has no content"))))

private def derivedBody(name: String, m: TypedDocModel): View[TypedDocInput] = {
  val rendered = languageForDoc(m.doc, m.store)
    .map(_.renderWith(name, m.doc, m.gapRetry, m.docUrl))
    .getOrElse(Left("no language for this document"))
  el("div",
    style(s"flex: 1; overflow: auto; padding: 12px; " +
      s"background: ${theme.surface}; color: ${theme.text};"))(
    body(rendered))
}

// A rendered view tree: gaps show as chips, and fragments tagged with
// SourceRef provenance select their producing node when clicked.
private def body(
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

// Line 1: which surface fills the pane, then what the document is.
// `view` is a dropdown over every surface — the structural editor
// ("raw tree") and the language's derived views; `edit` is the opening
// surface but needn't be a listed view, so it's offered when the menu
// lacks it (markdown).
private def toolbar(m: TypedDocModel): View[TypedDocInput] =
  toolBar(theme)(
    el("span", style(s"color: ${theme.textMuted};"))(text("view:")),
    dropdown(viewLabel(m), m.viewMenuOpen,
      TypedDocInput.ToggleViewMenu, TypedDocInput.CloseViewMenu, theme)(
      MenuSection(None, viewItems(m))),
    el("span", style(s"color: ${theme.textMuted}; margin-left: 10px;"))(
      text(s"type: ${typeLabel(m)}")))

private def viewLabel(m: TypedDocModel): String =
  m.view match {
    case DocView.Editor     => "raw tree"
    case DocView.Universal  => "editor"
    case DocView.Derived(n) => n
  }

private def viewItems(m: TypedDocModel): Vector[MenuItem[TypedDocInput]] = {
  def item(label: String, v: DocView): MenuItem[TypedDocInput] =
    MenuItem(label, TypedDocInput.SwitchView(v), active = m.view == v)
  Vector(
    item("raw tree", DocView.Editor),
    item("editor", DocView.Universal)) ++
    languageForDoc(m.doc, m.store).toList.flatMap(l =>
      Option.when(l.offersEdit && !l.views.contains("edit"))(
        item("edit", DocView.Derived("edit"))).toList ++
        l.views.map(v => item(v, DocView.Derived(v))))
}

// Line 2: the document actions — go to definition follows the doc's
// type ref to the language document, the auto-update toggle opts
// pending pin bumps in without the click, and the accept button
// appears only when a ref actually pins behind a head. A ref whose
// node is gone at the head can't be bumped — it surfaces as a broken
// count, not an update.
private def docBar(m: TypedDocModel): View[TypedDocInput] =
  toolBar(theme)(
    (Vector(
      button("Go to Definition (F12)", TypedDocInput.GoToDefinition,
        theme = theme),
      button(
        s"auto-update: ${if (autoUpdateEnabled(m.doc)) "on" else "off"}",
        TypedDocInput.ToggleAutoUpdate,
        active = autoUpdateEnabled(m.doc), theme = theme)) ++
      pendingControls(m))*)

private def pendingControls(m: TypedDocModel): Vector[View[TypedDocInput]] = {
  val n = pendingUpdates(m.doc, m.store).length
  (if (n == 0) Vector.empty
   else Vector(button(s"Update ($n)", TypedDocInput.AcceptUpdates,
     ButtonStyle.Primary, theme = theme))) ++
    brokenChip(brokenRefs(m.doc, m.store))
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
