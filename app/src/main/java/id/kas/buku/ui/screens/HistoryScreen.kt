package id.kas.buku.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kas.buku.data.PaymentMethod
import id.kas.buku.data.ShopProfile
import id.kas.buku.data.TransactionEntity
import id.kas.buku.data.TransactionType
import id.kas.buku.ui.components.EmptyLedgerState
import id.kas.buku.ui.components.ReceiptDialog
import id.kas.buku.ui.components.SegmentedTabs
import id.kas.buku.ui.icons.AppIcons
import id.kas.buku.ui.theme.ledgerColors
import id.kas.buku.ui.theme.tabular
import id.kas.buku.ui.viewmodels.HistoryViewModel
import id.kas.buku.util.Formatters
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    shopProfile: ShopProfile,
    modifier: Modifier = Modifier,
) {
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val items by viewModel.transactions.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshTodayIfNeeded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var selectedTxId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingTxId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletingTxId by rememberSaveable { mutableStateOf<Long?>(null) }
    var receiptTxId by rememberSaveable { mutableStateOf<Long?>(null) }

    val selectedTx = remember(items, selectedTxId) { selectedTxId?.let { id -> items.firstOrNull { it.id == id } } }
    val editingTx = remember(items, editingTxId) { editingTxId?.let { id -> items.firstOrNull { it.id == id } } }
    val deletingTx = remember(items, deletingTxId) { deletingTxId?.let { id -> items.firstOrNull { it.id == id } } }
    val receiptTx = remember(items, receiptTxId) { receiptTxId?.let { id -> items.firstOrNull { it.id == id } } }

    val dayIncome = remember(items) {
        items.filter { it.type == TransactionType.INCOME }.sumOf { it.amountRupiah }
    }
    val dayExpense = remember(items) {
        items.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountRupiah }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                text = "Riwayat",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        if (errorMessage != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.ledgerColors.expenseContainer,
                    border = BorderStroke(1.dp, MaterialTheme.ledgerColors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.ledgerColors.expense,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = viewModel::clearError) { Text("OK") }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.ledgerColors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        onClick = { viewModel.shiftDate(-1) },
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Text("Kemarin")
                    }
                    val formattedDate = Formatters.formatFullDate(filter.date)
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) { showDatePicker = true }
                            .semantics { contentDescription = "Pilih tanggal: $formattedDate" }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                    TextButton(
                        onClick = { viewModel.shiftDate(1) },
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Text("Besok")
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = filter.query,
                onValueChange = viewModel::setQuery,
                placeholder = {
                    Text(
                        text = "Cari kode, item, pelanggan",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                trailingIcon = {
                    if (filter.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(AppIcons.Close, contentDescription = "Hapus pencarian", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item {
            SegmentedTabs(
                items = listOf<TransactionType?>(null, TransactionType.INCOME, TransactionType.EXPENSE),
                selected = filter.type,
                label = {
                    when (it) {
                        null -> "Semua"
                        TransactionType.INCOME -> "Masuk"
                        TransactionType.EXPENSE -> "Keluar"
                    }
                },
                onSelect = viewModel::setType,
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterTag("Semua bayar", filter.method == null) { viewModel.setMethod(null) }
                }
                items(PaymentMethod.entries) { method ->
                    FilterTag(method.label, filter.method == method) { viewModel.setMethod(method) }
                }
            }
        }

        if (items.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${items.size} transaksi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.ledgerColors.mutedText,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (dayIncome > 0L) {
                            Text(
                                text = "+${Formatters.rupiah(dayIncome)}",
                                style = MaterialTheme.typography.bodySmall.tabular().copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.ledgerColors.income,
                            )
                        }
                        if (dayExpense > 0L) {
                            Text(
                                text = "-${Formatters.rupiah(dayExpense)}",
                                style = MaterialTheme.typography.bodySmall.tabular().copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.ledgerColors.expense,
                            )
                        }
                    }
                }
            }
        }

        if (items.isEmpty()) {
            item {
                EmptyLedgerState(
                    icon = AppIcons.History,
                    title = "Belum ada transaksi",
                    description = "Transaksi pada ${Formatters.formatFullDate(filter.date)} akan muncul di sini.",
                )
            }
        } else {
            items(
                items = items,
                key = { it.id },
                contentType = { "txRow" },
            ) { tx ->
                TransactionRow(
                    tx = tx,
                    onClick = { selectedTxId = tx.id },
                )
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = filter.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            viewModel.setDate(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        showDatePicker = false
                    },
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            },
        ) {
            DatePicker(state = state)
        }
    }

    val activeTx = selectedTx
    if (activeTx != null) {
        AlertDialog(
            onDismissRequest = { selectedTxId = null },
            title = { Text(activeTx.serviceNameSnapshot) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = Formatters.signedRupiah(activeTx.type, activeTx.amountRupiah),
                        style = MaterialTheme.typography.titleLarge.tabular(),
                        color = if (activeTx.type == TransactionType.INCOME) {
                            MaterialTheme.ledgerColors.income
                        } else {
                            MaterialTheme.ledgerColors.expense
                        },
                    )
                    Text(
                        text = "${activeTx.type.label} · ${activeTx.paymentMethod.label} · ${Formatters.formatDateTime(activeTx.createdAtEpochMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.ledgerColors.mutedText,
                    )
                    activeTx.expenseCategory?.let { Text("Kategori: ${it.label}", style = MaterialTheme.typography.bodyMedium) }
                    activeTx.plateNumber?.let { Text("Ref/Plat: $it", style = MaterialTheme.typography.bodyMedium) }
                    activeTx.customerName?.let { Text("Pelanggan: $it", style = MaterialTheme.typography.bodyMedium) }
                    activeTx.customerPhone?.let { Text("WA: $it", style = MaterialTheme.typography.bodyMedium) }
                    if (activeTx.note.isNotBlank()) Text("Catatan: ${activeTx.note}", style = MaterialTheme.typography.bodyMedium)

                    Spacer(Modifier.height(8.dp))
                    if (activeTx.type == TransactionType.INCOME) {
                        Button(
                            onClick = {
                                receiptTxId = activeTx.id
                                selectedTxId = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Icon(AppIcons.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Lihat / kirim / cetak nota")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            editingTxId = activeTx.id
                            selectedTxId = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Icon(AppIcons.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Edit transaksi")
                    }
                    OutlinedButton(
                        onClick = {
                            deletingTxId = activeTx.id
                            selectedTxId = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.ledgerColors.expense,
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.ledgerColors.expense.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Icon(AppIcons.Trash, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Hapus")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedTxId = null }) { Text("Tutup") }
            },
        )
    }

    val editTarget = editingTx
    if (editTarget != null) {
        EditTransactionDialog(
            tx = editTarget,
            onDismiss = { editingTxId = null },
            onSave = { amount, label, method, ref, note ->
                val error = viewModel.updateTransaction(editTarget, amount, label, method, ref, note)
                if (error == null) editingTxId = null
                error
            },
        )
    }

    val deleteTarget = deletingTx
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deletingTxId = null },
            title = { Text("Hapus transaksi?") },
            text = {
                Text(
                    "${deleteTarget.serviceNameSnapshot} (${Formatters.rupiah(deleteTarget.amountRupiah)}) akan dihapus permanen dari buku kas.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTransaction(deleteTarget.id)
                        deletingTxId = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.ledgerColors.expense,
                    ),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTxId = null }) { Text("Batal") }
            },
        )
    }

    val previewTx = receiptTx
    if (previewTx != null) {
        ReceiptDialog(
            transaction = previewTx,
            profile = shopProfile,
            onDismiss = { receiptTxId = null },
        )
    }
}

@Composable
private fun FilterTag(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.ledgerColors.hairline,
        ),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .selectable(selected = selected, role = Role.Button, onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.ledgerColors.mutedText,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun TransactionRow(
    tx: TransactionEntity,
    onClick: () -> Unit,
) {
    val isIncome = tx.type == TransactionType.INCOME
    val accent = if (isIncome) MaterialTheme.ledgerColors.income else MaterialTheme.ledgerColors.expense
    val container = if (isIncome) MaterialTheme.ledgerColors.incomeContainer else MaterialTheme.ledgerColors.expenseContainer

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.ledgerColors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isIncome) AppIcons.Income else AppIcons.Expense,
                    contentDescription = tx.type.label,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.serviceNameSnapshot,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                val meta = remember(tx.id, tx.createdAtEpochMs, tx.paymentMethod, tx.plateNumber, tx.expenseCategory) {
                    buildList {
                        add(Formatters.formatTime(tx.createdAtEpochMs))
                        add(tx.paymentMethod.label)
                        tx.expenseCategory?.let { add(it.label) }
                        tx.plateNumber?.let { add(it) }
                    }.joinToString(" · ")
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.ledgerColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val signedAmount = remember(tx.type, tx.amountRupiah) {
                Formatters.signedRupiah(tx.type, tx.amountRupiah)
            }
            Text(
                text = signedAmount,
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = accent,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun EditTransactionDialog(
    tx: TransactionEntity,
    onDismiss: () -> Unit,
    onSave: (String, String, PaymentMethod, String, String) -> String?,
) {
    var label by rememberSaveable(tx.id) { mutableStateOf(tx.serviceNameSnapshot) }
    var amount by rememberSaveable(tx.id) { mutableStateOf(tx.amountRupiah.toString()) }
    var methodName by rememberSaveable(tx.id) { mutableStateOf(tx.paymentMethod.name) }
    var reference by rememberSaveable(tx.id) { mutableStateOf(tx.plateNumber.orEmpty()) }
    var note by rememberSaveable(tx.id) { mutableStateOf(tx.note) }
    var error by rememberSaveable(tx.id) { mutableStateOf<String?>(null) }
    val method = PaymentMethod.entries.firstOrNull { it.name == methodName } ?: PaymentMethod.TUNAI

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit transaksi") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(120); error = null },
                    label = { Text("Item") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = Formatters.sanitizeRupiahInput(it); error = null },
                    label = { Text("Nominal (Rp)") },
                    prefix = { Text("Rp ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                SegmentedTabs(
                    items = PaymentMethod.entries,
                    selected = method,
                    label = { it.label },
                    onSelect = { methodName = it.name },
                )
                if (tx.type == TransactionType.INCOME) {
                    OutlinedTextField(
                        value = reference,
                        onValueChange = { reference = it.uppercase().take(60) },
                        label = { Text("Kode / plat / meja") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    label = { Text("Catatan") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.ledgerColors.expense,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { error = onSave(amount, label, method, reference, note) },
                shape = RoundedCornerShape(10.dp),
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
