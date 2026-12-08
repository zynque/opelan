package opelan.foundation.native

import opelan.foundation.interpreter._

// Machine-owned meta-constructs, registered so their refs resolve to defs
// with shapes. They carry no natives: their eval behavior is built into the
// evaluator (use/quote are intercepted before dispatch), so reaching them
// through ordinary dispatch correctly produces a MissingPerspective gap.
val anyType = Type(Shape.Any, anyDefRef, Map.empty)
val useType = Type(Shape.Product(List(intDefRef)), FoundationConstructs.use, Map.empty)
val quoteType = Type(Shape.Product(List(anyDefRef)), FoundationConstructs.quote, Map.empty)

val metaConstructReferents: Map[Int, Referent] = Map(
  anyDefId -> Referent.Native(anyType, Map.empty),
  FoundationConstructs.useDefId -> Referent.Native(useType, Map.empty),
  FoundationConstructs.quoteDefId -> Referent.Native(quoteType, Map.empty))
