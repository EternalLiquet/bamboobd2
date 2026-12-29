package io.github.eternalliquet.bamboobd2.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.eternalliquet.bamboobd2.app.bluetooth.*
import io.github.eternalliquet.bamboobd2.app.connection.Blocker
import io.github.eternalliquet.bamboobd2.app.connection.ConnectionState
import io.github.eternalliquet.bamboobd2.core.manufacturer.porsche.Porsche
import io.github.eternalliquet.bamboobd2.core.experiment.ExperimentOutcome
import io.github.eternalliquet.bamboobd2.core.experiment.IdentificationHistory
import io.github.eternalliquet.bamboobd2.core.experiment.IdentificationPlan
import io.github.eternalliquet.bamboobd2.core.storage.FileSessionStore
import java.io.*
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.Before
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

/** Actual Android connection wiring over a constructed socket, never a car. */
@RunWith(RobolectricTestRunner::class)
class IdentificationLiveTest {
    @Before fun clearSafetyState() {
        ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("identification-safety", 0).edit().clear().commit()
    }
    @After fun restoreSafetyState() = clearSafetyState()
    private class Socket(private val prompt: Boolean = true, private val blockConnect: Boolean = false, private val initial: String = ">", private val multiFrame: Boolean = false) : RfcommSocket {
        val entered = CountDownLatch(1)
        val closed = CountDownLatch(1)
        private val release = CountDownLatch(if (blockConnect) 1 else 0)
        private val pipe = PipedOutputStream()
        override val input: InputStream = PipedInputStream(pipe, 8192)
        private val bytes = ByteArrayOutputStream()
        private var responder = "793"
        override fun connect() {
            entered.countDown()
            check(release.await(10, TimeUnit.SECONDS))
            if (prompt && closed.count > 0) { pipe.write(initial.toByteArray()); pipe.flush() }
        }
        override val output: OutputStream = object : OutputStream() {
            private val line = StringBuilder()
            override fun write(b: Int) {
                synchronized(bytes) { bytes.write(b) }
                if (b != 13) { line.append(b.toChar()); return }
                val command = line.toString(); line.setLength(0)
                if (command == "ATCRA77E") responder = "77E"
                val reply = when {
                    command == "ATI" -> "ELM327 v1.5\r>"
                    command == "AT@1" -> "OBDII to RS232 Interpreter\r>"
                    command == "ATRV" -> "12.6V\r>"
                    command.startsWith("AT") -> "OK\r>"
                    command == "0322F18700000000" && multiFrame ->
                        "$responder 10 0E 62 F1 87 54 45 53\r$responder 21 54 31 32 33 34 35 36\r$responder 22 37 00 00 00 00 00 00\r>"
                    command == "0322F18700000000" -> "NO DATA\r>"
                    else -> error("Unexpected command: $command")
                }
                pipe.write(reply.toByteArray()); pipe.flush()
            }
        }
        override fun close() { closed.countDown(); release.countDown(); runCatching { pipe.close() }; runCatching { input.close() } }
        fun writes() = synchronized(bytes) { bytes.toString("US-ASCII").split('\r').filter { it.isNotEmpty() } }
    }
    /** Queued sockets first (the normal vehicle connections), then the experiment's [socket]. */
    private class Platform(val socket: Socket) : BluetoothPlatform {
        var opens = 0
        val queue = ArrayDeque<RfcommSocket>()
        override val connectPermission: String? = null
        override fun availability() = BluetoothAvailability.Ready(listOf(device))
        override fun openSocket(address: String): RfcommSocket { opens++; return queue.removeFirstOrNull() ?: socket }
    }
    /** Connects to a constructed Cayenne and confirms the 92A, the only state that offers the experiment. */
    private fun allow(model: AppViewModel, p: Platform): ScriptedElmSocket {
        val car = ScriptedElmSocket(TestCars.cayenne)
        p.queue.add(car)
        model.connectForTest()
        assertNull(model.experimentAdapter())
        model.confirmProfile(Porsche.CAYENNE_92A.id)
        assertNotNull(model.experimentAdapter())
        assertEquals(TestCars.IDENTIFY_WITH_VIN, car.writes())
        return car
    }
    private fun vm(platform: Platform) = AppViewModel(ApplicationProvider.getApplicationContext<Application>(),
        FileSessionStore(Files.createTempDirectory("experiment-test").toFile()), Dispatchers.IO, platform)
    private fun until(description: String = "condition", condition: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(15)
        while (!condition()) {
            check(System.nanoTime() < end) { "$description not reached" }
            ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
            Thread.sleep(5)
        }
    }
    @Test fun realConnectionWiringRunsOnlyFixedReadsAndSavesPrivateReport() {
        val p = Platform(Socket()); val vm = vm(p)
        val car = allow(vm, p)
        assertTrue(vm.startExperiment(reviewed = true))
        // The normal connection closed before the experiment opened its own; it sent nothing more.
        assertTrue(car.isClosed)
        assertEquals(TestCars.IDENTIFY_WITH_VIN, car.writes())
        until { !vm.experiment.value.busy }
        val result = vm.experiment.value.result!!
        assertEquals(ExperimentOutcome.OBSERVED, result.outcome)
        assertEquals("RAW_CAPTURE", result.recording.provenance)
        assertEquals(listOf("0322F18700000000", "0322F18700000000"), p.socket.writes().filter { !it.startsWith("AT") })
        assertTrue(p.socket.writes().contains("ATSH714"))
        assertEquals(2, p.opens)
        assertTrue(p.socket.closed.await(1, TimeUnit.SECONDS))
        assertTrue(vm.experiment.value.saved)
        assertFalse(vm.experimentReport().contains(device.address))
        assertTrue(vm.experimentReport().contains("RAW_CAPTURE"))
    }
    @Test fun realWiringCollectsBothRepliesWithTwoHostReadsAndNoManualContinuation() {
        val p = Platform(Socket(prompt = false, multiFrame = true)); val model = vm(p)
        allow(model, p)
        assertTrue(model.startExperiment(reviewed = true))
        until { !model.experiment.value.busy }
        assertEquals(ExperimentOutcome.OBSERVED, model.experiment.value.result!!.outcome)
        assertEquals(listOf("0322F18700000000", "0322F18700000000"),
            p.socket.writes().filter { !it.startsWith("AT") })
        assertEquals(listOf("ATFCSH729", "ATFCSH714"), p.socket.writes().filter { it.startsWith("ATFCSH") })
        assertEquals(2, p.socket.writes().count { it == "ATCFC1" })
        assertTrue(model.experimentReport().contains("adapter-managed"))
        assertTrue(model.experimentReport().contains("TEST1234567"))
        assertTrue(model.experimentReuseRequired.value)
        assertTrue(p.socket.closed.await(1, TimeUnit.SECONDS))
    }
    @Test fun bOnlyNeedsReviewAndCurrent92AAndUsesOneFixedReadOnItsOwnSocket() {
        val p = Platform(Socket(multiFrame = true))
        val model = vm(p)
        val plan = IdentificationPlan.B_ONLY
        val car = ScriptedElmSocket(TestCars.cayenne).also { p.queue.add(it) }
        model.connectForTest()
        assertFalse(model.startExperiment(reviewed = true, plan = plan))
        model.confirmProfile(Porsche.CAYENNE_92A.id)
        assertFalse(model.startExperiment(reviewed = false, plan = plan))
        assertFalse(car.isClosed)
        assertEquals(1, p.opens)
        assertTrue(model.startExperiment(reviewed = true, plan = plan))
        assertTrue(car.isClosed)
        assertEquals(TestCars.IDENTIFY_WITH_VIN, car.writes())
        until { !model.experiment.value.busy }
        assertEquals(2, p.opens)
        assertEquals(listOf(
            "ATPC", "ATD", "ATM0", "ATI", "ATE0", "ATL0", "ATS1", "ATH1", "ATD0", "ATR1", "ATAT0",
            "ATST7D", "ATTP6", "ATCAF0", "ATCFC0", "ATCEA", "ATAL", "ATSH714", "ATCRA77E", "ATFCSH714",
            "ATFCSD30020A", "ATFCSM1", "ATCFC1", "ATBI", "0322F18700000000",
        ), p.socket.writes())
        assertTrue(p.socket.closed.await(1, TimeUnit.SECONDS))
        assertEquals(plan, model.experiment.value.plan)
        assertEquals(ExperimentOutcome.OBSERVED, model.experiment.value.result!!.outcome)
        assertEquals(plan.id, model.experiment.value.result!!.recording.id)
        val report = requireNotNull(runBlocking { model.savedExperimentReport() })
        assertEquals(plan.id, JSONObject(report).getString("plan"))
        val review = requireNotNull(IdentificationHistory.analyze(report))
        assertEquals(7, review.planVersion)
        assertEquals("ELM327 v1.5", review.scannerVersion)
        assertEquals("B", review.routes.single().route)
        assertEquals("TEST1234567", review.routes.single().partNumber)
        assertTrue(vm(p).experimentReuseRequired.value)
        assertFalse(model.connectVehicle())
        assertEquals(2, p.opens)
    }

