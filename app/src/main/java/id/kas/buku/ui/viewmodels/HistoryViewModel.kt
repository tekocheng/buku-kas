package id.kas.buku.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.kas.buku.data.PaymentMethod
import id.kas.buku.data.TransactionDao
import id.kas.buku.data.TransactionEntity
import id.kas.buku.data.TransactionType
import id.kas.buku.util.DateRanges
import id.kas.buku.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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
    private var lastKnownToday: LocalDate = LocalDate.now()

    private val _filter = MutableStateFlow(HistoryFilter(date = lastKnownToday))
    val filter: StateFlow<HistoryFilter> = _filter.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    @Volatile
    private var isMutating = false

    val transactions: StateFlow<List<TransactionEntity>> = _filter
        .map { it.date }
        .distinctUntilChanged()
        .flatMapLatest { date ->
            val range = DateRanges.forLocalDate(date)
            transactionDao.observeInRange(range.startMsInclusive, range.endMsExclusive)
        }
        // Exclude date from combine so Room emits the new day's rows without flashing the prior day.
        .combine(_filter.map { Triple(it.type, it.method, it.query) }.distinctUntilChanged()) { items, (type, method, query) ->
            val q = query.trim().lowercase()
            items.filter { tx ->
                (type == null || tx.type == type) &&
                    (method == null || tx.paymentMethod == method) &&
                    (
                        q.isEmpty() ||
                            tx.plateNumber.orEmpty().lowercase().contains(q) ||
                            tx.serviceNameSnapshot.lowercase().contains(q) ||
                            tx.customerName.orEmpty().lowercase().contains(q) ||
                            tx.expenseCategory?.label.orEmpty().lowercase().contains(q)
                        )
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun refreshTodayIfNeeded() {
        val now = LocalDate.now()
        if (now != lastKnownToday) {
            val previousToday = lastKnownToday
            lastKnownToday = now
            _filter.update { if (it.date == previousToday) it.copy(date = now) else it }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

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
        _filter.update { it.copy(query = query.take(80)) }
    }

    fun updateTransaction(
        original: TransactionEntity,
        amountRaw: String,
        label: String,
        method: PaymentMethod,
        referenceRaw: String,
        note: String,
    ): String? {
        if (isMutating) return "Sedang memproses perubahan sebelumnya."
        val amount = Formatters.parseRupiahDigits(amountRaw) ?: return "Nominal tidak valid."
        if (amount <= 0L) return "Nominal harus lebih dari Rp 0."
        val cleanedLabel = label.trim().take(120)
        if (cleanedLabel.isEmpty()) return "Nama item wajib diisi."

        val updated = original.copy(
            amountRupiah = amount,
            serviceNameSnapshot = cleanedLabel,
            paymentMethod = method,
            plateNumber = if (original.type == TransactionType.INCOME) {
                Formatters.normalizeReference(referenceRaw)?.take(60)
            } else {
                null
            },
            note = note.trim().take(300),
        )
        isMutating = true
        viewModelScope.launch {
            try {
                transactionDao.update(updated)
                onDataChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Gagal memperbarui transaksi."
            } finally {
                isMutating = false
            }
        }
        return null
    }

    fun deleteTransaction(id: Long) {
        if (isMutating) return
        isMutating = true
        viewModelScope.launch {
            try {
                transactionDao.deleteById(id)
                onDataChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Gagal menghapus transaksi."
            } finally {
                isMutating = false
            }
        }
    }
}
