package id.kas.buku.util

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class ReportPeriod(val label: String) {
    TODAY("Hari"),
    WEEK("Minggu"),
    MONTH("Bulan"),
    CUSTOM("Rentang"),
}

data class EpochRange(
    val startMsInclusive: Long,
    val endMsExclusive: Long,
)

object DateRanges {
    fun forLocalDate(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): EpochRange {
        val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return EpochRange(start, end)
    }

    fun forDateRange(
        startDate: LocalDate,
        endDateInclusive: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): EpochRange {
        val safeEnd = if (endDateInclusive.isBefore(startDate)) startDate else endDateInclusive
        val start = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = safeEnd.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return EpochRange(start, end)
    }

    fun forPeriod(
        period: ReportPeriod,
        today: LocalDate = LocalDate.now(),
        customStart: LocalDate = today,
        customEnd: LocalDate = today,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): EpochRange = when (period) {
        ReportPeriod.TODAY -> forLocalDate(today, zoneId)
        ReportPeriod.WEEK -> {
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            forDateRange(monday, monday.plusDays(6), zoneId)
        }
        ReportPeriod.MONTH -> {
            val first = today.withDayOfMonth(1)
            val last = today.withDayOfMonth(today.lengthOfMonth())
            forDateRange(first, last, zoneId)
        }
        ReportPeriod.CUSTOM -> forDateRange(customStart, customEnd, zoneId)
    }

    fun toLocalDate(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()
}
