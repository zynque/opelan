package opelan.foundation.interpreter

import opelan.foundation.document.DetachedNode
import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference

/* Evaluation
   Evaluation takes the open meaning tree produced by interpreting a document
   and applies each node to its children, producing a closed meaning tree.
   The closed meaning tree can then be run to produce an executing program.
 */

def evaluateMeaning(meaning: Meaning,
  arguments: Vector[Meaning],
  perspective: ExternalNodeReference,
  visiting: Set[ExternalNodeReference],
  cache: RuntimeCache
): Meaning = {
  // TODO: eval args/children only on demand with lazy-env/thunks
  // TODO: need to guard against cycles in evaluation
  meaning.data match {
    case NodeData.Ref(_, NodeData.RefTarget.External(`useDefRef`)) => getArgumentAtIndex(meaning, arguments)
    case NodeData.Ref(_, NodeData.RefTarget.External(`quoteDefRef`)) => getSingularChild(meaning)
    case NodeData.Ref(_, NodeData.RefTarget.External(`formDefRef`)) => getFormedNode(meaning, arguments, perspective, visiting, cache)
    case NodeData.Ref(_, NodeData.RefTarget.External(ref)) => evaluateReferent(ref, meaning, arguments, perspective, visiting, cache)
    case _ => meaning
  }
}

def evaluateReferent(ref: ExternalNodeReference,
  meaning: Meaning,
  arguments: Vector[Meaning],
  perspective: ExternalNodeReference,
  visiting: Set[ExternalNodeReference],
  cache: RuntimeCache
): Meaning = {
  val evaluatedArgs = meaning.children.map(evaluateMeaning(_, arguments, perspective, visiting, cache)).toVector
  val referent = dereferenceExternal(ref, visiting, cache)
  referent match {
    case Referent.Definition(t) =>
      applyDefMeaning(ref, t, Map.empty, evaluatedArgs, perspective,
        visiting, cache)
    case Referent.Native(t, natives) =>
      applyDefMeaning(ref, t, natives, evaluatedArgs, perspective,
        visiting, cache)
    case Referent.Gap(gap) => gapMeaning(gap)
  }
}

// t: Type holds a structured model representing the definition
//    of a natively-implemented foundational construct
//    Generally used for docs, view/print perspectives
//
// for evaluation/execution, the native perspective will generally be used
//
// For user-defined constructs, natives will be empty — their
// perspective coverage lives in t.meanings (a decoded def's
// type-meaning is synthesized at decode). No declared meaning and
// no impl is a missing-seed gap.
def applyDefMeaning(ref: ExternalNodeReference, t: Type, natives: Map[ExternalNodeReference, NodeInterpreter],
                    args: Vector[Meaning], perspective: ExternalNodeReference, visiting: Set[ExternalNodeReference], cache: RuntimeCache): Meaning =
  t.meanings.get(perspective) match {
    case Some(m) => evaluateMeaning(m, args, perspective, visiting, cache)
    case None => natives.get(perspective) match {
      case Some(impl) => impl.interpret(ref, args.toList)
      case None => gapMeaning(
        InterpretationGap.MissingPerspective(t.definition, perspective))
    }
  }

def getArgumentAtIndex(meaning: Meaning, arguments: Vector[Meaning]): Meaning = {
  meaning.children match {
    case child::Nil => child.data match {
      case NodeData.IntData(value) =>
        arguments.lift(value)
          .getOrElse(gapMeaning(InterpretationGap.ExpectedChildAtIndex(meaning, value)))
      case _ => gapMeaning(InterpretationGap.ExpectedSingleChildWithIntData(meaning))
    }
    case _ => gapMeaning(InterpretationGap.ExpectedSingleChildWithIntData(meaning))
  }
}

// form(head, children*) — constructs a detached node from an
// evaluated head (a ref carried as data, e.g. quote's child) and
// evaluated children: the term-level way to build an application
// form without applying it.
def getFormedNode(meaning: Meaning, arguments: Vector[Meaning],
    perspective: ExternalNodeReference,
    visiting: Set[ExternalNodeReference], cache: RuntimeCache): Meaning =
  meaning.children.map(evaluateMeaning(_, arguments, perspective, visiting, cache)) match {
    case head :: rest => DetachedNode(head.data, rest)
    case Nil => gapMeaning(InterpretationGap.ExpectedSingleChild(meaning))
  }

def getSingularChild(meaning: Meaning): Meaning = {
  meaning.children match {
    case child::Nil => child
    case _ => gapMeaning(InterpretationGap.ExpectedSingleChild(meaning))
  }
}
