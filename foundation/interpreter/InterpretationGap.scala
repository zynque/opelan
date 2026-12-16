package opelan.foundation.interpreter

import opelan.foundation.document.ExternalNodeReference
import opelan.foundation.document.DetachedNode
import opelan.foundation.document.NodeData.GapData

// A type decode's failure: the folded node isn't a `definition` at
// all (the referent walk keeps climbing to an enclosing one), or it
// is but malformed (a genuine decode error — the walk stops).
enum BadDefinition {
  case NotDefinition
  case Malformed(message: String)
}

enum InterpretationGap {
  case MissingNode(ref: ExternalNodeReference)
  case MissingPerspective(ref: ExternalNodeReference, perspective: ExternalNodeReference)
  case BadTypeDefinition(ref: ExternalNodeReference, defn: BadDefinition)
  case MissingDocument(documentUrl: String)
  case CyclicReference(ref: ExternalNodeReference)
  case ExpectedDefinition(ref: ExternalNodeReference)

  // Evaluation gaps
  case ExpectedChildAtIndex(meaning: Meaning, index: Int)
  case ExpectedSingleChild(meaning: Meaning)
  case ExpectedSingleChildWithIntData(meaning: Meaning)
  case EvaluationError(message: String)
}

// Gaps render uniformly at the tree level — a gap-bearing node — so this is
// one function, not a parameter. Per-perspective gap presentation is
// Perspective.run's job: the meaning carries the gap, the carrier styles it.
def gapMeaning(gap: InterpretationGap): Meaning =
  DetachedNode.leaf(GapData(gap.toString))
