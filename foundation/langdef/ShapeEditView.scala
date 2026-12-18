package opelan.foundation.langdef

import opelan.foundation.document._
import opelan.foundation.document.typed.{externalRefOf, sameNode}
import opelan.foundation.document.store.{Store, definitionName}
import opelan.foundation.interpreter._
import opelan.foundation.langdef.doc.defTermName
import opelan.foundation.view.ViewTree._

// The shape-derived universal editor (PLAN, the interpretation path):
// each node's head ref resolves to its Type through the runtime cache;
// the Type's shape decides the editor — a Product is labeled fields
// (its slots typed by the def's `where` terms), a Sum a variant
// chooser plus the chosen variant's own editor, a ListOf add/remove/
// move rows, leaf data a literal input. A slot no child fills renders
// as a structural gap with an insert affordance; commits and commands
// come back through the host's input/action channels (`shape:*`
// commands are universal — ShapeEditAction).
def shapeEditView(store: Store)(
    doc: Document[NodeData], id: Int,
    docUrl: Option[String]): DetachedNode[NodeData] = {
  val cache = defRuntimeCache(store)
  val url = docUrl.getOrElse("opelan:working/unnamed")
  cache.putWorking(url, doc)
  nodeView(id, doc, url, cache)
}

private def nodeView(
    id: Int, doc: Document[NodeData], url: String,
    cache: RuntimeCache): DetachedNode[NodeData] =
  doc.getNode(id) match {
    case None => gap("?missing")
    case Some(node) => node.data match {
      case NodeData.Ref(NodeData.RefKind.Apply, target) =>
        typeOf(target, url, cache) match {
          case Some(t) => typedView(t, id, doc, url, cache)
          case None    => genericView(id, node, doc, url, cache)
        }
      // A use/bind ref is an indirection, not an application — display
      // its resolved name when known; the structural editor owns ref surgery.
      case NodeData.Ref(_, _) =>
        from(id, styled("term", txt(refDisplayName(id, node.data, doc, cache))))
      case NodeData.GapData(t) =>
        input(id, gap(if (t.isEmpty) "" else s"?$t"))
      case _ =>
        input(id, txt(leafEditText(node.data)))
    }
  }

// A node whose head is a resolved construct: its shape lays out the
// editor, its children fill the slots positionally.
private def typedView(
    t: Type, id: Int, doc: Document[NodeData], url: String,
    cache: RuntimeCache): DetachedNode[NodeData] =
  t.shape match {
    case Shape.Product(elements) =>
      val children = doc.childrenOf(id)
      val slotCount = elements.length max children.length
      // Slot labels name the slot's declared type — worth a column
      // only when a `where` constrains one; `any` is no information.
      val labeled = elements.exists(r => !sameNode(r, anyDefRef))
      block(
        from(id, heading(styled("term", txt(nameOf(t, cache))))),
        grid((0 until slotCount).map(i => {
          val label = if (labeled)
            List(cell(styled("marker", txt(slotLabel(elements, i, cache)))))
          else Nil
          row(label :+
            cell(slotView(children.lift(i), elements.lift(i),
              i, id, doc, url, cache))*)
        })*))
    case Shape.ListOf(elem) =>
      val children = doc.childrenOf(id)
      val last = children.length - 1
      val rows = children.zipWithIndex.map { case (cid, i) =>
        val buttons =
          Option.when(i > 0)(action(cid, "shape:up", txt("↑"))).toList ++
          Option.when(i < last)(action(cid, "shape:down", txt("↓"))).toList ++
          List(action(cid, "shape:remove", txt("−")))
        row(
          controls(buttons*),
          cell(slotView(Some(cid), Some(elem), i, id, doc, url, cache)))
      }
      val body = Option.when(rows.nonEmpty)(grid(rows*)).toList
      block(
        (from(id, heading(styled("term", txt(nameOf(t, cache))))) :: body) :+
          flow(action(id, "shape:add", txt("+ row")))*)
    case Shape.Sum(variants) =>
      // A sum-typed node's head applies one of the variants — the
      // chooser rewrites it, then the node's own children render as
      // the variant's slots.
      block(
        flow(variants.map(v =>
          action(id, s"shape:choose|${refText(v)}",
            txt(nameOfRef(v, cache))))*),
        grid(doc.childrenOf(id).map(cid =>
          row(cell(nodeView(cid, doc, url, cache))))*))
    case Shape.Any =>
      namedGenericView(nameOf(t, cache), id, doc.getNode(id).get, doc, url, cache)
  }

