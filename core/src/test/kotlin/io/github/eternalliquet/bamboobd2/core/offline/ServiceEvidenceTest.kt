package io.github.eternalliquet.bamboobd2.core.offline

import io.github.eternalliquet.bamboobd2.core.protocol.*
import org.junit.Assert.*
import org.junit.Test

class ServiceEvidenceTest {
    private fun report(value: String, id: String = "before") = OfflineDiagnostics.analyze(ManufacturerRecording(
        ReplayScript(id, "Synthetic", "SYNTHETIC", "constructed", "Constructed fixture", steps = listOf(
            ReplayStep("221234", listOf(ReplayChunk(0, "700 05 62 12 34 $value\r>"))))),
        DiagnosticProtocol.UDS, RecordedFraming.CAN_11BIT_HEADERS, expectedResponder = "700", vehicleAlias = "fixture-car", vehicleApplicability = "synthetic-family", moduleIdentity = "fixture-module"))
    private fun definition(category: ServiceCategory = ServiceCategory.OIL) = ServiceFieldDefinition(
        "synthetic-days", "Constructed fixture; not a Porsche definition", "synthetic-family", "fixture-module", true,
        DiagnosticProtocol.UDS, "221234", "700", category, ServiceMeaning.REMAINING, "days", 3, 2,
        FieldByteOrder.BIG_ENDIAN, false, 1.0, 0.0, AllOnesRule.UNAVAILABLE)

    @Test fun explicitDefinitionsDecodeAndUnavailableDoesNotBecomeANumber() {
        assertEquals(100.0, ServiceEvidence.decode(report("00 64"), definition()).value!!, 0.0)
        assertEquals(FieldStatus.UNAVAILABLE, ServiceEvidence.decode(report("FF FF"), definition()).status)
        assertEquals(FieldStatus.UNKNOWN, ServiceEvidence.decode(report("00 64"), null).status)
        val signed = definition().copy(signed = true, scale = 0.5, allOnes = AllOnesRule.NUMERIC)
        assertEquals(-0.5, ServiceEvidence.decode(report("FF FF"), signed).value!!, 0.0)
        assertEquals(25600.0, ServiceEvidence.decode(report("00 64"), definition().copy(order = FieldByteOrder.LITTLE_ENDIAN)).value!!, 0.0)
    }

    @Test fun aRequestWithSerialTerminatorCannotHideARepeatedObservation() {
        val source = report("00 64").recording
        val original = source.script.steps.single()
        val terminated = original.copy(request = "22 12 34\r")
        for (steps in listOf(listOf(terminated, original), listOf(original, terminated), listOf(terminated))) {
            val candidate = OfflineDiagnostics.analyze(source.copy(script = source.script.copy(steps = steps)))
            assertEquals(FieldStatus.UNKNOWN, ServiceEvidence.decode(candidate, definition()).status)
        }
        assertEquals(100.0, ServiceEvidence.decode(OfflineDiagnostics.analyze(source), definition()).value!!, 0.0)
    }

    @Test fun positiveServiceAndIdentifierAreNeverFieldData() {
        val unavailable = OfflineDiagnostics.analyze(OfflineExample.recording(after = true))
        val main = OfflineExample.definitions().single { it.category == ServiceCategory.MAIN }
        for (offset in 0..2) {
            val result = ServiceEvidence.decode(unavailable, main.copy(offset = offset))
            assertEquals(FieldStatus.UNKNOWN, result.status)
            assertNull(result.value)
        }
        assertEquals(FieldStatus.UNAVAILABLE, ServiceEvidence.decode(unavailable, main).status)

        val original = report("00 64").recording
        for ((request, prefix, dataOffset) in listOf(
            Triple("21 10", "04 61 10", 2),
            Triple("1A10", "04 5A 10", 2),
            Triple("221234", "05 62 12 34", 3),
        )) {
            val step = ReplayStep(request, listOf(ReplayChunk(0, "700 $prefix 00 64\r>")))
            val kwp = OfflineDiagnostics.analyze(original.copy(
                protocol = DiagnosticProtocol.KWP, script = original.script.copy(steps = listOf(step))))
            val field = definition().copy(protocol = DiagnosticProtocol.KWP, request = request, offset = dataOffset)
            assertEquals(100.0, ServiceEvidence.decode(kwp, field).value!!, 0.0)
            assertEquals(FieldStatus.UNKNOWN, ServiceEvidence.decode(kwp, field.copy(offset = dataOffset - 1)).status)
        }
    }

    @Test fun incorrectIdentityTruncationAndSyntheticApplicabilityStayUnknown() {
        assertEquals(FieldStatus.UNKNOWN, ServiceEvidence.decode(report("00 64"), definition().copy(moduleApplicability = "other")).status)
        assertEquals(FieldStatus.UNKNOWN, ServiceEvidence.decode(report("00 64"), definition().copy(offset = 4)).status)
        val raw = report("00 64").recording.let { it.copy(script = it.script.copy(provenance = "RAW_CAPTURE")) }
        assertEquals(FieldStatus.UNKNOWN, ServiceEvidence.decode(OfflineDiagnostics.analyze(raw), definition()).status)
    }

