package opelan.foundation.native

import opelan.foundation.document.DetachedNode
import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference
import opelan.foundation.interpreter._

// Foundational arithmetic: natives over IntData meanings, seeded under
// opelan:foundation. Vocabulary def ids live at 10+; ids 0-9 are reserved
// for machine-owned defs (eval, type perspective, use, quote).

val intDefId = 10
val addDefId = 11
val subDefId = 12
val mulDefId = 13
val divDefId = 14
val negDefId = 15

val intDefRef = ExternalNodeReference(foundationUrl, 0, intDefId)
val addDefRef = ExternalNodeReference(foundationUrl, 0, addDefId)
val subDefRef = ExternalNodeReference(foundationUrl, 0, subDefId)
val mulDefRef = ExternalNodeReference(foundationUrl, 0, mulDefId)
val divDefRef = ExternalNodeReference(foundationUrl, 0, divDefId)
val negDefRef = ExternalNodeReference(foundationUrl, 0, negDefId)

val intType = Type(Shape.Product(Nil), intDefRef, Map.empty)

// A seeded native def over ints: f receives the IntData payloads of the
// evaluated children; failures become EvaluationError gaps, never throws.
def intsDef(id: Int, f: List[Int] => Int): (Int, Referent) = {
  val ref = ExternalNodeReference(foundationUrl, 0, id)
  val impl = new NodeInterpreter {
    def interpret(ref: ExternalNodeReference, children: List[Meaning]): Meaning = {
      val args = children.map(_.data).collect { case NodeData.IntData(n) => n }
      try DetachedNode.leaf(NodeData.IntData(f(args)))
      catch { case e: RuntimeException =>
        gapMeaning(InterpretationGap.EvaluationError(e.getMessage)) }
    }
  }
  id -> Referent.Native(
    Type(Shape.Product(List(intDefRef, intDefRef)), ref, Map.empty),
    Map(evalDefRef -> impl))
}

val arithmeticReferents: Map[Int, Referent] = Map(
  intDefId -> Referent.Native(intType, Map.empty),
  intsDef(addDefId, _.sum),
  intsDef(subDefId, _.reduce(_ - _)),
  intsDef(mulDefId, _.product),
  intsDef(divDefId, _.reduce(_ / _)),
  intsDef(negDefId, xs => -xs.head))
