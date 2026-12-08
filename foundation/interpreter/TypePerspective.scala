package opelan.foundation.interpreter

import opelan.foundation.document.ExternalNodeReference

// The machine-owned meta-perspective: a definition node folded under it
// yields the Type it declares. All other perspectives are parameters from
// outside or calls authored inside clauses.
val typePerspective: Perspective[Either[BadDefinition, Type]] = new Perspective {
  val id = ExternalNodeReference("type", 0, 0)
  def run(meaning: Meaning): Either[BadDefinition, Type] = ??? // decode the type-vocabulary tree
  def compiled(ref: ExternalNodeReference) = ???
}
