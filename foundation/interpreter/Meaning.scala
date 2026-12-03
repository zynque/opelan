package opelan.foundation

import opelan.foundation.document.DetachedNode
import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference

enum Shape {
  case Product(elements: List[ExternalNodeReference])
  case Sum(variants: List[ExternalNodeReference])
  case ListOf(element: ExternalNodeReference)
}

// TODO: use ExternalNodeReference instead of Int for perspective IDs
case class Type(shape: Shape, interpreters: Map[Int, NodeInterpreter])

type Meaning = DetachedNode[NodeData]

trait NodeInterpreter {
  def interpret(ref: ExternalNodeReference, children: List[Meaning]): Meaning
}

trait Perspective[T] {
  def id: Int
  def run(meaning: Meaning): T
  def compiled(ref: ExternalNodeReference): Vector[T] => T
}

// What a reference resolves to
enum Referent {
  case Definition(t: Type)
  case Gap(gap: InterpretationGap)
}
