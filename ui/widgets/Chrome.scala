package opelan.ui.widgets

import opelan.ui.fp._
import opelan.ui.fp.Dsl._

// Bars and command buttons — the framing pieces a screen composes its
// menus and actions from. Like Menu, everything is a pure View builder
// parameterized on the host's input type.

enum ButtonStyle {
  case Ghost, Primary, Danger
}

// A compact command button for chrome rows. Colors resolve through the
// widget stylesheet's .opl-btn classes (emit `stylesheet(theme)` once at
// the app root); Danger keeps ghost chrome but paints the label.
def button[I](
    label: String, input: I,
    style: ButtonStyle = ButtonStyle.Ghost,
    active: Boolean = false,
    title: String = "",
    theme: Theme = Theme.dark): View[I] =
  el("button",
    Map(
      "class" -> ("opl-btn" +
        (if (style == ButtonStyle.Primary) " opl-btn-primary" else "") +
        (if (active) " opl-btn-active" else "")),
      "style" ->
        (if (style == ButtonStyle.Danger) s"color: ${theme.danger};" else "")) ++
      (if (title.nonEmpty) Map("title" -> title) else Map.empty),
    events = on("click", input))(
    text(label))

// The top chrome row — title bars. Owns its z-index so menus opened
// inside it layer over the content below.
def headerBar[I](theme: Theme = Theme.dark)(children: View[I]*): View[I] =
  els("div",
    style(s"display: flex; align-items: center; gap: 4px; height: 35px; " +
      s"padding: 0 8px; flex-shrink: 0; position: relative; z-index: 50; " +
      s"background: ${theme.chrome}; " +
      s"border-bottom: 1px solid ${theme.border}; color: ${theme.text}; " +
      s"font-family: ${theme.fontUi}; font-size: 12px;"))(
    children)

// A short secondary bar — in-pane toolbars, derived-view bars.
def toolBar[I](theme: Theme = Theme.dark)(children: View[I]*): View[I] =
  els("div",
    style(s"display: flex; align-items: center; gap: 6px; padding: 4px 10px; " +
      s"flex-shrink: 0; background: ${theme.panel}; " +
      s"border-bottom: 1px solid ${theme.border}; color: ${theme.text}; " +
      s"font-family: ${theme.fontUi}; font-size: 12px;"))(
    children)

// A muted bottom strip.
def footerBar[I](theme: Theme = Theme.dark)(children: View[I]*): View[I] =
  els("div",
    style(s"display: flex; align-items: center; gap: 8px; min-height: 22px; " +
      s"padding: 2px 10px; flex-shrink: 0; background: ${theme.panel}; " +
      s"border-top: 1px solid ${theme.border}; color: ${theme.textMuted}; " +
      s"font-family: ${theme.fontUi}; font-size: 12px;"))(
    children)

// The accent status strip — bottom-most, the one unmistakable IDE cue.
def statusBar[I](theme: Theme = Theme.dark)(children: View[I]*): View[I] =
  els("div",
    style(s"display: flex; align-items: center; gap: 8px; height: 22px; " +
      s"padding: 0 10px; flex-shrink: 0; background: ${theme.statusAccent}; " +
      s"color: #ffffff; font-family: ${theme.fontUi}; font-size: 12px;"))(
    children)

// Pushes what follows it to a bar's far edge.
def flexSpacer[I]: View[I] = el("div", style("flex: 1;"))()
