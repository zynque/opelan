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

// TODO: working documents have a url but no version — they need a separate
// cache lifecycle (document replaced, dirty-cone meanings evicted on edit).
// TODO: Cache a None to avoid repeatedly checking store for missing document?
case class RuntimeCache(
    var store: Store,
    documentCaches: mutable.Map[(String, Int), RuntimeDocumentCache] = mutable.Map.empty) {

  def getFromStore(ref: ExternalNodeReference): Option[RuntimeDocumentCache] =
    store.get(ref.documentUrl, ref.documentVersionId).map { document =>
      RuntimeDocumentCache(ref.documentUrl, ref.documentVersionId, document)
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