    @Test fun offlinePlanCannotOpenASocketAndHostPlanOnlyContinuesThePartNumberRead() {
        val p = Platform(Socket())
        val model = vm(p)
        val car = allow(model, p)
        val plan = IdentificationPlan.B_HOST
        assertFalse(model.startExperiment(reviewed = true, plan = IdentificationPlan.CLUSTER_READ))
        assertFalse(model.startExperiment(reviewed = false, plan = plan))
        assertFalse(car.isClosed)
        assertFalse(model.experimentReuseRequired.value)
        assertNull(model.experiment.value.captureId)
        assertEquals(1, p.opens)

        val host = ScriptedElmSocket { command ->
            when {
                command == "ATI" -> "ELM327 v1.5\r>"
                command.startsWith("AT") -> "OK\r>"
                command == "0322F18700000000" -> "77E 10 0E 62 F1 87 54 45 53\r>"
                command == "30020A0000000000" -> "77E 21 54 31 32 33 34 35 36\r77E 22 37 00 00 00 00 00 00\r>"
                else -> null
            }
        }
        p.queue.add(host)
        assertTrue(model.startExperiment(reviewed = true, plan = plan))
        until { !model.experiment.value.busy }
        assertEquals(2, p.opens)
        assertTrue(car.isClosed && host.isClosed)
        assertEquals(TestCars.IDENTIFY_WITH_VIN, car.writes())
        val writes = host.writes().split('\r').filter { it.isNotEmpty() }
        assertTrue(writes.containsAll(listOf("ATST19", "ATCFC0", "ATSH714", "ATCRA77E")))
        assertFalse("ATCFC1" in writes)
        assertEquals(listOf("0322F18700000000", "30020A0000000000"), writes.filterNot { it.startsWith("AT") })
        assertTrue(model.experimentReuseRequired.value)
        assertEquals(ExperimentOutcome.OBSERVED, model.experiment.value.result!!.outcome)
        val saved = requireNotNull(runBlocking { model.savedExperimentReport() })
        val review = requireNotNull(IdentificationHistory.analyze(saved))
        assertEquals(plan.id, review.planId)
        assertEquals("TEST1234567", review.routes.single().partNumber)

        val sessions = JSONObject(model.diagnostics.export().json!!).getJSONArray("sessions")
        val events = sessions.getJSONObject(sessions.length() - 1).getJSONArray("events")
        val log = (0 until events.length()).map { events.getJSONObject(it) }
        val detail = log.single { it.getString("kind") == "operation_end" }.getString("detail")
        val note = log.single { it.optString("source") == "experiment" }.getString("text")
        for (text in listOf(detail, note)) {
            assertFalse("TEST1234567" in text)
            assertFalse("54 45 53 54" in text)
        }
    }

