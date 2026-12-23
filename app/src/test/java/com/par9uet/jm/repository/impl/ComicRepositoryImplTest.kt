package com.par9uet.jm.repository.impl

import org.junit.Assert.assertEquals
import org.junit.Test

class ComicRepositoryImplTest {

    @Test
    fun clampsEmbeddedPageNumbersBelowOne() {
        assertEquals(1, embeddedPageAtLeastOne(0))
        assertEquals(1, embeddedPageAtLeastOne(-3))
        assertEquals(1, embeddedPageAtLeastOne(1))
        assertEquals(4, embeddedPageAtLeastOne(4))
    }
}
