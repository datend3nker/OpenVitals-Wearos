package tech.mmarca.openvitals.healthconnect

import android.util.Log
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.testing.FakeHealthConnectClient
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import tech.mmarca.healthcalculations.model.HeartRateInsightBucketDuration

/**
 * A long window must never come back sample by sample. 28 days of a 1 Hz
 * source is 2.4 million samples, and reading them for one maximum ran the
 * app out of memory.
 */
class HeartRateReadBoundsTest {
    private val start: Instant = Instant.parse("2026-06-01T00:00:00Z")
    private val spikeAt: Instant = start.plus(Duration.ofHours(30))

    @Before
    fun setUp() {
        HealthConnectRateLimitBackoff.resetForTest()
        mockkStatic(Log::class)
        every { Log.d(any(), any<String>()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.w(any(), any<String>(), any()) } returns 0
        every { Log.e(any(), any<String>(), any()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkStatic(Log::class)
        HealthConnectRateLimitBackoff.resetForTest()
    }

    @Test
    fun `the maximum comes from an aggregate, over any window`() = runTest {
        val client = seeded(days = 3)

        val max = reader(client).readMaxHeartRate(start, start.plus(Duration.ofDays(3)))

        assertThat(max).isEqualTo(187L)
    }

    @Test
    fun `a day is still read sample by sample`() = runTest {
        val client = seeded(days = 3)

        val samples = reader(client).readRawHeartRateSamples(start, start.plus(Duration.ofHours(24)))

        assertThat(samples).hasSize(24 * 60)
        assertThat(client.groupByDurationRequestRanges).isEmpty()
    }

    @Test
    fun `a window past the raw limit comes back as buckets`() = runTest {
        val client = seeded(days = 3)
        val end = start.plus(Duration.ofDays(3))

        val samples = reader(client).readRawHeartRateSamples(start, end)

        val bucketsInWindow = Duration.between(start, end).dividedBy(HeartRateInsightBucketDuration)
        // The walk splits on local days. An edge window of four hours or less stays raw: 240 minute samples each.
        val rawEdgeSamples = 2 * 240L
        assertThat(samples).isNotEmpty()
        assertThat(samples.size.toLong()).isAtMost(bucketsInWindow + rawEdgeSamples)
        assertThat(samples.size).isLessThan(3 * 24 * 60 / 3)
        assertThat(client.groupByDurationRequestRanges).isNotEmpty()
    }

    /** One record per six hours, a sample a minute at 62 bpm, and one 187 bpm spike. */
    private suspend fun seeded(days: Int): AggregatingFakeHealthConnectClient {
        val inner = FakeHealthConnectClient()
        val records = (0 until days * 4).map { index ->
            val recordStart = start.plus(Duration.ofHours(6L * index))
            val recordEnd = recordStart.plus(Duration.ofHours(6))
            HeartRateRecord(
                startTime = recordStart,
                startZoneOffset = ZoneOffset.UTC,
                endTime = recordEnd,
                endZoneOffset = ZoneOffset.UTC,
                samples = generateSequence(recordStart) { it.plusSeconds(60) }
                    .takeWhile { it.isBefore(recordEnd) }
                    .map { HeartRateRecord.Sample(time = it, beatsPerMinute = if (it == spikeAt) 187L else 62L) }
                    .toList(),
                metadata = Metadata.activelyRecorded(device = Device(type = Device.TYPE_WATCH)),
            )
        }
        inner.insertRecords(records)
        return AggregatingFakeHealthConnectClient(inner)
    }

    private fun reader(client: AggregatingFakeHealthConnectClient): HeartHealthReader {
        val diagnostics = mockk<HealthConnectDiagnostics>()
        every { diagnostics.summary() } returns "test"
        return HeartHealthReader(
            HealthConnectReaderSupport(
                clientProvider = { client },
                diagnostics = diagnostics,
                rateLimitMessage = { "rate limited" },
            ),
            "tech.mmarca.openvitals",
        )
    }

    @Test
    fun `daytime hrv windows are read apart by client record id and kept out of the night`() = runTest {
        val inner = FakeHealthConnectClient()
        fun hrv(minutes: Long, clientId: String?, ms: Double) = HeartRateVariabilityRmssdRecord(
            time = start.plus(Duration.ofMinutes(minutes)),
            zoneOffset = ZoneOffset.UTC,
            heartRateVariabilityMillis = ms,
            metadata = if (clientId == null) {
                Metadata.activelyRecorded(device = Device(type = Device.TYPE_WATCH))
            } else {
                Metadata.activelyRecorded(device = Device(type = Device.TYPE_WATCH), clientRecordId = clientId)
            },
        )
        inner.setPackageName("tech.mmarca.openwatch")
        inner.insertRecords(
            listOf(
                hrv(1, "wearos_hrvday_100", 40.0),
                hrv(2, "wearos_hrvday_200@salt", 42.0),
                hrv(3, "wearos_hrv_300", 60.0),
                hrv(4, null, 65.0),
            ),
        )
        // Another app writing the same id is no still-wrist window: an ordinary reading.
        inner.setPackageName("com.example.other")
        inner.insertRecords(listOf(hrv(5, "wearos_hrvday_999", 70.0)))
        val reader = reader(AggregatingFakeHealthConnectClient(inner))
        val end = start.plus(Duration.ofHours(1))

        val split = reader.readHrvSamplesByKind(start, end)

        assertThat(split.daytime.map { it.rmssdMs }).containsExactly(40.0, 42.0).inOrder()
        assertThat(split.night.map { it.rmssdMs }).containsExactly(60.0, 65.0, 70.0).inOrder()
        assertThat(reader.readHrvSamples(start, end).map { it.rmssdMs }).containsExactly(60.0, 65.0, 70.0).inOrder()
    }

    @Test
    fun `daytime hrv windows of the debug and ci OpenWatch builds count, a lookalike package does not`() = runTest {
        val inner = FakeHealthConnectClient()
        fun hrv(minutes: Long, clientId: String, ms: Double) = HeartRateVariabilityRmssdRecord(
            time = start.plus(Duration.ofMinutes(minutes)),
            zoneOffset = ZoneOffset.UTC,
            heartRateVariabilityMillis = ms,
            metadata = Metadata.activelyRecorded(device = Device(type = Device.TYPE_WATCH), clientRecordId = clientId),
        )
        inner.setPackageName("tech.mmarca.openwatch.debug")
        inner.insertRecords(listOf(hrv(1, "wearos_hrvday_1", 40.0)))
        inner.setPackageName("tech.mmarca.openwatch.ci")
        inner.insertRecords(listOf(hrv(2, "wearos_hrvday_2", 41.0)))
        inner.setPackageName("tech.mmarca.openwatch.fake")
        inner.insertRecords(listOf(hrv(3, "wearos_hrvday_3", 70.0)))
        val reader = reader(AggregatingFakeHealthConnectClient(inner))

        val split = reader.readHrvSamplesByKind(start, start.plus(Duration.ofHours(1)))

        assertThat(split.daytime.map { it.rmssdMs }).containsExactly(40.0, 41.0).inOrder()
        assertThat(split.night.map { it.rmssdMs }).containsExactly(70.0)
    }
}
