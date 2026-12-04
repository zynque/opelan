package opelan.ui.workbench

import opelan.foundation.document.store.Store
import opelan.ui.fp._
import opelan.ui.fp.Dsl._
import opelan.ui.widgets._
import WorkbenchInput._

private val theme = Theme.dark

// The workbench's chrome as a pure view: a title bar carrying the
// documents menu and the document actions, the named pane mount for the
// document filling the middle, the accent status strip, and a mount for
// the invisible seam children (storage, prompt, random, sync) at the end.
def workbenchView(m: WorkbenchModel): View[WorkbenchInput] =
  els("div",
    style(s"display: flex; flex-direction: column; height: 100vh; " +
      s"background: ${theme.surface}; color: ${theme.text}; " +
      s"font-family: ${theme.fontUi}; font-size: 13px;"))(
    Vector(
      stylesheet(theme),
      titleBar(m),
      content(m),
      statusBar(theme)(text(m.status)),
      mount))

private def titleBar(m: WorkbenchModel): View[WorkbenchInput] =
  headerBar(theme)(
    documentsMenu(m),
    el("span",
      style(s"font-weight: 600; letter-spacing: 0.4px; " +
        s"color: ${theme.textMuted}; margin: 0 6px 0 2px;"))(
      text("opelan")),
    docCrumb(m),
    button("Save", SaveRequested, ButtonStyle.Primary, theme = theme),
    button("Sync", ToggleSync, active = m.syncOn, theme = theme,
      title = "Share edits live across browser tabs"),
    button("Reset", ResetStorage, ButtonStyle.Danger, theme = theme,
      title = "Clear all stored data and reload (re-seeds the demo)"))

private def documentsMenu(m: WorkbenchModel): View[WorkbenchInput] =
  menu(m.menuOpen, ToggleMenu, CloseMenu, theme)(
    MenuSection(None, Vector(
      MenuItem("New Document", NewDocument))),
    MenuSection(Some("Documents"), docItems(m)))

private def docItems(m: WorkbenchModel): Vector[MenuItem[WorkbenchInput]] =
  if (m.workspace.entries.isEmpty)
    Vector(MenuItem("No documents", CloseMenu, disabled = true))
  else
    m.workspace.entries.map { case (url, v, label) =>
      MenuItem(label, SelectDocument(url),
        detail = s"v$v", hint = url,
        active = m.workspace.openUrl.contains(url))
    }.toVector

private def content(m: WorkbenchModel): View[WorkbenchInput] =
  el("div", style("flex: 1; min-height: 0;"))(
    el("div", style("height: 100%;"))(mountIn("doc")))

// The open document as a breadcrumb: its label bright, the url@version
// locator muted beside it.
private def docCrumb(m: WorkbenchModel): View[WorkbenchInput] = {
  val (label, detail) =
    (m.workspace.openUrl, m.workspace.openVersion, m.workspace.doc) match {
      case (Some(url), Some(v), Some(d)) =>
        (Store.labelOf(d).getOrElse(url), s" — $url@v$v")
      case _ => ("unsaved", "")
    }
  el("span",
    style("flex: 1; overflow: hidden; white-space: nowrap; " +
      "text-overflow: ellipsis;"))(
    el("span", style(s"color: ${theme.text};"))(text(label)),
    el("span", style(s"color: ${theme.textMuted};"))(text(detail)))
}
