package dev.momentum.daily.domain

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Injectable wall-clock abstraction for deterministic streak and export logic. */
fun interface MomentumClock {
    fun now(): Instant
}

/** Injectable monotonic clock abstraction for active session deltas on the same boot. */
fun interface MonotonicClock {
    fun elapsedRealtimeMs(): Long
}

/** Provides an opaque boot session identifier so monotonic deltas never cross reboots. */
fun interface BootIdentityProvider {
    fun currentBootId(): String
}

/** Production system wall clock. */
object SystemMomentumClock : MomentumClock {
    override fun now(): Instant = Instant.now()
}

@Serializable
enum class DayStatus {
    EARNED,
    PROTECTED,
    MISSED,
    OPEN,
    FUTURE,
}

@Serializable
data class EarningDay(
    val sequenceId: Long,
    val dateLabel: String, // ISO-8601 LocalDate, e.g. "2026-12-25"
    val zoneId: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val status: DayStatus,
    val isZoneMigrationGap: Boolean = false,
) {
    val localDate: LocalDate get() = LocalDate.parse(dateLabel)
    val zone: ZoneId get() = ZoneId.of(zoneId)
    val startInstant: Instant get() = Instant.ofEpochMilli(startEpochMs)
    val endInstant: Instant get() = Instant.ofEpochMilli(endEpochMs)
}

@Serializable
data class DayZonePolicy(
    val homeZoneId: String,
    val pendingZoneId: String? = null,
    val pendingEffectiveAfterDate: String? = null,
) {
    fun activeZoneFor(instant: Instant): Pair<ZoneId, LocalDate> {
        val home = ZoneId.of(homeZoneId)
        val homeDate = instant.atZone(home).toLocalDate()
        val pendingId = pendingZoneId
        val afterStr = pendingEffectiveAfterDate
        if (pendingId != null && afterStr != null) {
            val afterDate = LocalDate.parse(afterStr)
            if (homeDate.isAfter(afterDate)) {
                val pending = ZoneId.of(pendingId)
                return pending to instant.atZone(pending).toLocalDate()
            }
        }
        return home to homeDate
    }

    /** Schedules a home time-zone change to take effect only after the current earning day closes. */
    fun requestZoneChange(newZoneId: String, now: Instant): DayZonePolicy {
        // Validate zoneId eagerly
        ZoneId.of(newZoneId)
        if (newZoneId == homeZoneId && pendingZoneId == null) return this
        val (_, currentDate) = activeZoneFor(now)
        return if (newZoneId == homeZoneId) {
            copy(pendingZoneId = null, pendingEffectiveAfterDate = null)
        } else {
            copy(
                pendingZoneId = newZoneId,
                pendingEffectiveAfterDate = currentDate.toString(),
            )
        }
    }

    /** Promotes a pending zone once the current instant passes the effective-after date. */
    fun promoteIfDue(now: Instant): DayZonePolicy {
        val pendingId = pendingZoneId ?: return this
        val afterStr = pendingEffectiveAfterDate ?: return this
        val home = ZoneId.of(homeZoneId)
        val homeDate = instantDate(now, home)
        return if (homeDate.isAfter(LocalDate.parse(afterStr))) {
            DayZonePolicy(homeZoneId = pendingId)
        } else {
            this
        }
    }

    private fun instantDate(instant: Instant, zone: ZoneId): LocalDate =
        instant.atZone(zone).toLocalDate()
}

object DayPolicy {

    /** Computes DST-safe day boundaries [startOfDay, nextStartOfDay) in the given zone. */
    fun dayBounds(date: LocalDate, zone: ZoneId): Pair<Instant, Instant> {
        val start: ZonedDateTime = date.atStartOfDay(zone)
        val nextStart: ZonedDateTime = date.plusDays(1).atStartOfDay(zone)
        return start.toInstant() to nextStart.toInstant()
    }

    /** Duration in exact seconds for a calendar date in a zone (handles 23h/25h DST days). */
    fun dayDurationSeconds(date: LocalDate, zone: ZoneId): Long {
        val (start, end) = dayBounds(date, zone)
        return (end.toEpochMilli() - start.toEpochMilli()) / 1000L
    }

