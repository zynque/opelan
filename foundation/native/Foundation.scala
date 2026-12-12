package opelan.foundation.native

import opelan.foundation.document.Detached
import opelan.foundation.document.Document
import opelan.foundation.document.NodeData
import opelan.foundation.document.buildDocument
import opelan.foundation.document.store.Store
import opelan.foundation.interpreter._

import scala.collection.mutable

// The foundation document is a stub: referents are pre-seeded, so its nodes
// are never read — it exists so foundational refs have a home.
val foundationDocument: Document[NodeData] =
  buildDocument(Detached.sl("foundation"))

// The seeded foundational vocabulary: machine-owned meta-constructs plus
// arithmetic. Other native categories (floats, strings) add their referents
// here as they land.
val nativeReferents: Map[Int, Referent] =
  arithmeticReferents ++ metaConstructReferents

// A runtime with the foundation seeded: resolution of foundational defs
// hits the pre-populated referents and never decodes a document.
// `nativeSeeds` seeds further document caches by url — the step-1 shim
// resolving a dialect doc's construct anchors without def decode.
def seededRuntimeCache(store: Store,
    nativeSeeds: Map[String, Map[Int, Referent]] = Map.empty): RuntimeCache = {
  val cache = RuntimeCache(store, nativeSeeds = nativeSeeds)
  cache.documentCaches((foundationUrl, 0)) =
    RuntimeDocumentCache(foundationUrl, 0, foundationDocument,
      referents = mutable.Map(nativeReferents.toSeq*))
  cache
}
