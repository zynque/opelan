# `ui/widgets/` — design

Composable chrome for the fp runtime, styled after modern editors
(VS Code, Zed). Everything is a pure `View[I]` builder parameterized on
the host's input type — nothing here knows about the workbench.

- `Theme` — the palette as a value, handed to every builder; `dark`
  follows the muted-chrome-over-dark-surface convention. `stylesheet`
  renders the rules inline styles can't express (hover states,
  scrollbars) as a `<style>` element — emit it once near the app root.
- `Menu` — a menu is *data*: `MenuSection`s of `MenuItem`s, each item
  carrying the input its click emits plus presentational flags
  (detail, hint, active, disabled). `menu(open, toggle, dismiss)`
  composes the whole dropdown — hamburger trigger, dismiss scrim,
  anchored panel — while `menuButton`, `menuPanel`, `menuItem`,
  `menuHeader`, `menuDivider` are the parts for custom composition.
  Because sections are ordinary values rather than DOM or component
  internals, an opelan definition can later enumerate them itself.
- `Chrome` — `headerBar`/`toolBar`/`footerBar`/`statusBar` containers,
  `button` (ghost/primary/danger, with an `active` toggle state), and
  `flexSpacer`.