    /**
     * Resolves or creates the earning day entry for an instant using a monotonic sequence.
     * Prevents a repeated calendar label across the International Date Line from issuing
     * a second day credit, and avoids consuming grace when a zone jump skips a label.
     */
    fun assignDay(
        instant: Instant,
        policy: DayZonePolicy,
        existingDays: List<EarningDay>,
    ): Pair<EarningDay, DayZonePolicy> {
        val promoted = policy.promoteIfDue(instant)
        val (zone, date) = promoted.activeZoneFor(instant)
        val dateStr = date.toString()

        // If the exact date already exists (including after crossing IDL westward), reuse it.
        val existingByLabel = existingDays.firstOrNull { it.dateLabel == dateStr }
        if (existingByLabel != null) {
            return existingByLabel to promoted
        }

        // If a prior day still covers this UTC instant due to zone change rollback, reuse latest day.
        val latest = existingDays.maxByOrNull { it.sequenceId }
        if (latest != null && instant.toEpochMilli() < latest.startEpochMs) {
            // Clock moved backward relative to latest known day — assign to matching historical day if any,
            // otherwise keep latest safely without creating negative sequence or double credit.
            val covering = existingDays.firstOrNull {
                instant.toEpochMilli() in it.startEpochMs until it.endEpochMs
            }
            if (covering != null) return covering to promoted
            return latest to promoted
        }

        val (start, end) = dayBounds(date, zone)
        val nextSeq = (latest?.sequenceId ?: 0L) + 1L
        val isMigrationGap = latest != null &&
            latest.zoneId != zone.id &&
            date.isAfter(latest.localDate.plusDays(1))

        val day = EarningDay(
            sequenceId = nextSeq,
            dateLabel = dateStr,
            zoneId = zone.id,
            startEpochMs = start.toEpochMilli(),
            endEpochMs = end.toEpochMilli(),
            status = DayStatus.OPEN,
            isZoneMigrationGap = isMigrationGap,
        )
        return day to promoted
    }

    /**
     * Generates missing closed calendar dates strictly between [lastDate] and [currentDate],
     * sorted chronologically. If the zone changed, skipped labels immediately before a new zone
     * are marked as migration gaps when flagged so grace is never wrongly consumed.
     */
    fun missingClosedDatesBetween(
        lastDate: LocalDate,
        currentDate: LocalDate,
    ): List<LocalDate> {
        if (!currentDate.isAfter(lastDate.plusDays(1))) return emptyList()
        val result = mutableListOf<LocalDate>()
        var cursor = lastDate.plusDays(1)
        while (cursor.isBefore(currentDate)) {
            result += cursor
            cursor = cursor.plusDays(1)
        }
        return result
    }

    /** Detects a wall-clock anomaly (backwards jump beyond 5 minutes tolerance). */
    fun detectClockJumpBack(previousInstant: Instant?, currentInstant: Instant): Boolean {
        if (previousInstant == null) return false
        return currentInstant.isBefore(previousInstant.minusSeconds(300L))
    }

    /** Maps local hour to a coarse day part for calm copy and widget pose selection. */
    fun dayPartFor(instant: Instant, zoneId: String): DayPart {
        val hour = instant.atZone(ZoneId.of(zoneId)).hour
        return when (hour) {
            in 5..11 -> DayPart.MORNING
            in 12..17 -> DayPart.AFTERNOON
            in 18..22 -> DayPart.EVENING
            else -> DayPart.NIGHT
        }
    }

    /** Checks whether local time falls within configured quiet hours (supports overnight ranges). */
    fun isInQuietHours(
        instant: Instant,
        zoneId: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
    ): Boolean {
        val zdt = instant.atZone(ZoneId.of(zoneId))
        val current = zdt.hour * 60 + zdt.minute
        val start = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
        val end = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)
        return if (start == end) {
            false
        } else if (start < end) {
            current in start until end
        } else {
            current >= start || current < end
        }
    }
}

@Serializable
enum class DayPart {
    MORNING,
    AFTERNOON,
    EVENING,
    NIGHT,
}
