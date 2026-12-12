package opelan.examples

import opelan.examples.expr.exprNativeSeeds
import opelan.examples.markdown._
import opelan.examples.sheet._
import opelan.foundation.document._
import opelan.foundation.document.store._
import opelan.foundation.document.typed._
import opelan.foundation.langdef._
import opelan.foundation.langdef.doc._
import opelan.foundation.language.Language

// The code-resident registry — just the bootstrap root. DocLanguage
// resolves the meta type ref that every `lang:` document carries;
// every other dialect exists only as a stored lang: document.
val allLanguages: List[Language] = List(DocLanguage)

// The foundational languages, each paired with the implementations its
// def names. This list is the only built-in registry: a def decoded
// from a document inherits the impls of the language whose type ref it
// claims, so a stored lang: doc keeps working semantics.
val foundation: List[(LanguageDef, Impls)] = List(
  sheetDef       -> sheetImpls,
  markdownDef    -> markdownImpls,
  docLanguageDef -> docImpls)

def implsFor(d: LanguageDef): Impls =
  foundation.collectFirst {
    case (fd, i) if fd.typeRef.documentUrl == d.typeRef.documentUrl &&
                   fd.typeRef.nodeId == d.typeRef.nodeId => i
  }.getOrElse(Impls())

// Registry resolution — no store: a language ref finds a code-defined
// language by document URL and node id. The match ignores the pinned
// version: bootstrap DocLanguage is the meta definition whatever
// version the ref names, the same tolerance `pinnedOrHead` gives a
// stored doc whose pinned version isn't recorded.
def registryForRef(ref: ExternalNodeReference): Option[Language] =
  allLanguages.find(l =>
    l.typeRef.documentUrl == ref.documentUrl && l.typeRef.nodeId == ref.nodeId)

// Store-first language resolution — the bootstrap step: a language's
// type ref names its definition *document*, and when the store holds a
// doc at that URL typed as a definition (langDefTypeRef) the doc IS the
// language — decoded and interpreted on the spot. Resolution reads the
// pinned version — execution honors `url@version`, so saving an edited
// def doc appends a head without retargeting dependents (a pin bump is
// the accept-update gesture); head is the fallback when the pinned
// version isn't stored. A URL with no def-typed doc falls through to
// the registry — whose only resident is the bootstrap: DocLanguage
// answers the meta ref every `lang:` document carries.
def languageForRef(
    ref: ExternalNodeReference, store: Store,
    seen: Set[String] = Set.empty): Option[Language] =
  if (seen(ref.documentUrl)) registryForRef(ref)
  else storedLanguage(ref, store, seen).orElse(registryForRef(ref))

// The language of a typed document, resolved through the store first.
def languageForDoc(
    doc: Document[NodeData], store: Store): Option[Language] =
  typeRefOf(doc).flatMap(ref => languageForRef(ref, store))

// A def interpreted as a live language: impls bound from the
// foundational pair whose type ref the def claims; language refs (an
// input grammar's) resolve through the same store — pinned, so a
// referred language's new version reaches dependents only when their
// refs bump to it.
def languageFromDef(
    d: LanguageDef, store: Store = Store.empty,
    seen: Set[String] = Set.empty): Language =
  new DefLanguage(d, implsFor(d),
    ref => languageForRef(ref, store, seen + d.typeRef.documentUrl),
    dd => Some(languageFromDef(dd, store, seen + d.typeRef.documentUrl)),
    // The step-1 shim: refs into the expr lang doc resolve to the
    // arithmetic natives wherever they appear (PLAN, the
    // interpretation path).
    store = store, nativeSeeds = exprNativeSeeds)

private def storedLanguage(
    ref: ExternalNodeReference, store: Store,
    seen: Set[String]): Option[Language] =
  for {
    (v, doc) <- pinnedOrHead(ref, store)
    if typeRefOf(doc).contains(langDefTypeRef)
  } yield languageFromDef(langDefFromDocument(ref.documentUrl, doc, v,
    r => languageForRef(r, store, seen + ref.documentUrl).collect {
      case d: DefLanguage => d.languageDef
    }), store, seen + ref.documentUrl)

// The pinned version, falling back to head when the pin isn't stored
// (an older or pruned store) — the URL still names a def-typed doc.
private def pinnedOrHead(
    ref: ExternalNodeReference,
    store: Store): Option[(Int, Document[NodeData])] =
  store.get(ref.documentUrl, ref.documentVersionId)
    .map(ref.documentVersionId -> _)
    .orElse(store.head(ref.documentUrl))