    @Test fun noInitialPromptStillCompletesFixedReads() {
        val p = Platform(Socket(prompt = false)); val vm = vm(p)
        allow(vm, p)
        assertTrue(vm.startExperiment(reviewed = true))
        until { !vm.experiment.value.busy }
        assertEquals(ExperimentOutcome.OBSERVED, vm.experiment.value.result!!.outcome)
        assertEquals("ATPC", p.socket.writes().first())
        assertEquals(2, p.socket.writes().count { it == "0322F18700000000" })
        assertTrue(p.socket.closed.await(1, TimeUnit.SECONDS))
        assertEquals(2, p.opens)
    }
    @Test fun explicitReviewAndExclusiveOwnershipAreRequiredAndBackgroundClosesConnect() {
        val p = Platform(Socket(blockConnect = true)); val vm = vm(p)
        allow(vm, p)
        assertFalse(vm.startExperiment(reviewed = false))
        assertEquals(1, p.opens)
        assertTrue(vm.startExperiment(reviewed = true, plan = IdentificationPlan.B_ONLY))
        until("experiment socket connect entered") { p.socket.entered.count == 0L }
        vm.startBench(device)
        assertFalse(vm.startLive())
        assertFalse(vm.startRecording())
        assertFalse(vm.startExperiment(reviewed = true))
        assertFalse(vm.connectVehicle())
        assertEquals(2, p.opens)
        vm.onAppBackgrounded()
        until("background cancellation completed: ${vm.experiment.value.phase}") { !vm.experiment.value.busy }
        assertEquals(IdentificationPlan.B_ONLY.id, JSONObject(vm.experimentReport()).getString("plan"))
        assertFalse(vm.experimentReuseRequired.value)
        assertTrue(p.socket.closed.await(1, TimeUnit.SECONDS))
        assertTrue(p.socket.writes().isEmpty())
        assertEquals(2, p.opens)
    }
    @Test fun unsettledStartupWithoutWritesDoesNotBlockOlderFunctions() {
        val p = Platform(Socket(initial = "unfinished")); val model = vm(p)
        allow(model, p)
        assertTrue(model.startExperiment(reviewed = true))
        until { !model.experiment.value.busy }
        assertEquals(ExperimentOutcome.STOPPED, model.experiment.value.result!!.outcome)
        assertTrue(p.socket.writes().isEmpty())
        assertFalse(model.experimentReuseRequired.value)
        assertFalse(vm(p).experimentReuseRequired.value)
        val normal = Platform(Socket(prompt = false))
        val next = vm(normal)
        next.startBench(device)
        until { normal.socket.closed.count == 0L }
        assertEquals(listOf("ATI", "AT@1", "ATRV"), normal.socket.writes())
    }
    @Test fun exportKeepsReviewedSnapshotAndNeverSuppliesAnEmptyFallback() {
        val model = vm(Platform(Socket()))
        val reviewed = "{\"reviewed\":true}"
        assertTrue(model.prepareExperimentExport(reviewed))
        assertEquals(reviewed, model.takeExperimentExport())
        assertNull(model.takeExperimentExport())
        assertFalse(model.prepareExperimentExport(""))
        assertNull(model.takeExperimentExport())
        // A recreated process has no reviewed snapshot and must not write an empty report.
        assertNull(vm(Platform(Socket())).takeExperimentExport())
    }
    @Test fun reuseGuardSurvivesViewModelRecreationUntilOwnerConfirmsPowerCycle() {
        val p = Platform(Socket(prompt = false)); val first = vm(p)
        allow(first, p)
        assertTrue(first.startExperiment(reviewed = true))
        until { !first.experiment.value.busy }
        // The home screen shows the power-cycle requirement instead of a Connect button.
        until { first.connection.value is ConnectionState.Blocked }
        val next = vm(p)
        assertTrue(next.experimentReuseRequired.value)
        next.startBench(device)
        assertFalse(next.startLive())
        assertFalse(next.startRecording())
        assertFalse(next.startExperiment(reviewed = true))
        assertFalse(next.connectVehicle())
        assertEquals(Blocker.POWER_CYCLE_REQUIRED, (next.connection.value as ConnectionState.Blocked).blocker)
        assertEquals(2, p.opens)
        next.confirmExperimentAdapterPowerCycle()
        assertFalse(next.experimentReuseRequired.value)
        assertTrue(next.connection.value is ConnectionState.Disconnected)
        assertFalse(vm(p).experimentReuseRequired.value)
    }
    @Test fun existingBenchOwnerPreventsExperimentConnection() {
        val p = Platform(Socket(blockConnect = true)); val vm = vm(p)
        val car = allow(vm, p)
        vm.startBench(device)
        // The bench check closed the normal connection first; one connection at a time.
        assertTrue(car.isClosed)
        until { p.socket.entered.count == 0L }
        assertFalse(vm.startExperiment(reviewed = true))
        assertFalse(vm.connectVehicle())
        assertEquals(2, p.opens)
        vm.cancelBench()
        until { p.socket.closed.count == 0L }
    }
    @Test fun experimentNeedsThisConnectionsConfirmedCayenneNeverAnEarlierCar() {
        val p = Platform(Socket()); val model = vm(p)
        val brz = ScriptedElmSocket(TestCars.brz).also { p.queue.add(it) }
        model.connectForTest()
        model.confirmProfile(Porsche.CAYENNE_92A.id)
        assertNull(model.experimentAdapter())
        assertFalse(model.startExperiment(reviewed = true))

        model.disconnectVehicle()
        p.queue.add(ScriptedElmSocket(TestCars.cayenne))
        model.connectForTest()
        assertNull(model.experimentAdapter())
        model.confirmProfile(Porsche.CAYENNE_92A.id)
        assertNotNull(model.experimentAdapter())

        // Same scanner moved back to the BRZ: the confirmed Cayenne does not carry over.
        model.disconnectVehicle()
        val brzAgain = ScriptedElmSocket(TestCars.brz).also { p.queue.add(it) }
        model.connectForTest()
        assertNull(model.experimentAdapter())
        assertFalse(model.startExperiment(reviewed = true))
        assertEquals(3, p.opens)
        // Only the generic identification sequence ever reached either BRZ connection.
        assertEquals(TestCars.IDENTIFY_WITH_VIN, brz.writes())
        assertEquals(TestCars.IDENTIFY_WITH_VIN, brzAgain.writes())
        assertTrue(p.socket.writes().isEmpty())
    }
    companion object { private val device = TEST_SCANNER }
}
