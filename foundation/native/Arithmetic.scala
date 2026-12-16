package opelan.foundation.native

import opelan.foundation.document.DetachedNode
import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference
import opelan.foundation.interpreter._

// Foundational arithmetic: natives over IntData meanings, seeded under
// opelan:foundation — addresses come from the foundation address table
// (opelan.foundation.interpreter).

val intType = Type(Shape.Product(Nil), intDefRef, Map.empty)

// A seeded native def over ints: f receives the IntData payloads of the
// evaluated children; failures become EvaluationError gaps, never throws.
// A gap child propagates — a gap inputs means a gap result.
def intsDef(defRef: ExternalNodeReference, f: List[Int] => Int): (Int, Referent) = {
  val impl = new NodeInterpreter {
    def interpret(ref: ExternalNodeReference, children: List[Meaning]): Meaning = {
      children.map(_.data).collectFirst { case g: NodeData.GapData => g }
        match {
          case Some(gap) => DetachedNode.leaf(gap)
          case None =>
            val args = children.map(_.data)
              .collect { case NodeData.IntData(n) => n }
            try DetachedNode.leaf(NodeData.IntData(f(args)))
            catch { case e: RuntimeException =>
              gapMeaning(InterpretationGap.EvaluationError(e.getMessage)) }
        }
    }
  }
  defRef.nodeId -> Referent.Native(
    Type(Shape.Product(List(intDefRef, intDefRef)), defRef, Map.empty),
    Map(evalPerspectiveRef -> impl,
      typePerspectiveRef -> typeProjection(defRef)))
}

val arithmeticReferents: Map[Int, Referent] = Map(
  intDefRef.nodeId -> Referent.Native(intType,
    Map(typePerspectiveRef -> typeProjection(intDefRef))),
  intsDef(addDefRef, _.sum),
  intsDef(subDefRef, _.reduce(_ - _)),
  intsDef(mulDefRef, _.product),
  intsDef(divDefRef, _.reduce(_ / _)),
  intsDef(negDefRef, xs => -xs.head))