// A slot's editor: the filled child renders by its own head's shape; an
// unfilled one shows a gap and an insert affordance (a variant choice
// where the slot type is a Sum).
private def slotView(
    child: Option[Int], slotType: Option[ExternalNodeReference],
    index: Int, parentId: Int, doc: Document[NodeData], url: String,
    cache: RuntimeCache): DetachedNode[NodeData] = {
  val picker = slotType
    .flatMap(r => typeOf(NodeData.RefTarget.External(r), url, cache))
    .flatMap(t => t.shape match {
      case Shape.Sum(variants) => Some(variants)
      case _                   => None
    })
  child match {
    // A filled sum-typed slot: the chooser stays visible — picking
    // another variant rewrites the child's head — above the child's
    // own editor.
    case Some(cid) => picker match {
      case Some(variants) =>
        block(
          flow(variants.map(v =>
            action(cid, s"shape:choose|${refText(v)}",
              txt(nameOfRef(v, cache))))*),
          nodeView(cid, doc, url, cache))
      case None => nodeView(cid, doc, url, cache)
    }
    case None => picker match {
      case Some(variants) =>
        flow((gap("?") +: variants.map(v =>
          action(parentId, s"shape:pick|$index|${refText(v)}",
            txt(nameOfRef(v, cache)))))*)
      case None =>
        flow(gap("?"),
          action(parentId, s"shape:insert|$index", txt("+")))
    }
  }
}

// A node whose head resolves to no Type (a stale ref, a `use` inside
// meaning text): its resolved name as a label, its children plainly.
private def genericView(
    id: Int, node: Node[NodeData], doc: Document[NodeData],
    url: String, cache: RuntimeCache): DetachedNode[NodeData] =
  namedGenericView(refDisplayName(id, node.data, doc, cache), id, node, doc, url, cache)

private def namedGenericView(
    name: String, id: Int, node: Node[NodeData], doc: Document[NodeData],
    url: String, cache: RuntimeCache): DetachedNode[NodeData] =
  block(
    from(id, heading(styled("term", txt(name)))),
    grid(node.childIds.map(cid =>
      row(cell(nodeView(cid, doc, url, cache))))*))

private def leafEditText(data: NodeData): String = data match {
  case NodeData.StringData(s) => s
  case other                  => NodeDataText.showEdit(other)
}

private def refDisplayName(
    id: Int, data: NodeData, doc: Document[NodeData],
    cache: RuntimeCache): String =
  externalRefOf(doc, id).map(nameOfRef(_, cache))
    .orElse(data match {
      case NodeData.Ref(_, NodeData.RefTarget.External(r)) =>
        Some(nameOfRef(r, cache))
      case NodeData.Ref(_, NodeData.RefTarget.Internal(target)) =>
        defTermName(doc, target).orElse(definitionName(doc, target))
      case _ => None
    })
    .getOrElse(NodeDataText.showEdit(data))

private def typeOf(
    target: NodeData.RefTarget, url: String,
    cache: RuntimeCache): Option[Type] = {
  val referent: Option[Referent] = target match {
    case NodeData.RefTarget.Internal(id) =>
      cache.documentCaches.get(url -> workingVersion).map(dc =>
        dereferenceInternal(id, Set.empty, dc, cache))
    case NodeData.RefTarget.External(r) =>
      Some(dereferenceExternal(r, Set.empty, cache))
  }
  referent.collect {
    case Referent.Definition(t) => t
    case Referent.Native(t, _)  => t
  }
}

private def slotLabel(
    elements: List[ExternalNodeReference], i: Int,
    cache: RuntimeCache): String =
  elements.lift(i).map(r => nameOfRef(r, cache)).getOrElse(s"#$i")

private def nameOf(t: Type, cache: RuntimeCache): String =
  nameOfRef(t.definition, cache)

// The display name a ref stands for: an ambient term's name, a
// machine-owned or seeded foundation id, else the construct-form name
// its definition declares, else its locator.
private def nameOfRef(
    ref: ExternalNodeReference, cache: RuntimeCache): String =
  ambientTermOf(ref).map(_.name)
    .orElse(Option.when(ref.documentUrl == foundationUrl)(
      foundationNames.getOrElse(ref.nodeId, "")).filter(_.nonEmpty))
    .orElse(cache.documentCacheFor(ref).flatMap(dc =>
      defTermName(dc.document, ref.nodeId)
        .orElse(definitionName(dc.document, ref.nodeId))))
    .getOrElse(s"${ref.documentUrl}#${ref.nodeId}")

// The opelan:foundation ids' names — the table is seeded, never read,
// so the names live here (append-only like the ids).
private val foundationNames: Map[Int, String] = Map(
  evalPerspectiveRef.nodeId -> "eval",
  typePerspectiveRef.nodeId -> "type",
  evalDefRef.nodeId -> "eval",
  typeDefRef.nodeId -> "type",
  useDefRef.nodeId -> "use",
  quoteDefRef.nodeId -> "quote",
  anyDefRef.nodeId -> "any",
  formDefRef.nodeId -> "form",
  intDefRef.nodeId -> "int",
  addDefRef.nodeId -> "add",
  subDefRef.nodeId -> "sub",
  mulDefRef.nodeId -> "mul",
  divDefRef.nodeId -> "div",
  negDefRef.nodeId -> "neg")

private def refText(r: ExternalNodeReference): String =
  s"${r.documentUrl}@${r.documentVersionId}#${r.nodeId}"
