package opelan.foundation.interpreter

import opelan.foundation.document.ExternalNodeReference
import opelan.foundation.document.DetachedNode
import opelan.foundation.document.NodeData.GapData

// A type decode's failure: the folded node isn't a `definition` at
// all, or it is but malformed (a genuine decode error).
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

  // The gap's display text — terse like the old engine's ("cycle"),
  // the ref carried structurally for whoever reads the meaning.
  def text: String = this match {
    case MissingNode(_)            => "missing"
    case MissingPerspective(_, _)  => "missing perspective"
    case BadTypeDefinition(_, BadDefinition.NotDefinition) =>
      "not a definition"
    case BadTypeDefinition(_, BadDefinition.Malformed(m))  => m
    case MissingDocument(_)        => "missing document"
    case CyclicReference(_)        => "cycle"
    case ExpectedDefinition(_)     => "not a definition"
    case ExpectedChildAtIndex(_, i) => s"missing child $i"
    case ExpectedSingleChild(_)     => "expected one child"
    case ExpectedSingleChildWithIntData(_) => "expected an int"
    case EvaluationError(m)         => m
  }
}

// Gaps render uniformly at the tree level — a gap-bearing node — so this is
// one function, not a parameter. Per-perspective gap presentation is
// Perspective.run's job: the meaning carries the gap, the carrier styles it.
def gapMeaning(gap: InterpretationGap): Meaning =
  DetachedNode.leaf(GapData(gap.text))
