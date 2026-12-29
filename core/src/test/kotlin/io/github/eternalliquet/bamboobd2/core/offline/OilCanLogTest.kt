package io.github.eternalliquet.bamboobd2.core.offline

import org.junit.Assert.assertEquals
import org.junit.Test

class OilCanLogTest {
    private fun fixture(ext: String) = checkNotNull(javaClass.getResource("/fixtures/oil-can-v1.$ext")).readText()

    @Test fun locateAcrossMultiFrameAndSingleFrameResponses() {
        assertEquals(fixture("expected").trimEnd(), OilHistoryLocator.render(fixture("txt")).trimEnd())
    }
}
