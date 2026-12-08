package opelan.foundation.interpreter

import opelan.foundation.document.ExternalNodeReference

// The foundation namespace: machine-owned def ids (eval, type perspective,
// use, quote) live at 0-9; the seeded vocabulary at 10+ — see
// opelan.foundation.native.
val foundationUrl = "opelan:foundation"
val evalDefId = 2
val evalDefRef = ExternalNodeReference(foundationUrl, 0, evalDefId)

// The eval perspective: the meaning of an expression is the evaluated term
// tree itself, so run is the identity projection — the fold already produced
// the answer.
val evalPerspective: Perspective[Meaning] = new Perspective {
  val id = evalDefRef
  def run(meaning: Meaning): Meaning = meaning
  def compiled(ref: ExternalNodeReference) = ???
}
