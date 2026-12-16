package opelan.foundation.native

import opelan.foundation.document.DetachedNode
import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference
import opelan.foundation.document.typed.sameNode
import opelan.foundation.interpreter._

// Foundational arithmetic: natives over IntData meanings, seeded under
// opelan:foundation — addresses come from the foundation address table
// (opelan.foundation.interpreter).

val intType = Type(Shape.Product(Nil), intDefRef, Map.empty)

// A seeded native def over numbers: children fold to numeric payloads —
// all ints compute the int op, anything else the float op — with the
// old engine's semantics: ints stay integral, a float promotes,
// division always floats and fails at zero. Failures become
// EvaluationError gaps, never throws. A gap child propagates — a gap
// input means a gap result.
def numsDef(
    defRef: ExternalNodeReference,
    fi: List[Int] => Int,
    fd: List[Double] => Double,
    arity: Int = 2,
    alwaysFloat: Boolean = false): (Int, Referent) = {
  val impl = new NodeInterpreter {
    def interpret(ref: ExternalNodeReference, children: List[Meaning]): Meaning =
      children.map(_.data).collectFirst { case g: NodeData.GapData => g }
        match {
          case Some(gap) => DetachedNode.leaf(gap)
          case None =>
            val datas = children.map(_.data)
            val ints = datas.collect { case NodeData.IntData(n) => n }
            val nums = datas.collect {
              case NodeData.IntData(n)   => n.toDouble
              case NodeData.FloatData(d) => d
            }
            try
              if (!alwaysFloat && ints.length == arity)
                DetachedNode.leaf(NodeData.IntData(fi(ints)))
              else if (nums.length == arity)
                DetachedNode.leaf(NodeData.FloatData(fd(nums)))
              else gapMeaning(
                InterpretationGap.EvaluationError("expected numbers"))
            catch { case e: RuntimeException =>
              gapMeaning(InterpretationGap.EvaluationError(e.getMessage)) }
        }
  }
  defRef.nodeId -> Referent.Native(
    Type(Shape.Product(List.fill(arity)(intDefRef)), defRef, Map.empty),
    Map(evalPerspectiveRef -> impl,
      typePerspectiveRef -> typeProjection(defRef)))
}

// Division always floats and fails at zero — an ArithmeticException
def checkedDiv: List[Double] => Double =
  xs => if (xs.exists(_ == 0.0))
    throw new ArithmeticException("division by zero")
  else xs.reduce(_ / _)

val arithmeticReferents: Map[Int, Referent] = Map(
  intDefRef.nodeId -> Referent.Native(intType,
    Map(typePerspectiveRef -> typeProjection(intDefRef))),
  numsDef(addDefRef, _.sum, _.sum),
  numsDef(subDefRef, _.reduce(_ - _), _.reduce(_ - _)),
  numsDef(mulDefRef, _.product, _.product),
  numsDef(divDefRef, _.reduce(_ / _), checkedDiv, alwaysFloat = true),
  numsDef(negDefRef, xs => -xs.head, xs => -xs.head, arity = 1))

// The means era's arithmetic address table — `opelan:foundation/
// arithmetic` node ids 1–5 are what stored documents and the `ref:`
// name floor still reference; ids are permanent, append-only. The
// interpreter seeds these refs as natives
// (RuntimeSeeds.arithmeticReferents).
case class FoundationalDef(
    name: String,
    arity: Int,
    ref: ExternalNodeReference)

private def meansFoundationRef(nodeId: Int) =
  ExternalNodeReference("opelan:foundation/arithmetic", 0, nodeId)

val foundationDefs: List[FoundationalDef] = List(
  FoundationalDef("add", 2, meansFoundationRef(1)),
  FoundationalDef("sub", 2, meansFoundationRef(2)),
  FoundationalDef("mul", 2, meansFoundationRef(3)),
  FoundationalDef("div", 2, meansFoundationRef(4)),
  FoundationalDef("neg", 1, meansFoundationRef(5)))

// Dispatch by reference — the version in the pin is ignored, like any
// construct use (sameNode).
def foundationalOf(ref: ExternalNodeReference): Option[FoundationalDef] =
  foundationDefs.find(d => sameNode(d.ref, ref))

// name → ref — the recovery floor for content carrying bare names;
// a rule-bearing def doc resolves foundational names through this
// ambient floor rather than storing `vocabulary` entries.
val foundationRefs: Map[String, ExternalNodeReference] =
  foundationDefs.map(d => d.name -> d.ref).toMap
