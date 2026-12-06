package opelan.foundation

import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference

def evaluateMeaning(meaning: Meaning, arguments: Vector[Meaning], perspective: ExternalNodeReference, visiting: Set[ExternalNodeReference], cache: RuntimeCache): Meaning = {
  // TODO: eval args/children only on demand with lazy-env/thunks
  // TODO: need to guard against cycles in evaluation
  import FoundationEvaluators._
  meaning.data match {
    case NodeData.ExternalNodeRef(`use`) => getArgumentAtIndex(meaning, arguments)
    case NodeData.ExternalNodeRef(`quote`) => getSingularChild(meaning)
    case NodeData.ExternalNodeRef(ref) =>
      val evaluatedArgs = meaning.children.map(evaluateMeaning(_, arguments, perspective, visiting, cache)).toVector
      val referent = dereferenceExternal(ref, visiting, cache)
      referent match {
        case Referent.Definition(t) =>
          t.meanings.get(perspective) match {
            case Some(refMeaning) =>
              evaluateMeaning(refMeaning, evaluatedArgs, perspective, visiting, cache)
            case None => gapMeaning(InterpretationGap.MissingPerspective(ref, perspective))
          }
        case Referent.Gap(gap) => gapMeaning(gap)
      }
    case _ => meaning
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

def getSingularChild(meaning: Meaning): Meaning = {
  meaning.children match {
    case child::Nil => child
    case _ => gapMeaning(InterpretationGap.ExpectedSingleChild(meaning))
  }
}

object FoundationEvaluators {
  val use = ExternalNodeReference("com.opelan:foundation", 0, 0)
  val quote = ExternalNodeReference("com.opelan:foundation", 0, 1)
}
