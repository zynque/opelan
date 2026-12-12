package opelan.foundation.interpreter

import opelan.foundation.document.ExternalNodeReference

// The machine-owned meta-perspective: a definition node folded under it
// yields the Type it declares. All other perspective changes are parameters
// from outside or calls authored inside meanings.
val typePerspective: Perspective[Either[BadDefinition, Type]] = new Perspective {
  val id = typeDefRef
  // Step 2 (PLAN, the interpretation path) decodes the type-vocabulary
  // tree; until then a referenced def is unreadable — a gap, not a throw.
  def run(meaning: Meaning): Either[BadDefinition, Type] =
    Left(BadDefinition("type decode not yet implemented"))
  def compiled(ref: ExternalNodeReference) = ???
}
