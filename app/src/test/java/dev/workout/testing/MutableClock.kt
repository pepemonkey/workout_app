package dev.workout.testing

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** A Clock that tests move by hand. */
class MutableClock(
    var now: Instant = Instant.parse("2026-11-02T15:00:00Z"),
    private val zoneId: ZoneId = ZoneId.of("America/Chicago"),
) : Clock() {
    override fun getZone(): ZoneId = zoneId
    override fun withZone(zone: ZoneId): Clock = MutableClock(now, zone)
    override fun instant(): Instant = now

    fun advanceMillis(ms: Long) {
        now = now.plusMillis(ms)
    }
}
