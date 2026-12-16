package opelan.foundation.interpreter

import opelan.foundation.document.ExternalNodeReference

// The eval perspective: the meaning of an expression is the evaluated term
// tree itself, so run is the identity projection — the fold already produced
// the answer.
val evalPerspective: Perspective[Meaning] = new Perspective {
  val id = evalPerspectiveRef
  def run(meaning: Meaning): Meaning = meaning
  def compiled(ref: ExternalNodeReference) = ???
}
