package io.github.eternalliquet.bamboobd2.core.offline

import io.github.eternalliquet.bamboobd2.core.storage.main
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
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

    private val input get() = fixture("txt").readText()

    private fun locate(text: String) = OilHistoryLocator.render(text)

    @Test fun singleSampleIsNotAnObservedChangeAndDoesNotDiscloseLabelsOrPayload() {
        val text = input.substringBefore("sample car-A cluster-1 b")
        val out = locate(text)
        assertTrue(out.contains("Single observation"))
        assertTrue(out.contains("combinations: 1"))
        for (privateText in listOf("car-A", "cluster-1", "123456", "2023-10-25", "D3 01 E2", "a".repeat(64))) {
            assertFalse(out.contains(privateText))
        }
        assertEquals(out, locate(text.replace("\n", "\r\n")))
    }

    @Test fun beforeAfterControlsAreReportedSeparatelyFromByteMatches() {
        assertTrue(locate(input.replaceFirst("intermediate 100321", "intermediate 100300")).contains("Intermediate changed"))
        assertTrue(locate(input.replace("main 90021 2021-01-12", "main unknown")).contains("Main incomplete coverage"))
        val mixed = input.replaceFirst("intermediate 100321", "intermediate 100300")
            .replaceFirst("main 90021 2021-01-12", "main unknown")
        assertTrue(locate(mixed).contains("Intermediate changed. Main incomplete coverage."))
        assertTrue(locate(input.replace("oil 132345", "oil 123456")).contains("No consistent oil advance"))
        assertTrue(locate(input.replace("02 04 F9", "02 04 F8")).contains("combinations: 0"))
    }

    @Test fun rejectAmbiguousOriginOrInvalidReadWithoutLeakingInput() {
        val first = input.substringBefore("sample car-A cluster-1 b")
        for (bad in listOf(
            input.replaceFirst("car-A", "car-B"),
            input.replaceFirst("cluster-1", "cluster-2"),
            input.replace("b".repeat(64), "A".repeat(64)),
            input.replaceFirst("681", "682"),
            input.replaceFirst("689 0", "689 1"),
            input.replaceFirst("2023-10-25", "2023-02-29"),
            input.replaceFirst("T 22 D1 11", "T 00"),
            input.replaceFirst("R 62 D1 11", "R 62 D1 13"),
            input.replaceFirst("R 62 D1 11", "R 7F 22 78"),
            input.replaceFirst("R 62 D1 11 D3 01 E2 40 CD", "R 62 D1 11"),
            input.replaceFirst("T 22 D1 12", "T 22 D1 11\nR 62 D1 11 01\nT 22 D1 12"),
            first.substringBeforeLast("R 62"),
            first + "R 62 D1 12 17 0A 19\n",
            first + "private annotation",
            "x".repeat(2_000_001),
        )) {
            val error = assertThrows(IllegalArgumentException::class.java) { locate(bad) }
            assertFalse(error.message.orEmpty().contains("car-A"))
            assertFalse(error.message.orEmpty().contains("private annotation"))
        }
    }

    @Test fun retainingBothDateMeaningsAndOppositeEndianMileage() {
        val first = input.substringBefore("sample car-A cluster-1 b")
        val out = locate(first.replace("01 E2 40", "40 E2 01").replace("2023-10-25", "2009-02-04")
            .replace("17 0A 19", "09 02 04"))
        assertTrue(out.contains("3 bytes LE x1 km"))
        assertTrue(out.contains("combinations: 2"))
        assertTrue(out.contains("YMD binary"))
        assertTrue(out.contains("YMD BCD"))
    }

    @Test fun exactScaleAndLeapDaySurviveUnrelatedReads() {
        val sample = input.substringBefore("sample car-A cluster-1 b")
            .replace("123456 2023-10-25", "123450 2024-02-29")
            .replace("01 E2 40", "30 39").replace("17 0A 19", "29 02 24")
        val result = locate(sample)
        assertTrue(result.contains("2 bytes BE x10 km"))
        assertTrue(result.contains("DMY BCD"))
        assertEquals(result, locate(sample + "T 21 80\nR 61 80 FE FF 00\n"))
        assertTrue(locate(sample.replace("123450", "123451")).contains("No mileage fit."))
    }

    @Test fun duplicateContentAndOversizedOrIdentifyingInputStopTheSearch() {
        val first = input.substringBefore("sample car-A cluster-1 b")
        val copied = first.replace("a".repeat(64), "c".repeat(64))
        val large = first.substringBefore("T 22 D1 11") + "T 21 10\nR 61 10" + " 01".repeat(255)
        val ambiguous = first.substringBefore("T 22 D1 11").replace("123456", "257") +
            "T 21 10\nR 61 10" + " 01".repeat(254)
        for (bad in listOf(first + copied, large, ambiguous, first.replace("22 D1 11", "22 F1 90")
            .replace("62 D1 11", "62 F1 90"))) {
            assertThrows(IllegalArgumentException::class.java) { locate(bad) }
        }
    }

    @Test fun echoOverlapPositionAndLengthCannotSupplyPairs() {
        val first = input.substringBefore("sample car-A cluster-1 b")
        val shared = first.substringBefore("T 22 D1 11").replace("123456", "1509913") +
            "T 21 15\nR 61 15 17 0A 19\n"
        assertTrue(locate(shared).contains("combinations: 0"))
        assertTrue(locate(shared).contains("All fits overlap"))
        val noDate = locate(first.replace("17 0A 19", "AF AF AF"))
        assertTrue(noDate.contains("No date fit."))
        assertTrue(noDate.contains("unpaired km | 22/D111"))
        val noKm = locate(first.replace("01 E2 40", "AF AF AF"))
        assertTrue(noKm.contains("No mileage fit."))
        assertTrue(noKm.contains("unpaired date | 22/D112"))
        val disjoint = shared.replace("1509913", "6011").replace("17 0A 19", "17 7B 17 0A 19")
        assertTrue(locate(disjoint).contains("combinations: 1"))
        assertTrue(locate(disjoint.replace("6011", "24853")).contains("combinations: 0")) // 0x6115 echo
        assertTrue(locate(input.replace("D3 02 04 F9 CD", "02 04 F9 CD D3")).contains("combinations: 0"))
        assertTrue(locate(input.replace("02 04 F9 CD", "02 04 F9 CD 00")).contains("combinations: 0"))
    }
}
