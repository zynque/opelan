package opelan.foundation.document

// The two textual forms of node data — the single home for NodeData<->text:
//
//   outline — the persisted surface syntax of Outline.render/parse:
//     "abc"   string       42 / 1.5        int / float
//     ref:5   apply int.   ref:url@v#n     apply ext.
//     link:5  bind int.    link:url@v#n    bind ext.
//     use:5   use int.     use:url@v#n     use ext.
//     src:5   source       ?text           gap
//     bare    string
//
//   edit    — the editor's row display and edit-box syntax:
//     "abc"   string       42 / 1.5        int / float
//     &5      apply int.   ext:url@v#n     apply ext.
//     src:5   source       ?text           gap
//     bare    string        (link:/use: as in outline)
//
// The syntaxes differ only in apply-ref display; scalars are shared.
// `import:url@v#n` parses as a use ref — the pre-kind spelling.
object NodeDataText {

  // -- outline syntax -------------------------------------------------

  def show(data: NodeData): String = data match {
    case NodeData.StringData(s) => s"\"$s\""
    case NodeData.IntData(i)    => i.toString
    case NodeData.FloatData(f)  => f.toString
    case NodeData.Ref(kind, target) => s"${kindText(kind)}:${targetText(target)}"
    case NodeData.SourceRef(id)     => s"src:$id"
    case NodeData.GapData(text)     => s"?$text"
  }

  def parse(text: String): NodeData = text match {
    case s if s.length >= 2 && s.startsWith("\"") && s.endsWith("\"") =>
      NodeData.StringData(s.substring(1, s.length - 1))
    case s if s.startsWith("?") => NodeData.GapData(s.drop(1))
    case s if s.startsWith("ref:")   => refData("ref:", s, NodeData.RefKind.Apply)
    case s if s.startsWith("link:")  => refData("link:", s, NodeData.RefKind.Bind)
    case s if s.startsWith("use:")   => refData("use:", s, NodeData.RefKind.Use)
    case s if s.startsWith("import:") => refData("import:", s, NodeData.RefKind.Use)
    case s if s.matches("src:\\d+") => NodeData.SourceRef(s.drop(4).toInt)
    case s => scalar(s)
  }

  // -- edit-box syntax ------------------------------------------------

  def showEdit(data: NodeData): String = data match {
    case NodeData.Ref(NodeData.RefKind.Apply,
        NodeData.RefTarget.Internal(id)) => s"&$id"
    case NodeData.Ref(NodeData.RefKind.Apply,
        NodeData.RefTarget.External(ref)) => s"ext:${refText(ref)}"
    case other => show(other)
  }

  def parseEdit(text: String): NodeData =
    if (text.matches("&\\d+")) NodeData.applyRef(text.drop(1).toInt)
    else if (text.matches("ext:.+@\\d+#\\d+"))
      NodeData.applyRef(parseRef(text.drop(4)))
    else if (text.matches("src:\\d+")) NodeData.SourceRef(text.drop(4).toInt)
    else if (text.startsWith("?")) NodeData.GapData(text.drop(1))
    else if (text.matches("(ref|link|use|import):.+")) parse(text)
    else scalar(text)

  // -- shared ----------------------------------------------------------

  // The shared tail of both parses: numbers, else a bare string.
  private def scalar(s: String): NodeData =
    if (s.matches("-?\\d+")) NodeData.IntData(s.toInt)
    else if (s.matches("-?\\d*\\.\\d+")) NodeData.FloatData(s.toDouble)
    else NodeData.StringData(s)

  private def kindText(kind: NodeData.RefKind): String = kind match {
    case NodeData.RefKind.Apply => "ref"
    case NodeData.RefKind.Bind  => "link"
    case NodeData.RefKind.Use   => "use"
  }

  private def targetText(target: NodeData.RefTarget): String = target match {
    case NodeData.RefTarget.Internal(id) => id.toString
    case NodeData.RefTarget.External(r)  => refText(r)
  }

  private def refData(
      prefix: String, s: String, kind: NodeData.RefKind): NodeData = {
    val body = s.drop(prefix.length)
    val target =
      if (body.matches("\\d+")) NodeData.RefTarget.Internal(body.toInt)
      else NodeData.RefTarget.External(parseRef(body))
    NodeData.Ref(kind, target)
  }

  private def refText(ref: ExternalNodeReference): String =
    s"${ref.documentUrl}@${ref.documentVersionId}#${ref.nodeId}"

  // "url@v#n" — parsed from the right so the url may itself contain
  // '@' or '#'.
  private def parseRef(body: String): ExternalNodeReference =
    ExternalNodeReference(
      body.take(body.lastIndexOf('@')),
      body.substring(body.lastIndexOf('@') + 1, body.lastIndexOf('#')).toInt,
      body.drop(body.lastIndexOf('#') + 1).toInt)
}

// A value's display form: a whole float prints without a fraction
// ("3", not "3.0"), and decimals are display-rounded — stored values
// stay exact, the shown number drops float noise (Num.show's rule).
def valueText(d: NodeData): String = d match {
  case NodeData.IntData(v)   => v.toString
  case NodeData.FloatData(v) =>
    val r = if (v.isWhole) v else math.round(v * 1e10) / 1e10
    if (r.isWhole && r.abs < 1e15) r.toLong.toString else r.toString
  case NodeData.StringData(s) => s
  case other                  => NodeDataText.show(other)
}
