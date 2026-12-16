package opelan.ui.widgets

import opelan.ui.fp._
import opelan.ui.fp.Dsl._

// A menu is plain data: titled sections of labelled items, each item
// carrying the input its click emits. Nothing here touches the DOM — a
// host (or later an opelan definition) enumerates the sections, the
// builders below turn them into a View.
case class MenuItem[I](
    label: String,
    input: I,
    detail: String = "",      // right-aligned annotation (version, shortcut)
    hint: String = "",        // tooltip
    active: Boolean = false,  // the item's check + highlight
    disabled: Boolean = false)

case class MenuSection[I](
    title: Option[String],
    items: Vector[MenuItem[I]])

// A self-contained dropdown: the trigger button and, while open, a
// scrim whose click dismisses plus the panel anchored beneath it.
def menu[I](
    open: Boolean, toggle: I, dismiss: I,
    theme: Theme = Theme.dark)(
    sections: MenuSection[I]*): View[I] =
  els("div", style("position: relative; display: inline-flex;"))(
    Vector(menuButton(open, toggle, theme)) ++
      (if (open)
        Vector(scrim(dismiss), menuPanel(theme)(sections*))
       else Vector.empty))

// A labelled dropdown: the trigger shows the current choice, the panel
// the alternatives — `menu`'s structure with a value where the icon was.
def dropdown[I](
    label: String, open: Boolean, toggle: I, dismiss: I,
    theme: Theme = Theme.dark)(
    sections: MenuSection[I]*): View[I] =
  els("div", style("position: relative; display: inline-flex;"))(
    Vector(
      el("button",
        Map(
          "class" -> ("opl-btn" + (if (open) " opl-btn-active" else "")),
          "style" -> "display: inline-flex; align-items: center; gap: 6px;"),
        events = on("click", toggle))(
        el("span")(text(label)),
        el("span",
          style(s"color: ${theme.textMuted}; font-size: 9px;"))(
          text("▾")))) ++
      (if (open)
        Vector(scrim(dismiss), menuPanel(theme)(sections*))
       else Vector.empty))

// The hamburger trigger.
def menuButton[I](
    open: Boolean, toggle: I, theme: Theme = Theme.dark): View[I] =
  el("button",
    Map(
      "class" -> ("opl-btn" + (if (open) " opl-btn-active" else "")),
      "title" -> "Menu",
      "style" -> "display: inline-flex; align-items: center; padding: 5px 7px;"),
    events = on("click", toggle))(
    els("span", style("display: flex; flex-direction: column; gap: 3px;"))(
      Vector.fill(3)(el("span",
        style(s"display: block; width: 14px; height: 2px; " +
          s"border-radius: 1px; background: ${theme.text};"))())))

// The anchored panel alone, for hosts that position and dismiss it
// themselves. Sections are separated by a divider.
def menuPanel[I](theme: Theme = Theme.dark)(
    sections: MenuSection[I]*): View[I] =
  els("div",
    style(
      s"position: absolute; top: calc(100% + 6px); left: 0; z-index: 100; " +
      s"min-width: 240px; max-height: 70vh; overflow: auto; padding: 5px 0; " +
      s"background: ${theme.panel}; border: 1px solid ${theme.border}; " +
      "border-radius: 6px; box-shadow: 0 6px 20px rgba(0,0,0,0.5); " +
      s"font-family: ${theme.fontUi}; font-size: 12.5px; " +
      s"color: ${theme.text};"))(
    sections.toVector.zipWithIndex.flatMap { case (s, i) =>
      (if (i > 0) Vector(menuDivider(theme)) else Vector.empty) ++
        sectionViews(s, theme)
    })

// One row: an alignment gutter the active check lands in, the label,
// and an optional right-aligned detail.
def menuItem[I](item: MenuItem[I], theme: Theme = Theme.dark): View[I] =
  els("div",
    Map(
      "class" -> ("opl-item" + (if (item.active) " opl-item-active" else "")),
      "style" -> (
        "display: flex; align-items: center; padding: 4px 12px 4px 8px; " +
        "white-space: nowrap; " +
        (if (item.disabled) s"color: ${theme.textMuted}; cursor: default;"
         else s"color: ${theme.text}; cursor: pointer;"))) ++
      (if (item.hint.nonEmpty) Map("title" -> item.hint) else Map.empty),
    events =
      if (item.disabled) Map.empty else on("click", item.input))(
    Vector(
      el("span", style("width: 16px; flex-shrink: 0;"))(
        text(if (item.active) "✓" else "")),
      el("span", style("flex: 1; padding-right: 18px;"))(text(item.label))) ++
      (if (item.detail.nonEmpty)
        Vector(el("span",
          style(s"color: ${theme.textMuted}; font-family: ${theme.fontMono}; " +
            "font-size: 11px;"))(text(item.detail)))
       else Vector.empty))

def menuHeader[I](title: String, theme: Theme = Theme.dark): View[I] =
  el("div",
    style(s"padding: 5px 12px 2px 26px; font-size: 10px; font-weight: 600; " +
      s"text-transform: uppercase; letter-spacing: 0.8px; " +
      s"color: ${theme.textMuted};"))(
    text(title))

def menuDivider[I](theme: Theme = Theme.dark): View[I] =
  el("div",
    style(s"height: 1px; margin: 4px 0; background: ${theme.border};"))()

// Fixed-size click-catcher behind the panel — clicking anywhere off the
// menu dismisses it.
private def scrim[I](dismiss: I): View[I] =
  el("div",
    Map("style" -> "position: fixed; inset: 0; z-index: 90;"),
    events = on("click", dismiss))()

private def sectionViews[I](
    s: MenuSection[I], theme: Theme): Vector[View[I]] =
  s.title.toVector.map(menuHeader(_, theme)) ++
    s.items.map(menuItem(_, theme))
