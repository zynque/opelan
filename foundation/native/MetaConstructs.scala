package opelan.foundation.native

import opelan.foundation.interpreter._

// Machine-owned meta-constructs, registered so their refs resolve to defs
// with shapes. use/quote/form carry no eval impl: their behavior is built
// into the evaluator (intercepted before dispatch), so reaching them
// through ordinary dispatch correctly produces a MissingPerspective gap.
val anyType = Type(Shape.Any, anyDefRef, Map.empty)
val useType = Type(Shape.Product(List(intDefRef)), useDefRef, Map.empty)
val quoteType = Type(Shape.Product(List(anyDefRef)), quoteDefRef, Map.empty)
val formType = Type(Shape.Any, formDefRef, Map.empty)

// Every native seeds its type projection — under the type fold a node
// applying the construct reassembles to "applies this construct".
val metaConstructReferents: Map[Int, Referent] = Map(
  anyDefRef.nodeId -> Referent.Native(anyType,
    Map(typePerspectiveRef -> typeProjection(anyDefRef))),
  useDefRef.nodeId -> Referent.Native(useType,
    Map(typePerspectiveRef -> typeProjection(useDefRef))),
  quoteDefRef.nodeId -> Referent.Native(quoteType,
    Map(typePerspectiveRef -> typeProjection(quoteDefRef))),
  formDefRef.nodeId -> Referent.Native(formType,
    Map(typePerspectiveRef -> typeProjection(formDefRef))))
