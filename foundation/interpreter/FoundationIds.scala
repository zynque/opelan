package opelan.foundation.interpreter

import opelan.foundation.document.ExternalNodeReference

// The opelan:foundation address table. Ids are stored inside
// ExternalNodeReferences in documents, so they are permanent — append-only,
// never reorder or reuse. Machine-owned defs 0-9; seeded vocabulary 10+
// (implementations live in opelan.foundation.native).
val foundationUrl = "opelan:foundation"

def foundationRef(nodeId: Int) = ExternalNodeReference(foundationUrl, 0, nodeId)

// Machine-owned perspectives — the built-in fold modes. A perspective
// ref is also the key under which a Type's meanings and natives for
// that perspective live.
val evalPerspectiveRef = foundationRef(0)
val typePerspectiveRef = foundationRef(1)

// Machine-owned defs — constructs, not perspectives: `eval` and `type`
// are the seeded vocabulary for evaluation and user-defined type
// definitions; `use`/`quote`/`any` are term-level constructs.
val evalDefRef = foundationRef(2)
val typeDefRef = foundationRef(3)
val useDefRef = foundationRef(4)
val quoteDefRef = foundationRef(5)
val anyDefRef = foundationRef(6)
val formDefRef = foundationRef(7)

// Seeded vocabulary
val intDefRef = foundationRef(10)
val addDefRef = foundationRef(11)
val subDefRef = foundationRef(12)
val mulDefRef = foundationRef(13)
val divDefRef = foundationRef(14)
val negDefRef = foundationRef(15)
