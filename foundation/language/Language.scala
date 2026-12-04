package opelan.foundation.language

import opelan.foundation.document._
import opelan.foundation.grammar.SpannedTree

// A language gives meaning to a document type: it knows how to interpret
// the content subtree of a typed document. For now languages are defined
// in Scala; later each definition will itself be a document and the ref
// will point at real content (bootstrapping).
//
// A language's derived views are rendered as view trees — detached
// document data in the foundation/view vocabulary — and the ui layer
// interprets them into Views. The structural "editor" view is generic
// and needs no language support, so it is not listed in `views`.
trait Language {

  // Identity: the external reference typed documents use to name this
  // language. documentUrl names the (future) definition document and
  // nodeId picks the type within it.
  def typeRef: ExternalNodeReference

  def name: String

  // Derived views the language supports (e.g. "print", "eval"). The
  // list is the perspective menu the UI presents for documents of this
  // language; the first entry is the default a host falls back to when
  // a requested view doesn't exist here.
  def views: List[String]

  def defaultView: Option[String] = views.headOption

  // Render a derived view of the typed document's content as a view
  // tree. Left for genuine failures (no content, wrong type), Right
  // otherwise — a gap-blocked result is a GapData node in the tree, not
  // an error. Emitted nodes may carry SourceRef provenance so the view
  // can point back at the document nodes that produced them.
  def render(view: String, doc: Document[NodeData]): Either[String, DetachedNode[NodeData]]

  // Text syntax, if the language has one: parse text into a content
  // subtree. Recovering parsers return Some even for malformed input,
  // embedding gaps (GapData nodes) where the text does not fit.
  def parse(text: String): Option[DetachedNode[NodeData]] = None

  // Input grammar, if the language's views emit "input" elements: parse
  // text committed in a projected editor into a replacement subtree for
  // the node it edits. None = the language's views are read-only.
  def parseInput(text: String): Option[DetachedNode[NodeData]] = None

  // A view's `action:` element clicked: `command` names a document
  // operation the language interprets against the node it was emitted
  // for — a whole-document edit (a sheet's row/column add/remove), not
  // a single node's rewrite like parseInput. None = read-only.
  def commitAction(
      id: Int, command: String,
      doc: Document[NodeData]): Option[Document[NodeData]] = None

  // A projected input commit through the host's per-input sessions, so
  // re-editing an input reparses in proportion to the edit. Its content
  // must equal `parseInput`'s; the default parses whole.
  def commitInput(id: Int, text: String, inputs: InputSessions)
      : Option[(DetachedNode[NodeData], InputSessions)] =
    parseInput(text).map((_, inputs))

  // The text syntax as an incremental parser, if the language has one:
  // the text surface keeps a TextSession over it, so an edit reparses in
  // proportion to its size. Its content must equal `parse`'s.
  def textSyntax: Option[TextSyntax] = None

  // The `edit` view's free-text surface, when the language has one:
  // line decorations for the editor and optionally a live preview
  // rendered beside it. None — `edit` renders its view tree.
  def editSurface: Option[EditSurface] = None

  // Whether `edit` resolves to a real surface for this language — a
  // listed view, or a free-text surface the pane mounts. A language
  // without it opens on its `defaultView` instead (a sheet's `sheet`).
  def offersEdit: Boolean =
    views.contains("edit") || editSurface.isDefined

  // `parse` reporting the span of text each node it builds covers —
  // the text surface's provenance (TextProvenance). A host carries
  // per-character owners across keystrokes and hands the matches to
  // the commit as hints. Default: none — the host commits untracked.
  def parseSpanned(text: String): Option[SpannedTree[NodeData]] = None

  // A committed content subtree's finishing pass — run after a text- or
  // input-surface commit rewrote `rootId`'s subtree in place: a language
  // points the references text can't carry at their nodes (lang:
  // relinks placeholder uses and term constructs). Default: none.
  def linkCommitted(
      doc: Document[NodeData], rootId: Int): Document[NodeData] = doc

  // Render with the host's remembered gap attempts, so gaps are
  // retried only when a language change touched a rule they consulted.
  // `docUrl` is the shown document's own URL — its stored identity,
  // when the host knows it (a def doc's URL is the language it defines).
  def renderWith(view: String, doc: Document[NodeData], retry: GapRetry,
      docUrl: Option[String] = None)
      : Either[String, DetachedNode[NodeData]] = render(view, doc)

  // Remember a parse attempt for each gap in `doc` (reusing `retry`'s
  // attempts where a language change left them valid).
  def rememberGaps(doc: Document[NodeData], retry: GapRetry): GapRetry =
    retry

  // The document `typeRef` names: the language's own definition,
  // seeded into the document store so following a typed document's
  // type ref lands on a real node. A stored lang: doc is authoritative
  // — store-first resolution interprets it as the language — and this
  // implementation is the registry fallback for a store without it.
  def langDoc: Document[NodeData]
}
