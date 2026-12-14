package opelan.foundation.document.store

import opelan.foundation.document._
import opelan.foundation.document.typed._

// Names are projections: a document stores which node it refers to, and
// the name shown for a reference is read from the referenced definition
// at display time — so renaming a definition renames every use.

// A definition's name: a string-valued node names itself (a declared
// construct in a meaning is its own name); otherwise its first string
// child (a vocabulary entry reads term("mul", fixed 2)); a document
// root's name is its label.
def definitionName(doc: Document[NodeData], id: Int): Option[String] =
  if (id == doc.rootId) Store.labelOf(doc)
  else doc.getNode(id).flatMap(n => n.data match {
    case NodeData.StringData(s) => Some(s)
    case _ => doc.childrenOf(id).iterator.flatMap(doc.getNode)
      .map(_.data).collectFirst { case NodeData.StringData(s) => s }
  })

// The name of the node `ref` addresses, read at the document's head so a
// rename shows at once; the pinned version answers when the head no
// longer has the node. `ambient` names refs into documents the store
// never holds — foundation primitives and placeholders, which name
// themselves outside the document layer (the caller supplies it;
// document/store can't see langdef).
def nameOfRef(store: Store, ref: ExternalNodeReference,
    ambient: ExternalNodeReference => Option[String] = _ => None): Option[String] =
  ambient(ref).orElse(
    store.head(ref.documentUrl)
      .filter(_._2.getNode(ref.nodeId).isDefined)
      .orElse(store.get(ref.documentUrl, ref.documentVersionId)
        .map(ref.documentVersionId -> _))
      .flatMap { case (_, d) => definitionName(d, ref.nodeId) })

// The name to show for a reference node in `doc`: external and imported
// refs resolve through the store (or `ambient`), internal ones locally.
def refName(store: Store, doc: Document[NodeData], id: Int,
    ambient: ExternalNodeReference => Option[String] = _ => None): Option[String] =
  externalRefOf(doc, id) match {
    case Some(r) => nameOfRef(store, r, ambient)
    case None => doc.getNode(id).map(_.data).collect {
      case NodeData.Ref(_, NodeData.RefTarget.Internal(t)) => t
    }.flatMap(definitionName(doc, _))
  }
