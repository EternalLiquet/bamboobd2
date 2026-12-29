package io.github.eternalliquet.bamboobd2.core.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OilCanLogTest {
    private fun fixture(ext: String) = checkNotNull(javaClass.getResource("/fixtures/oil-can-v1.$ext")).readText()

    @Test fun locateAcrossMultiFrameAndSingleFrameResponses() {
        assertEquals(fixture("expected").trimEnd(), OilHistoryLocator.render(fixture("txt")).trimEnd())
    }

    private val input get() = fixture("txt")

    private fun rejected(vararg cases: String) {
        for (case in cases) {
            val error = assertThrows(IllegalArgumentException::class.java) { OilHistoryLocator.render(case) }
            assertFalse(error.message.orEmpty().contains("can0"))
            assertFalse(error.message.orEmpty().contains("62D111"))
        }
    }

    @Test fun validatesAllRowsAndIgnoresUnrelatedFramesWithoutFollowingThem() {
        val original = OilHistoryLocator.render(input)
        for (id in listOf("000", "123", "7FF")) {
            for (data in listOf("", "0622", "0322D111", "300000", "0662D112170A19FF")) {
                val changed = input.replace("142#1234", "$id#$data")
                assertEquals(original, OilHistoryLocator.render(changed))
            }
        }
        rejected(
            input.replace("142#1234", "DROPCOUNT: dropped 1 CAN frame"),
            input.replace("can0 142", "can1 142"),
            input.replace("004000)", "002000)"),
            input.replace("142#1234", "142##01234"),
            input.replace("142#1234", "18DA1011#1234"),
            input.replace("142#1234", "142#12AAFF232144DEADB0"),
            input.replace("689#2140", "688#2140"),
            input.replace("689#2140", "681#2140"),
            input.replace("0322D111", "0322F190"),
            input.replace("0322D111", "0322D113"),
            input.replace("0322D112", "0221D1"),
            input.replace("0322D112", "0310D112"),
            input.replace("0662D112170A19FF", "037F2278"),
            input + "(1700000000.008000) can0 689#0662D112170A19FF\n",
        )
    }

    @Test fun rejectIncompleteOrAmbiguousSegmentationAndFlowControl() {
        rejected(
            input.replace("681#3000000000000000", "142#3000000000000000"),
            input.replace("681#3000000000000000", "681#3000"),
            input.replace("681#300000", "681#310000"),
            input.replace("681#300000", "681#300080"),
            input.replace("681#300000", "689#300000"),
            input.replace("142#1234", "681#300000"),
            input.replace("142#1234", "689#2140CD"),
            input.replace("689#2140", "689#2240"),
            input.replace("689#2140CD0000000000", "689#2140"),
            input.replace("689#1008", "689#1101"),
            input.replace("689#1008", "689#1007"),
            input.replace("681#0322", "681#1022"),
            input.substringBefore("(1700000000.005"),
        )
    }

    @Test fun finiteBlocksRequireAnotherControlAndPaddingCannotMatch() {
        val long = input.replace("689#1008", "689#100E").replace("681#300000", "681#300100")
            .replace("(1700000000.006000)", "(1700000000.005100) can0 681#300100\n" +
                "(1700000000.005200) can0 689#22AB\n(1700000000.006000)")
        assertTrue(OilHistoryLocator.render(long).contains("response lines 8-13"))
        rejected(long.replace("681#300100\n", "142#300100\n"), long.replace("689#22AB", "689#21AB"))
        val padded = input.replace("0662D112170A19FF", "0462D112FF170A19")
        assertTrue(OilHistoryLocator.render(padded).contains("No date fit."))
    }

    @Test fun reassembledReadMatchesOwisAndCannotMasqueradeAsAnIndependentExcerpt() {
        val owis = checkNotNull(javaClass.getResource("/fixtures/oil-history-v1.txt")).readText()
        val next = "sample car-A cluster-1 b" + owis.substringAfter("sample car-A cluster-1 b")
        val same = owis.substringBefore("sample car-A cluster-1 b").replace("a".repeat(64), "c".repeat(64))
        val both = OilHistoryLocator.render(input + next)
        assertTrue(both.contains("combinations: 1"))
        assertTrue(both.contains("response lines 8-11,23"))
        assertTrue(both.contains("response lines 13,21"))
        rejected(input + same)
    }

    @Test fun sequenceWrapAndMalformedTail() {
        // 6 first-frame bytes and 16 full consecutive frames, total 118 (0x76).
        val log = input.substringBefore("(1700000000.004").replace("689#1008", "689#1076") +
            (1..16).joinToString("\n") { n ->
                val seq = (n and 15).toString(16).uppercase()
                val data = if (n == 1) "40CD" + "FF".repeat(5) else "FF".repeat(7)
                "(1700000000.004000) can0 689#2$seq$data"
            } + "\n" + input.substring(input.indexOf("(1700000000.006"))
        assertTrue(OilHistoryLocator.render(log).contains("combinations: 1"))
        rejected(log.replace("689#20FF", "689#21FF"), log + "DROPCOUNT: dropped 1 CAN frame\n",
            log + "(1700000000.008000) can0 681#0322D113\n")
    }
}
