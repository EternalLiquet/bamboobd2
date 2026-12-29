package io.github.eternalliquet.bamboobd2.core.offline

import io.github.eternalliquet.bamboobd2.core.storage.main
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import org.junit.Assert.assertEquals
import org.junit.Test

class OilHistoryLocatorTest {
    private fun fixture(ext: String) = checkNotNull(javaClass.getResource("/fixtures/oil-history-v1.$ext"))

    @Test fun localCommandFindsTheSameTwoFieldsAcrossReorderedReads() {
        val out = ByteArrayOutputStream()
        val saved = System.out
        try {
            System.setOut(PrintStream(out))
            main(arrayOf("oil-history", java.io.File(fixture("txt").toURI()).absolutePath))
        } finally {
            System.setOut(saved)
        }
        assertEquals(fixture("expected").readText().trimEnd(), out.toString().trimEnd())
    }
}
