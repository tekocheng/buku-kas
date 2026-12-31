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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kas.buku.data.ExpenseCategory
import id.kas.buku.data.PaymentMethod
import id.kas.buku.data.ServiceEntity
import id.kas.buku.data.ShopProfile
import id.kas.buku.ui.components.EmptyLedgerState
import id.kas.buku.ui.components.LedgerCard
import id.kas.buku.ui.components.ReceiptDialog
import id.kas.buku.ui.components.SectionLabel
import id.kas.buku.ui.components.SegmentedTabs
import id.kas.buku.ui.icons.AppIcons
import id.kas.buku.ui.theme.ledgerColors
import id.kas.buku.ui.theme.tabular
import id.kas.buku.ui.viewmodels.CashierViewModel
import id.kas.buku.util.Formatters
import kotlinx.coroutines.launch

@Composable
fun CashierScreen(
    viewModel: CashierViewModel,
    shopProfile: ShopProfile,
    modifier: Modifier = Modifier,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val services by viewModel.activeServices.collectAsStateWithLifecycle()
    val recentRefs by viewModel.recentReferences.collectAsStateWithLifecycle()
    val totals by viewModel.todayTotals.collectAsStateWithLifecycle()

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

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showExpenseDialog by rememberSaveable { mutableStateOf(false) }
    var expandCustomer by rememberSaveable { mutableStateOf(false) }
    val hasCustomerInfo = ui.customerName.isNotBlank() || ui.customerPhone.isNotBlank() || ui.note.isNotBlank()

    val categories = remember(services) {
        listOf<String?>(null) + services.map { it.category }.distinct()
    }
    LaunchedEffect(categories, ui.selectedCategory) {
        if (ui.selectedCategory != null && ui.selectedCategory !in categories) {
            viewModel.selectCategory(null)
        }
    }

    val filteredServices = remember(services, ui.selectedCategory) {
        if (ui.selectedCategory == null) services else services.filter { it.category == ui.selectedCategory }
    }
    val serviceRows = remember(filteredServices) { filteredServices.chunked(2) }
    val refSuggestions = remember(recentRefs, ui.referenceInput) {
        val q = ui.referenceInput.trim()
        if (q.isEmpty()) recentRefs.take(5) else recentRefs.filter { it.contains(q) && it != q }.take(5)
    }
    val quickAmount = Formatters.parseRupiahDigits(ui.customAmountText)
    val showQuickBar = quickAmount != null && quickAmount > 0L

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AppIcons.Ledger,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column {
                            Text(
                                text = shopProfile.shopName,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Kasir harian",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.ledgerColors.mutedText,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { showExpenseDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.ledgerColors.hairline),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.Minus,
                            contentDescription = null,
                            tint = MaterialTheme.ledgerColors.expense,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Biaya",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            item {
                LedgerCard {
                    Text(
                        text = "Laba bersih hari ini",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.ledgerColors.mutedText,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = Formatters.rupiah(totals.netProfitRupiah),
                        style = MaterialTheme.typography.headlineSmall.tabular(),
                        color = if (totals.netProfitRupiah < 0L) {
                            MaterialTheme.ledgerColors.expense
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.ledgerColors.hairline)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Masuk (${totals.incomeCount})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.ledgerColors.mutedText,
                            )
                            Text(
                                text = if (totals.incomeRupiah > 0L) "+${Formatters.rupiah(totals.incomeRupiah)}" else Formatters.rupiah(0L),
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = if (totals.incomeRupiah > 0L) {
                                    MaterialTheme.ledgerColors.income
                                } else {
                                    MaterialTheme.ledgerColors.mutedText
                                },
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (totals.expenseCount > 0) "Keluar (${totals.expenseCount})" else "Keluar",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.ledgerColors.mutedText,
                            )
                            Text(
                                text = Formatters.expenseDisplay(totals.expenseRupiah),
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = if (totals.expenseRupiah > 0L) {
                                    MaterialTheme.ledgerColors.expense
                                } else {
                                    MaterialTheme.ledgerColors.mutedText
                                },
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("Pilih preset")
                    if (categories.size <= 4) {
                        SegmentedTabs(
                            items = categories,
                            selected = ui.selectedCategory,
                            label = { it ?: "Semua" },
                            onSelect = viewModel::selectCategory,
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(categories, key = { it ?: "__all__" }, contentType = { "categoryChip" }) { cat ->
                                val selected = cat == ui.selectedCategory
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.ledgerColors.hairline,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 40.dp)
                                        .clickable { viewModel.selectCategory(cat) },
                                ) {
                                    Text(
                                        text = cat ?: "Semua",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.ledgerColors.mutedText,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (filteredServices.isEmpty()) {
                item {
                    EmptyLedgerState(
                        icon = AppIcons.Cashier,
                        title = "Belum ada preset",
                        description = "Tambah preset atau muat template usaha di tab Pengaturan, atau isi manual di bawah.",
                    )
                }
            } else {
                items(
                    items = serviceRows,
                    key = { it.first().id },
                    contentType = { "presetRow" },
                ) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { svc ->
                            ServicePresetTile(
                                service = svc,
                                selected = ui.selectedService?.id == svc.id,
                                onClick = { viewModel.selectService(svc) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            item {
                LedgerCard {
                    SectionLabel("Detail transaksi")
                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = ui.customLabel,
                        onValueChange = viewModel::updateLabel,
                        enabled = !ui.isSaving,
                        label = { Text("Item / layanan") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = ui.customAmountText,
                        onValueChange = viewModel::updateAmount,
                        enabled = !ui.isSaving,
                        label = { Text("Nominal (Rp)") },
                        prefix = { Text("Rp ") },
                        supportingText = {
                            val parsed = Formatters.parseRupiahDigits(ui.customAmountText)
                            if (parsed != null && parsed > 0L) {
                                Text(Formatters.rupiah(parsed))
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.titleMedium.tabular(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Metode bayar",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.ledgerColors.mutedText,
                    )
                    Spacer(Modifier.height(6.dp))
                    SegmentedTabs(
                        items = PaymentMethod.entries,
                        selected = ui.paymentMethod,
                        label = { it.label },
                        onSelect = viewModel::selectPayment,
                    )

                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = ui.referenceInput,
                        onValueChange = viewModel::updateReference,
                        enabled = !ui.isSaving,
                        label = { Text("Kode / plat / meja (opsional)") },
                        placeholder = { Text("B 1234 ABC / Nota 12") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (refSuggestions.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(refSuggestions, key = { it }, contentType = { "refChip" }) { ref ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.ledgerColors.hairline),
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clickable(enabled = !ui.isSaving) { viewModel.updateReference(ref) },
                                ) {
                                    Text(
                                        text = ref,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { expandCustomer = !expandCustomer }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = when {
                                expandCustomer -> "Sembunyikan info pelanggan"
                                hasCustomerInfo -> "Info pelanggan & catatan (terisi)"
                                else -> "Tambah info pelanggan & catatan"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(
                            imageVector = if (expandCustomer) AppIcons.Minus else AppIcons.Plus,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    if (expandCustomer) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = ui.customerName,
                                onValueChange = viewModel::updateCustomerName,
                                enabled = !ui.isSaving,
                                label = { Text("Nama pelanggan") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = ui.customerPhone,
                                onValueChange = viewModel::updateCustomerPhone,
                                enabled = !ui.isSaving,
                                label = { Text("No. WhatsApp") },
                                placeholder = { Text("081234567890") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = ui.note,
                                onValueChange = viewModel::updateNote,
                                enabled = !ui.isSaving,
                                label = { Text("Catatan") },
                                maxLines = 2,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (ui.feedbackMessage != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = ui.feedbackMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ui.isError) MaterialTheme.ledgerColors.expense else MaterialTheme.ledgerColors.income,
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = viewModel::saveIncome,
                        enabled = !ui.isSaving,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                    ) {
                        Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (ui.isSaving) "Menyimpan..." else "Simpan pemasukan",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        }

        if (showQuickBar) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    HorizontalDivider(color = MaterialTheme.ledgerColors.hairline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    scope.launch {
                                        val last = listState.layoutInfo.totalItemsCount - 1
                                        if (last >= 0) listState.animateScrollToItem(last)
                                    }
                                }
                                .padding(vertical = 2.dp),
                        ) {
                            Text(
                                text = ui.customLabel.ifBlank { ui.selectedService?.name ?: "Transaksi" },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${Formatters.rupiah(quickAmount ?: 0L)} · ${ui.paymentMethod.label} · Ubah",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.ledgerColors.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(
                            onClick = viewModel::clearSelection,
                            enabled = !ui.isSaving,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text("Batal")
                        }
                        Button(
                            onClick = viewModel::saveIncome,
                            enabled = !ui.isSaving,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Text(if (ui.isSaving) "..." else "Simpan")
                        }
                    }
                }
            }
        }
    }

    val receipt = ui.lastSavedReceipt
    if (receipt != null) {
        ReceiptDialog(
            transaction = receipt,
            profile = shopProfile,
            onDismiss = viewModel::dismissReceipt,
        )
    }

    if (showExpenseDialog) {
        ExpenseDialog(
            onDismiss = { showExpenseDialog = false },
            onSave = { category, amount, desc, method ->
                val error = viewModel.saveExpense(category, amount, desc, method)
                if (error == null) showExpenseDialog = false
                error
            },
        )
    }
}

@Composable
private fun ServicePresetTile(
    service: ServiceEntity,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .heightIn(min = 66.dp)
            .clip(RoundedCornerShape(12.dp))
            .selectable(selected = selected, role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.ledgerColors.hairline,
        ),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = service.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            val priceText = remember(service.priceRupiah) { Formatters.rupiah(service.priceRupiah) }
            Text(
                text = priceText,
                style = MaterialTheme.typography.bodyMedium.tabular().copy(fontWeight = FontWeight.Medium),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.ledgerColors.mutedText,
            )
        }
    }
}

@Composable
private fun ExpenseDialog(
    onDismiss: () -> Unit,
    onSave: (ExpenseCategory, String, String, PaymentMethod) -> String?,
) {
    var categoryName by rememberSaveable { mutableStateOf(ExpenseCategory.BAHAN_OPERASIONAL.name) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf("") }
    var methodName by rememberSaveable { mutableStateOf(PaymentMethod.TUNAI.name) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val category = ExpenseCategory.entries.firstOrNull { it.name == categoryName } ?: ExpenseCategory.BAHAN_OPERASIONAL
    val method = PaymentMethod.entries.firstOrNull { it.name == methodName } ?: PaymentMethod.TUNAI

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat pengeluaran") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ExpenseCategory.entries) { item ->
                        val active = item == category
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.ledgerColors.hairline,
                            ),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .selectable(selected = active, role = Role.Button, onClick = { categoryName = item.name }),
                        ) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = Formatters.sanitizeRupiahInput(it)
                        error = null
                    },
                    label = { Text("Nominal (Rp)") },
                    prefix = { Text("Rp ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it.take(120) },
                    label = { Text("Keterangan (opsional)") },
                    placeholder = { Text(category.label) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                SegmentedTabs(
                    items = PaymentMethod.entries,
                    selected = method,
                    label = { it.label },
                    onSelect = { methodName = it.name },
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
                onClick = { error = onSave(category, amountText, desc, method) },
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
