package id.kas.buku.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.kas.buku.data.ExpenseCategory
import id.kas.buku.data.PaymentMethod
import id.kas.buku.data.PeriodTotals
import id.kas.buku.data.ServiceDao
import id.kas.buku.data.ServiceEntity
import id.kas.buku.data.TransactionDao
import id.kas.buku.data.TransactionEntity
import id.kas.buku.data.TransactionType
import id.kas.buku.util.DateRanges
import id.kas.buku.util.Formatters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class CashierUiState(
    val selectedCategory: String? = null,
    val selectedService: ServiceEntity? = null,
    val customAmountText: String = "",
    val customLabel: String = "",
    val paymentMethod: PaymentMethod = PaymentMethod.TUNAI,
    val referenceInput: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val note: String = "",
    val lastSavedReceipt: TransactionEntity? = null,
    val feedbackMessage: String? = null,
    val isError: Boolean = false,
)

class CashierViewModel(
    serviceDao: ServiceDao,
    private val transactionDao: TransactionDao,
    private val onDataChanged: () -> Unit = {},
) : ViewModel() {
    val activeServices: StateFlow<List<ServiceEntity>> = serviceDao.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentReferences: StateFlow<List<String>> = transactionDao.observeRecentPlates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val today = MutableStateFlow(LocalDate.now())

    @OptIn(ExperimentalCoroutinesApi::class)
    val todayTotals: StateFlow<PeriodTotals> = today
        .flatMapLatest { date ->
            val range = DateRanges.forLocalDate(date)
            transactionDao.observeTotalsInRange(range.startMsInclusive, range.endMsExclusive)
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            PeriodTotals(incomeRupiah = 0L, expenseRupiah = 0L, incomeCount = 0, expenseCount = 0),
        )

    private val _ui = MutableStateFlow(CashierUiState())
    val ui: StateFlow<CashierUiState> = _ui.asStateFlow()

    fun refreshTodayIfNeeded() {
        val now = LocalDate.now()
        if (today.value != now) {
            today.value = now
        }
    }

    fun selectCategory(category: String?) {
        _ui.update { it.copy(selectedCategory = category) }
    }

    fun selectService(service: ServiceEntity) {
        _ui.update {
            it.copy(
                selectedService = service,
                customAmountText = service.priceRupiah.toString(),
                customLabel = service.name,
                feedbackMessage = null,
                isError = false,
            )
        }
    }

    fun clearSelection() {
        _ui.update {
            it.copy(
                selectedService = null,
                customAmountText = "",
                customLabel = "",
                feedbackMessage = null,
                isError = false,
            )
        }
    }

    fun updateAmount(raw: String) {
        _ui.update { it.copy(customAmountText = raw.filter(Char::isDigit).take(12), feedbackMessage = null) }
    }

    fun updateLabel(raw: String) {
        _ui.update { it.copy(customLabel = raw, feedbackMessage = null) }
    }

    fun selectPayment(method: PaymentMethod) {
        _ui.update { it.copy(paymentMethod = method) }
    }

    fun updateReference(raw: String) {
        _ui.update { it.copy(referenceInput = raw.uppercase()) }
    }

    fun updateCustomerName(raw: String) {
        _ui.update { it.copy(customerName = raw) }
    }

    fun updateCustomerPhone(raw: String) {
        _ui.update { it.copy(customerPhone = raw) }
    }

    fun updateNote(raw: String) {
        _ui.update { it.copy(note = raw) }
    }

    fun dismissReceipt() {
        _ui.update { it.copy(lastSavedReceipt = null) }
    }

    fun saveIncome() {
        val state = _ui.value
        val amount = Formatters.parseRupiahDigits(state.customAmountText)
        if (amount == null || amount <= 0L) {
            _ui.update { it.copy(feedbackMessage = "Masukkan nominal lebih dari Rp 0.", isError = true) }
            return
        }
        val itemName = state.customLabel.trim().ifEmpty { state.selectedService?.name.orEmpty() }
        if (itemName.isBlank()) {
            _ui.update { it.copy(feedbackMessage = "Pilih preset atau isi nama item.", isError = true) }
            return
        }

        val entity = TransactionEntity(
            type = TransactionType.INCOME,
            amountRupiah = amount,
            paymentMethod = state.paymentMethod,
            serviceId = state.selectedService?.id,
            serviceNameSnapshot = itemName,
            plateNumber = Formatters.normalizeReference(state.referenceInput),
            customerName = state.customerName.trim().takeIf { it.isNotEmpty() },
            customerPhone = state.customerPhone.trim().takeIf { it.isNotEmpty() },
            note = state.note.trim(),
            createdAtEpochMs = System.currentTimeMillis(),
        )

        viewModelScope.launch {
            val insertedId = transactionDao.insert(entity)
            onDataChanged()
            _ui.update {
                it.copy(
                    selectedService = null,
                    customAmountText = "",
                    customLabel = "",
                    referenceInput = "",
                    customerName = "",
                    customerPhone = "",
                    note = "",
                    lastSavedReceipt = entity.copy(id = insertedId),
                    feedbackMessage = "Pemasukan ${Formatters.rupiah(amount)} tersimpan.",
                    isError = false,
                )
            }
        }
    }

    fun saveExpense(
        category: ExpenseCategory,
        amountRaw: String,
        description: String,
        paymentMethod: PaymentMethod,
    ): String? {
        val amount = Formatters.parseRupiahDigits(amountRaw)
            ?: return "Masukkan nominal pengeluaran yang valid."
        if (amount <= 0L) return "Nominal harus lebih dari Rp 0."

        val entity = TransactionEntity(
            type = TransactionType.EXPENSE,
            amountRupiah = amount,
            paymentMethod = paymentMethod,
            serviceId = null,
            serviceNameSnapshot = description.trim().ifEmpty { category.label },
            expenseCategory = category,
            note = description.trim(),
            createdAtEpochMs = System.currentTimeMillis(),
        )
        viewModelScope.launch {
            transactionDao.insert(entity)
            onDataChanged()
            _ui.update {
                it.copy(
                    feedbackMessage = "Pengeluaran ${Formatters.rupiah(amount)} tersimpan.",
                    isError = false,
                )
            }
        }
        return null
    }
}
