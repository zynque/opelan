package opelan.ui.widgets

import opelan.ui.fp._
import opelan.ui.fp.Dsl._

// The palette the chrome widgets paint with — one value, so a host hands
// every widget the same look and a different look is a different Theme.
// `dark` follows the modern editor convention (VS Code, Zed): muted
// chrome over a dark surface, a single accent.
case class Theme(
    chrome: String,      // top bars
    surface: String,     // the main content background
    panel: String,       // menus, side columns
    border: String,
    text: String,
    textMuted: String,
    accent: String,
    accentHover: String,
    statusAccent: String,
    danger: String,
    hover: String,       // list-item hover
    active: String,      // the selected item
    selection: String,   // text/row selection
    fontUi: String,
    fontMono: String)

object Theme {
  val dark = Theme(
    chrome = "#3c3c3c",
    surface = "#1e1e1e",
    panel = "#252526",
    border = "#2d2d30",
    text = "#cccccc",
    textMuted = "#9d9d9d",
    accent = "#0e639c",
    accentHover = "#1177bb",
    statusAccent = "#007acc",
    danger = "#f14c4c",
    hover = "#2a2d2e",
    active = "#04395e",
    selection = "#264f78",
    fontUi = "'OpenMono', 'Segoe UI', system-ui, sans-serif",
    fontMono = "'OpenMono', Consolas, 'Cascadia Mono', monospace")
}

// The rules inline styles can't express — hover states, scrollbars —
// as a <style> element. Whoever composes the widgets emits it once near
// the root; the opl-* classes the builders mark their elements with
// resolve from it.
def stylesheet(t: Theme): View[Nothing] =
  el("style")(text(s"""
    |.opl-btn { border: none; border-radius: 4px; padding: 3px 10px;
    |  font-family: ${t.fontUi}; font-size: 12px; cursor: pointer;
    |  background: transparent; color: ${t.text}; }
    |.opl-btn:hover { background: ${t.hover}; }
    |.opl-btn-primary { background: ${t.accent}; color: #ffffff; }
    |.opl-btn-primary:hover { background: ${t.accentHover}; }
    |.opl-btn-active { background: ${t.hover}; }
    |.opl-item:hover { background: ${t.hover}; }
    |.opl-item-active { background: ${t.active}; }
    |::placeholder { color: ${t.textMuted}; }
    |::-webkit-scrollbar { width: 10px; height: 10px; }
    |::-webkit-scrollbar-thumb { background: #424242; border-radius: 5px;
    |  border: 2px solid transparent; background-clip: content-box; }
    |::-webkit-scrollbar-track { background: transparent; }
    |* { scrollbar-width: thin; scrollbar-color: #424242 transparent; }
    |""".stripMargin))
