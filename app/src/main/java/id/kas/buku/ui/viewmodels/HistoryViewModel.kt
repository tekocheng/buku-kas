package id.kas.buku.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.kas.buku.data.PaymentMethod
import id.kas.buku.data.TransactionDao
import id.kas.buku.data.TransactionEntity
import id.kas.buku.data.TransactionType
import id.kas.buku.util.DateRanges
import id.kas.buku.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class HistoryFilter(
    val date: LocalDate = LocalDate.now(),
    val type: TransactionType? = null,
    val method: PaymentMethod? = null,
    val query: String = "",
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val transactionDao: TransactionDao,
    private val onDataChanged: () -> Unit = {},
) : ViewModel() {
    private val _filter = MutableStateFlow(HistoryFilter())
    val filter: StateFlow<HistoryFilter> = _filter.asStateFlow()

    val transactions: StateFlow<List<TransactionEntity>> = _filter
        .flatMapLatest { f ->
            val range = DateRanges.forLocalDate(f.date)
            transactionDao.observeInRange(range.startMsInclusive, range.endMsExclusive)
        }
        .combine(_filter) { items, f ->
            val q = f.query.trim().lowercase()
            items.filter { tx ->
                (f.type == null || tx.type == f.type) &&
                    (f.method == null || tx.paymentMethod == f.method) &&
                    (
                        q.isEmpty() ||
                            tx.plateNumber.orEmpty().lowercase().contains(q) ||
                            tx.serviceNameSnapshot.lowercase().contains(q) ||
                            tx.customerName.orEmpty().lowercase().contains(q)
                        )
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun shiftDate(days: Long) {
        _filter.update { it.copy(date = it.date.plusDays(days)) }
    }

    fun setDate(date: LocalDate) {
        _filter.update { it.copy(date = date) }
    }

    fun setType(type: TransactionType?) {
        _filter.update { it.copy(type = type) }
    }

    fun setMethod(method: PaymentMethod?) {
        _filter.update { it.copy(method = method) }
    }

    fun setQuery(query: String) {
        _filter.update { it.copy(query = query) }
    }

    fun updateTransaction(
        original: TransactionEntity,
        amountRaw: String,
        label: String,
        method: PaymentMethod,
        referenceRaw: String,
        note: String,
    ): String? {
        val amount = Formatters.parseRupiahDigits(amountRaw) ?: return "Nominal tidak valid."
        if (amount <= 0L) return "Nominal harus lebih dari Rp 0."
        val cleanedLabel = label.trim()
        if (cleanedLabel.isEmpty()) return "Nama item wajib diisi."

        val updated = original.copy(
            amountRupiah = amount,
            serviceNameSnapshot = cleanedLabel,
            paymentMethod = method,
            plateNumber = if (original.type == TransactionType.INCOME) Formatters.normalizeReference(referenceRaw) else null,
            note = note.trim(),
        )
        viewModelScope.launch {
            transactionDao.update(updated)
            onDataChanged()
        }
        return null
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            transactionDao.deleteById(id)
            onDataChanged()
        }
    }
}
