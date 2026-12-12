package opelan.foundation.interpreter

import opelan.foundation.document.Document
import opelan.foundation.document.NodeData
import opelan.foundation.document.ExternalNodeReference
import opelan.foundation.document.store.Store

import scala.collection.mutable

case class RuntimeDocumentCache(
  documentUrl: String,
  documentVersionId: Int,
  document: Document[NodeData],
  meanings: mutable.Map[(Int, ExternalNodeReference), Meaning] = mutable.Map.empty,
  referents: mutable.Map[Int, Referent] = mutable.Map.empty)

// The version a live, unversioned document caches under — a working
// doc has a url but no version; -1 never collides with a stored one.
val workingVersion = -1

// TODO: Cache a None to avoid repeatedly checking store for missing document?
case class RuntimeCache(
    var store: Store,
    documentCaches: mutable.Map[(String, Int), RuntimeDocumentCache] = mutable.Map.empty,
    // Referents a document cache is born with, keyed by document url:
    // seeded vocabularies, and the step-1 shim resolving a dialect
    // doc's construct anchors to natives without def decode.
    nativeSeeds: Map[String, Map[Int, Referent]] = Map.empty) {

  private def withNativeSeeds(
      cache: RuntimeDocumentCache): RuntimeDocumentCache = {
    nativeSeeds.get(cache.documentUrl).foreach(cache.referents ++= _)
    cache
  }

  def getFromStore(ref: ExternalNodeReference): Option[RuntimeDocumentCache] =
    store.get(ref.documentUrl, ref.documentVersionId).map { document =>
      withNativeSeeds(
        RuntimeDocumentCache(ref.documentUrl, ref.documentVersionId, document))
    }

  // The working-doc lifecycle: a live, unversioned document replaces
  // its cache entry wholesale — the fresh meanings and referents maps
  // are the eviction (dirty-cone narrowing on edit comes later).
  def putWorking(url: String, doc: Document[NodeData]): RuntimeDocumentCache = {
    val cache = withNativeSeeds(
      RuntimeDocumentCache(url, workingVersion, doc))
    documentCaches((url, workingVersion)) = cache
    cache
  }

  def documentCacheFor(ref: ExternalNodeReference): Option[RuntimeDocumentCache] =
    documentCaches.getOrElseMaybeUpdate((ref.documentUrl, ref.documentVersionId), getFromStore(ref))
}

extension [K, V](mutableMap: mutable.Map[K, V]) {
  def getOrElseMaybeUpdate(key: K, default: => Option[V]): Option[V] = {
    mutableMap.get(key) match {
      case Some(value) => Some(value)
      case None =>
        default match {
          case Some(value) => 
            mutableMap.update(key, value)
            Some(value)
          case None => None
        }
    }
  }
}
