package opelan.foundation.native

import munit.FunSuite
import opelan.foundation.interpreter._

class FoundationSuite extends FunSuite {

  test("seeded foundation defs have unique ids") {
    val refs = List(
      anyDefRef, useDefRef, quoteDefRef, formDefRef,
      intDefRef, addDefRef, subDefRef, mulDefRef, divDefRef, negDefRef)
    assertEquals(refs.map(_.nodeId).distinct.size, refs.size)
    assertEquals(nativeReferents.size, refs.size)
  }
}
