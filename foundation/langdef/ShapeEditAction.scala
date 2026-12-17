package opelan.foundation.langdef

import opelan.foundation.document._

// The universal editor's `action:` commands — structural document ops
// that need no language support. Commands are `shape:`-namespaced so
// they can't collide with a language's own actions; fields after the
// verb are `|`-separated. The target is the node the action was
// emitted for (its `src`).
//
//   shape:add                 append a gap child (a list's "+ row")
//   shape:insert|i            insert a gap child at slot i
//   shape:pick|i|<ref>        insert a variant application at slot i
//   shape:choose|<ref>        rewrite the node's head to apply a variant
//   shape:remove              cut the node
//   shape:up / shape:down     move the node within its parent
//
// <ref> is `url@version#node` — what ShapeEditView's refText writes.
def shapeAction(
    doc: Document[NodeData], targetId: Int,
    command: String): Option[Document[NodeData]] =
  command.split("\\|", -1).toList match {
    case "shape:add" :: Nil =>
      insertGapChild(doc, targetId, doc.childrenOf(targetId).length)
    case "shape:insert" :: i :: Nil =>
      i.toIntOption.flatMap(insertGapChild(doc, targetId, _))
    case "shape:pick" :: i :: ref :: Nil =>
      (i.toIntOption, parseRef(ref)) match {
        case (Some(index), Some(r)) =>
          insertNode(
            DetachedNode(NodeData.applyRef(r), Nil), targetId, index, doc)
            .toOption
        case _ => None
      }
    case "shape:choose" :: ref :: Nil =>
      parseRef(ref).flatMap(r =>
        updateNodeData(targetId, NodeData.applyRef(r), doc).toOption)
    case "shape:remove" :: Nil =>
      cutNode(targetId, doc).toOption
    case "shape:up" :: Nil   => shift(doc, targetId, -1)
    case "shape:down" :: Nil => shift(doc, targetId, 1)
    case _ => None
  }

private def insertGapChild(
    doc: Document[NodeData], parentId: Int,
    index: Int): Option[Document[NodeData]] =
  insertNode(DetachedNode.leaf(NodeData.GapData("")), parentId,
    index, doc).toOption

private def shift(
    doc: Document[NodeData], id: Int,
    delta: Int): Option[Document[NodeData]] =
  doc.parentOf(id).flatMap { parentId =>
    val index = doc.childrenOf(parentId).indexOf(id)
    val to = index + delta
    Option.when(index >= 0 && to >= 0 &&
      to < doc.childrenOf(parentId).length)(
      moveNode(id, parentId, to, doc).toOption).flatten
  }

private def parseRef(s: String): Option[ExternalNodeReference] =
  s.split("@", -1) match {
    case Array(url, rest) => rest.split("#", -1) match {
      case Array(v, id) =>
        (v.toIntOption, id.toIntOption) match {
          case (Some(version), Some(nodeId)) =>
            Some(ExternalNodeReference(url, version, nodeId))
          case _ => None
        }
      case _ => None
    }
    case _ => None
  }
