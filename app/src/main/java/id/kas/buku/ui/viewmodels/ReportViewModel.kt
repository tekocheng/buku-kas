package id.kas.buku.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.kas.buku.data.TransactionDao
import id.kas.buku.util.DateRanges
import id.kas.buku.util.ReportAggregator
import id.kas.buku.util.ReportPeriod
import id.kas.buku.util.ReportSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class ReportFilter(
    val period: ReportPeriod = ReportPeriod.TODAY,
    val customStart: LocalDate = LocalDate.now().minusDays(6),
    val customEnd: LocalDate = LocalDate.now(),
) {
    fun resolvedDates(today: LocalDate = LocalDate.now()): Pair<LocalDate, LocalDate> = when (period) {
        ReportPeriod.TODAY -> today to today
        ReportPeriod.WEEK -> {
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            monday to monday.plusDays(6)
        }
        ReportPeriod.MONTH -> today.withDayOfMonth(1) to today.withDayOfMonth(today.lengthOfMonth())
        ReportPeriod.CUSTOM -> {
            if (customEnd.isBefore(customStart)) customEnd to customStart else customStart to customEnd
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReportViewModel(
    transactionDao: TransactionDao,
) : ViewModel() {
    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    private val _filter = MutableStateFlow(ReportFilter(customStart = _today.value.minusDays(6), customEnd = _today.value))
    val filter: StateFlow<ReportFilter> = _filter.asStateFlow()

    private val _rangeNotice = MutableStateFlow<String?>(null)
    val rangeNotice: StateFlow<String?> = _rangeNotice.asStateFlow()

    val summary: StateFlow<ReportSummary> = combine(_filter, _today) { f, currentToday -> f to currentToday }
        .flatMapLatest { (f, currentToday) ->
            val (startDate, endDate) = f.resolvedDates(currentToday)
            val epoch = DateRanges.forDateRange(startDate, endDate)
            transactionDao.observeInRange(epoch.startMsInclusive, epoch.endMsExclusive)
                .map { rows -> ReportAggregator.summarize(rows, startDate, endDate) }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            ReportAggregator.summarize(emptyList(), _today.value, _today.value),
        )

    fun refreshTodayIfNeeded() {
        val now = LocalDate.now()
        if (_today.value != now) {
            _today.value = now
        }
    }

    fun selectPeriod(period: ReportPeriod) {
        _rangeNotice.value = null
        _filter.update { it.copy(period = period) }
    }

    fun setCustomRange(start: LocalDate, end: LocalDate) {
        val (safeStart, safeEnd) = if (end.isBefore(start)) end to start else start to end
        val days = ChronoUnit.DAYS.between(safeStart, safeEnd) + 1L
        val clampedEnd = if (days > ReportAggregator.MAX_CUSTOM_RANGE_DAYS) {
            _rangeNotice.value = "Rentang maksimal ${ReportAggregator.MAX_CUSTOM_RANGE_DAYS} hari; otomatis dipotong."
            safeStart.plusDays(ReportAggregator.MAX_CUSTOM_RANGE_DAYS - 1L)
        } else {
            _rangeNotice.value = null
            safeEnd
        }
        _filter.update { it.copy(period = ReportPeriod.CUSTOM, customStart = safeStart, customEnd = clampedEnd) }
    }
}
