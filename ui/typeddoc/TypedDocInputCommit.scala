package opelan.ui.typeddoc

import opelan.examples.{implsFor, languageForDoc}
import opelan.foundation.document._
import opelan.foundation.document.typed._
import opelan.foundation.langdef.{
  commitMetaInput, enclosingRuleId, shapeAction, Impls}
import opelan.foundation.langdef.doc.{
  langDefFromDocument, linkRuleUses, metaConsOf}
import opelan.foundation.language.docText
import opelan.ui.editor.DocPush
import opelan.ui.fp.Update
import TypedDocOutput._

// A projected input edit: parse through the doc's language — via the
// pane's per-input session, so re-editing an input reparses in proportion
// to the edit — and commit the content in place. The node's id
// survives, and so do the ids of every child whose content didn't
// change (commitContent). An unchanged commit — e.g. a blur with no
// edit — is a no-op, so projections can't churn versions. Parsed
// constructs arrive as inline refs; the commit imports them
// (internalizeRefs).
private[typeddoc] def commitInputText(
    m: TypedDocModel, id: Int,
    text: String): Update[TypedDocModel, TypedDocOutput, TypedDocInput] = {
  // The universal editor formats leaves with NodeDataText (unquoted
  // strings) and commits through its inverse; derived views commit
  // through the language's projected input grammar.
  val parsed =
    if (m.view == DocView.Universal)
      Some(DetachedNode.leaf(NodeDataText.parseEdit(text)), m.inputSessions)
    else
      commitMetaInput(m.doc, m.docUrl.getOrElse(""), id, text,
          m.inputSessions, metaImpls(m, id))
        .orElse(languageForDoc(m.doc, m.store)
          .flatMap(_.commitInput(id, text, m.inputSessions)))
        .orElse(Some(DetachedNode.leaf(NodeDataText.parseEdit(text)),
          m.inputSessions))
  parsed match {
    case Some((content, _)) if unchangedInput(m.doc, id, content) =>
      Update(m)
    case Some((content, sessions)) =>
      commitContent(id, content, m.doc)
          .flatMap(internalizeRefs(_, id))
          .map(d => linkRuleUses(d, enclosingRuleId(d, id))) match {
        case Right(d) =>
          val msg = "Input updated"
          val live = reachableIds(d)
          Update(
            m.copy(
              doc = d, pushedDoc = d, pushedSelect = None,
              pushMode = DocPush.Merge("Input edit"),
              text = docText(d, langFor(m)), textEpoch = m.textEpoch + 1,
              status = msg, inputSessions = sessions.retain(live)),
            Vector(DocChanged(d), Status(msg)))
        case Left(err) =>
          Update(m.copy(status = err), Vector(Status(err)))
      }
    case None =>
      Update(m.copy(status = "No input grammar"),
        Vector(Status("No input grammar")))
  }
}

// An `action:` element's command: the document's language interprets
// it as a whole-document edit (Language.commitAction — a sheet's
// row/column add/remove), the doc replaced wholesale and mirrored out.
private[typeddoc] def commitActionInput(
    m: TypedDocModel, id: Int,
    command: String): Update[TypedDocModel, TypedDocOutput, TypedDocInput] =
  (shapeAction(m.doc, id, command)
    .orElse(languageForDoc(m.doc, m.store)
      .flatMap(_.commitAction(id, command, m.doc)))) match {
    case Some(d) =>
      val msg = "Document updated"
      Update(
        m.copy(doc = d, pushedDoc = d, pushedSelect = None,
          pushMode = DocPush.Merge("Action"), status = msg,
          text = docText(d, langFor(m)), textEpoch = m.textEpoch + 1,
          inputSessions = m.inputSessions.retain(reachableIds(d))),
        Vector(DocChanged(d), Status(msg)))
    case None =>
      Update(m.copy(status = "No action handler"),
        Vector(Status("No action handler")))
  }

// The impls a `definition`/`meaning` commit needs to desugar phrase
// meanings
// through the def's own syntax — the doc being edited is the def, so
// its lexicon comes from the foundational bundle the def names.
private def metaImpls(m: TypedDocModel, id: Int): Impls =
  if (metaConsOf(m.doc, id).exists(Set("definition", "meaning")))
    m.docUrl.map(u => implsFor(langDefFromDocument(u, m.doc)))
      .getOrElse(Impls())
  else Impls()

// An input commit that reproduces the node's current content (compared
// with its imports inlined, as the parser writes constructs).
private def unchangedInput(
    d: Document[NodeData], id: Int, content: DetachedNode[NodeData]): Boolean =
  extractExternalized(d, id).contains(content)
