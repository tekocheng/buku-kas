package id.kas.buku.util

import id.kas.buku.data.PaymentMethod
import id.kas.buku.data.TransactionEntity
import id.kas.buku.data.TransactionType
import java.time.LocalDate
import java.time.ZoneId

data class PaymentTotal(
    val method: PaymentMethod,
    val totalRupiah: Long,
    val count: Int,
    val percentOfIncome: Int,
)

data class ServiceRank(
    val name: String,
    val count: Int,
    val totalRupiah: Long,
)

data class DailyPoint(
    val date: LocalDate,
    val incomeRupiah: Long,
    val expenseRupiah: Long,
)

data class ReferenceSummary(
    val referenceCode: String,
    val customerName: String?,
    val customerPhone: String?,
    val visits: Int,
    val totalSpentRupiah: Long,
    val lastVisitEpochMs: Long,
)

data class ReportSummary(
    val incomeRupiah: Long,
    val expenseRupiah: Long,
    val incomeCount: Int,
    val expenseCount: Int,
    val paymentTotals: List<PaymentTotal>,
    val topServices: List<ServiceRank>,
    val dailyPoints: List<DailyPoint>,
    val referenceSummaries: List<ReferenceSummary>,
    val cashIncomeRupiah: Long = 0L,
    val cashExpenseRupiah: Long = 0L,
) {
    val netProfitRupiah: Long get() = incomeRupiah - expenseRupiah
    val cashInDrawerRupiah: Long get() = cashIncomeRupiah - cashExpenseRupiah
}

// shortcut: aggregates range rows in memory (fast for <=20k tx/range); switch to SQL GROUP BY for multi-year scans.
object ReportAggregator {
    const val MAX_CUSTOM_RANGE_DAYS = 366L

    fun bucketDailyPoints(points: List<DailyPoint>, maxBars: Int = 45): List<DailyPoint> {
        val safeMax = maxBars.coerceAtLeast(1)
        if (points.size <= safeMax) return points
        val bucketSize = (points.size + safeMax - 1) / safeMax
        return points.chunked(bucketSize).map { chunk ->
            DailyPoint(
                date = chunk.first().date,
                incomeRupiah = chunk.sumOf { it.incomeRupiah },
                expenseRupiah = chunk.sumOf { it.expenseRupiah },
            )
        }
    }

    fun summarize(
        transactions: List<TransactionEntity>,
        rangeStart: LocalDate,
        rangeEndInclusive: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ReportSummary {
        var income = 0L
        var expense = 0L
        var cashIncome = 0L
        var cashExpense = 0L
        var incomeCount = 0
        var expenseCount = 0

        val methodTotals = LongArray(PaymentMethod.entries.size)
        val methodCounts = IntArray(PaymentMethod.entries.size)
        val byService = mutableMapOf<String, Pair<Int, Long>>()
        val byDate = mutableMapOf<LocalDate, Pair<Long, Long>>()
        val byRef = mutableMapOf<String, ReferenceSummary>()

        for (tx in transactions) {
            val day = DateRanges.toLocalDate(tx.createdAtEpochMs, zoneId)
            val prevDay = byDate[day] ?: (0L to 0L)
            if (tx.type == TransactionType.INCOME) {
                income += tx.amountRupiah
                incomeCount++
                if (tx.paymentMethod == PaymentMethod.TUNAI) cashIncome += tx.amountRupiah
                methodTotals[tx.paymentMethod.ordinal] += tx.amountRupiah
                methodCounts[tx.paymentMethod.ordinal]++
                val prevSvc = byService[tx.serviceNameSnapshot] ?: (0 to 0L)
                byService[tx.serviceNameSnapshot] = (prevSvc.first + 1) to (prevSvc.second + tx.amountRupiah)
                byDate[day] = (prevDay.first + tx.amountRupiah) to prevDay.second

                val ref = Formatters.normalizeReference(tx.plateNumber)
                if (ref != null) {
                    val prevRef = byRef[ref]
                    val newer = prevRef == null || tx.createdAtEpochMs >= prevRef.lastVisitEpochMs
                    val txName = tx.customerName?.takeIf { it.isNotBlank() }
                    val txPhone = tx.customerPhone?.takeIf { it.isNotBlank() }
                    byRef[ref] = ReferenceSummary(
                        referenceCode = ref,
                        customerName = if (newer) txName ?: prevRef?.customerName else prevRef?.customerName ?: txName,
                        customerPhone = if (newer) txPhone ?: prevRef?.customerPhone else prevRef?.customerPhone ?: txPhone,
                        visits = (prevRef?.visits ?: 0) + 1,
                        totalSpentRupiah = (prevRef?.totalSpentRupiah ?: 0L) + tx.amountRupiah,
                        lastVisitEpochMs = maxOf(prevRef?.lastVisitEpochMs ?: 0L, tx.createdAtEpochMs),
                    )
                }
            } else {
                expense += tx.amountRupiah
                expenseCount++
                if (tx.paymentMethod == PaymentMethod.TUNAI) cashExpense += tx.amountRupiah
                byDate[day] = prevDay.first to (prevDay.second + tx.amountRupiah)
            }
        }

        val paymentTotals = PaymentMethod.entries.map { method ->
            val sum = methodTotals[method.ordinal]
            PaymentTotal(
                method = method,
                totalRupiah = sum,
                count = methodCounts[method.ordinal],
                percentOfIncome = Formatters.percent(sum, income),
            )
        }

        val topServices = byService.entries
            .map { ServiceRank(name = it.key, count = it.value.first, totalRupiah = it.value.second) }
            .sortedWith(compareByDescending<ServiceRank> { it.count }.thenByDescending { it.totalRupiah })
            .take(6)

        val rawEnd = if (rangeEndInclusive.isBefore(rangeStart)) rangeStart else rangeEndInclusive
        val maxAllowedEnd = rangeStart.plusDays(MAX_CUSTOM_RANGE_DAYS - 1L)
        val safeEnd = if (rawEnd.isAfter(maxAllowedEnd)) maxAllowedEnd else rawEnd
        val dayPoints = buildList {
            var cursor = rangeStart
            while (!cursor.isAfter(safeEnd)) {
                val pair = byDate[cursor] ?: (0L to 0L)
                add(DailyPoint(date = cursor, incomeRupiah = pair.first, expenseRupiah = pair.second))
                cursor = cursor.plusDays(1)
            }
        }

        val refs = byRef.values
            .sortedWith(compareByDescending<ReferenceSummary> { it.visits }.thenByDescending { it.totalSpentRupiah })

        return ReportSummary(
            incomeRupiah = income,
            expenseRupiah = expense,
            incomeCount = incomeCount,
            expenseCount = expenseCount,
            paymentTotals = paymentTotals,
            topServices = topServices,
            dailyPoints = dayPoints,
            referenceSummaries = refs,
            cashIncomeRupiah = cashIncome,
            cashExpenseRupiah = cashExpense,
        )
    }
}