    @Test fun comparisonKeepsCategoriesAndAcknowledgementSeparateFromCausality() {
        val a = ServiceSnapshot(report("00 64"), listOf(definition()), listOf(DashboardObservation(ServiceCategory.OIL, ServiceMeaning.REMAINING, 100.0, "days", "manual fixture", "synthetic time")))
        val b = ServiceSnapshot(report("00 65", "after"), listOf(definition()))
        val result = ServiceEvidence.compare(a, b, "Synthetic operation acknowledgement only")
        assertEquals(1.0, result.fields.single().delta!!, 0.0)
        assertEquals(ChangeStatus.CHANGED, result.fields.single().status)
        assertEquals(listOf(ServiceCategory.OIL, ServiceCategory.INTERMEDIATE, ServiceCategory.MAIN), result.categories)
        assertTrue(result.render().contains("causation unknown"))
        assertFalse(result.render().contains("reset verified", ignoreCase = true))
        assertEquals(ChangeStatus.NOT_COMPARABLE, ServiceEvidence.compare(a, b.copy(definitions = listOf(definition().copy(scale = 2.0)))).fields.single().status)
    }

    @Test fun repeatedOriginalAndConflictingMetadataKeepBothRowsWithoutDeltas() {
        val first = report("00 64").recording
        val second = report("00 65", "after").recording
        val digest = "ab".repeat(32)
        // Constructed provenance metadata only. No real capture or service mapping.
        fun sanitized(r: ManufacturerRecording, sha: String) = r.copy(script = r.script.copy(
            provenance = "SANITIZED_CAPTURE", sha256 = sha, evidenceLog = "constructed"))
        fun snapshot(r: ManufacturerRecording, value: Double) = ServiceSnapshot(
            OfflineDiagnostics.analyze(r), listOf(definition().copy(synthetic = false)),
            listOf(DashboardObservation(ServiceCategory.OIL, ServiceMeaning.REMAINING, value, "days", "manual fixture", r.script.id)))
        val before = snapshot(sanitized(first, digest), 100.0)
        val distinct = sanitized(second, "cd".repeat(32))
        val control = ServiceEvidence.compare(before, snapshot(distinct, 101.0))
        assertEquals(1.0, control.fields.single().delta!!, 0.0)
        assertEquals(1.0, control.dashboard.single().delta!!, 0.0)
        for (recording in listOf(
            sanitized(second, digest),
            sanitized(second, digest.uppercase()),
            distinct.copy(script = distinct.script.copy(id = first.script.id)),
            second.copy(script = second.script.copy(provenance = "RAW_CAPTURE")),
            distinct.copy(vehicleAlias = "different"),
            distinct.copy(moduleIdentity = "different"),
            distinct.copy(vehicleApplicability = "different"),
            distinct.copy(expectedResponder = "701"),
        )) {
            val result = ServiceEvidence.compare(before, snapshot(recording, 101.0))
            assertEquals(ChangeStatus.NOT_COMPARABLE, result.fields.single().status)
            assertEquals(ChangeStatus.NOT_COMPARABLE, result.dashboard.single().status)
            assertNull(result.fields.single().delta)
            assertNull(result.dashboard.single().delta)
            assertFalse(result.render().contains(digest, ignoreCase = true))
        }
    }

    @Test fun aChangedExpectedResponderInvalidatesAnEarlierAnalysis() {
        val original = report("00 64")
        val changed = original.copy(recording = original.recording.copy(expectedResponder = "701"))
        assertEquals(FieldStatus.UNKNOWN, ServiceEvidence.decode(changed, definition()).status)
    }

    @Test fun documentedExampleHasThreeDistinctOutcomes() {
        val comparison = OfflineExample.comparison()
        assertEquals(listOf(ChangeStatus.CHANGED, ChangeStatus.UNCHANGED, ChangeStatus.NOT_COMPARABLE), comparison.fields.map { it.status })
        assertEquals(FieldStatus.UNAVAILABLE, comparison.fields.last().after!!.status)
        assertTrue(OfflineExample.render().startsWith("SYNTHETIC EXAMPLE"))
    }

    @Test fun unknownVehicleIdentityAndDuplicateFieldsBlockComparison() {
        val a = ServiceSnapshot(report("00 64"), listOf(definition()))
        val noIdentity = a.report.recording.copy(vehicleAlias = null)
        val b = a.copy(report = OfflineDiagnostics.analyze(noIdentity))
        assertTrue(ServiceEvidence.compare(a,b).fields.all { it.status == ChangeStatus.NOT_COMPARABLE })
        assertEquals(FieldStatus.UNKNOWN, ServiceEvidence.decode(a.report.copy(exchanges = a.report.exchanges + a.report.exchanges), definition()).status)
    }
}
