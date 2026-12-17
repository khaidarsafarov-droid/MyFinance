package com.truckerload.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocTagTest {

    @Test
    fun fromStored_acceptsKnownTags_ignoringCaseAndSpaces() {
        assertEquals(DocTag.BOL, DocTag.fromStored("BOL"))
        assertEquals(DocTag.RATE_CON, DocTag.fromStored(" rate_con "))
        assertEquals(DocTag.RATE_CON, DocTag.fromStored("rate-con"))
        assertEquals(DocTag.LUMPER, DocTag.fromStored("Lumper"))
        assertEquals(DocTag.SCALE, DocTag.fromStored("SCALE"))
        assertEquals(DocTag.RECEIPT, DocTag.fromStored("receipt"))
        assertEquals(DocTag.OTHER, DocTag.fromStored("OTHER"))
    }

    @Test
    fun fromStored_returnsNullForBlankOrUnknown() {
        assertNull(DocTag.fromStored(null))
        assertNull(DocTag.fromStored(""))
        assertNull(DocTag.fromStored("POD"))
    }

    @Test
    fun normalize_storesEnumNameOrNull() {
        assertEquals("RATE_CON", DocTag.normalize("rate-con"))
        assertNull(DocTag.normalize("unknown"))
    }
}
