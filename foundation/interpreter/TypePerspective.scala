package opelan.foundation.interpreter

import opelan.foundation.document.{DetachedNode, ExternalNodeReference, NodeData}

// The machine-owned meta-perspective: a definition node folded under it
// yields the Type it declares. All other perspective changes are parameters
// from outside or calls authored inside meanings.
//
// The default: a runtime seeded without a type decode can't read any
// referenced def — a gap, not a throw. The real decode is langdef's
// (the meta vocabulary it matches on lives there), seeded into the
// RuntimeCache by the host (defTypePerspective).
val missingTypePerspective: Perspective[Either[BadDefinition, Type]] =
  new Perspective {
    val id = typePerspectiveRef
    def run(meaning: Meaning): Either[BadDefinition, Type] =
      Left(BadDefinition.Malformed("type decode not seeded"))
    def compiled(ref: ExternalNodeReference) = ???
  }

// The type-meaning a native seeds for itself: a node applying the
// construct reassembles to "applies this construct" — the structural
// projection the def decode reads (the head names the construct;
// the children are the folded arguments).
def typeProjection(construct: ExternalNodeReference): NodeInterpreter =
  new NodeInterpreter {
    def interpret(ref: ExternalNodeReference,
        children: List[Meaning]): Meaning =
      DetachedNode(NodeData.applyRef(construct), children)
  }

// The same projection as a declared meaning, synthesized for decoded
// defs — `form(quote(def), use(0), …, use(n-1))`: an application of
// the def evaluates to "applies this definition" with its arguments.
// quote keeps the def ref data-side (evaluating it would apply it);
// the use slots substitute the application's arguments.
def selfProjectionMeaning(
    definition: ExternalNodeReference, arity: Int): Meaning =
  DetachedNode(NodeData.applyRef(formDefRef),
    DetachedNode(NodeData.applyRef(quoteDefRef),
      List(DetachedNode.leaf(NodeData.applyRef(definition)))) ::
    (0 until arity).toList.map(i =>
      DetachedNode(NodeData.applyRef(useDefRef),
        List(DetachedNode.leaf(NodeData.IntData(i))))))

// The argument slots of a decoded def — a Product shape's elements.
def arityOf(t: Type): Int = t.shape match {
  case Shape.Product(elements) => elements.length
  case _ => 0
}
