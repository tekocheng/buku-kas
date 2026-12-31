package id.kas.buku.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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

    fun toLocalDate(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()
}
