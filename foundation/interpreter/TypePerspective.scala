package opelan.foundation.interpreter

import opelan.foundation.document.ExternalNodeReference

// The machine-owned meta-perspective: a definition node folded under it
// yields the Type it declares. All other perspective changes are parameters
// from outside or calls authored inside meanings.
val typePerspective: Perspective[Either[BadDefinition, Type]] = new Perspective {
  val id = typeDefRef
  def run(meaning: Meaning): Either[BadDefinition, Type] = ??? // decode the type-vocabulary tree
  def compiled(ref: ExternalNodeReference) = ???
}
