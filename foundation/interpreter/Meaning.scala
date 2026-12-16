package opelan.foundation.interpreter

import opelan.foundation.document.DetachedNode
import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference

enum Shape {
  case Product(elements: List[ExternalNodeReference])
  case Sum(variants: List[ExternalNodeReference])
  case ListOf(element: ExternalNodeReference)
  // The top shape — any def satisfies it; used by defs like quote whose
  // children may be any type.
  case Any
}

type Meaning = DetachedNode[NodeData]

case class Type(shape: Shape, definition: ExternalNodeReference, meanings: Map[ExternalNodeReference, Meaning])

trait NodeInterpreter {
  def interpret(ref: ExternalNodeReference, children: List[Meaning]): Meaning
}

// TODO: Rename to PerspectiveRunner
trait Perspective[T] {
  def id: ExternalNodeReference
  def run(meaning: Meaning): T
  def compiled(ref: ExternalNodeReference): Vector[T] => T
}

// What a reference resolves to: a definition decoded from a document, a
// definition with native bound-code implementations per perspective,
// or a gap.
enum Referent {
  case Definition(t: Type)
  case Native(t: Type, natives: Map[ExternalNodeReference, NodeInterpreter])
  case Gap(gap: InterpretationGap)
}
