package id.kas.buku.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.kas.buku.data.BusinessTemplate
import id.kas.buku.data.BusinessTemplates
import id.kas.buku.ui.components.LedgerCard
import id.kas.buku.ui.components.SegmentedTabs
import id.kas.buku.ui.icons.AppIcons
import id.kas.buku.ui.theme.ledgerColors

private const val TOTAL_STEPS = 3

@Composable
fun SetupWizardScreen(
    initialShopName: String = "",
    initialAddress: String = "",
    initialPhone: String = "",
    initialPaperWidthMm: Int = 58,
    isReopening: Boolean = false,
    onFinish: (
        shopName: String,
        address: String,
        phone: String,
        template: BusinessTemplate?,
        paperWidthMm: Int,
        replacePresets: Boolean,
    ) -> Unit,
    onSkip: () -> Unit,
    isSaving: Boolean = false,
    errorMessage: String? = null,
    modifier: Modifier = Modifier,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var shopName by rememberSaveable { mutableStateOf(if (initialShopName == "Buku Kas") "" else initialShopName) }
    var address by rememberSaveable { mutableStateOf(initialAddress) }
    var phone by rememberSaveable { mutableStateOf(initialPhone) }
    var selectedTemplateId by rememberSaveable(isReopening) {
        mutableStateOf<String?>(if (isReopening) null else BusinessTemplates.DEFAULT_UMUM.id)
    }
    var templateQuery by rememberSaveable { mutableStateOf("") }
    var paperWidthMm by rememberSaveable { mutableIntStateOf(if (initialPaperWidthMm >= 80) 80 else 58) }
    var confirmReplacePresets by rememberSaveable { mutableStateOf(false) }

    val selectedTemplate = remember(selectedTemplateId) {
        selectedTemplateId?.let { id -> BusinessTemplates.ALL.firstOrNull { it.id == id } }
    }
    val willReplacePresets = selectedTemplate != null &&
        (isReopening || selectedTemplate.id != BusinessTemplates.DEFAULT_UMUM.id)
    val filteredTemplates = remember(templateQuery) { BusinessTemplates.filter(templateQuery) }

    fun submitWizard() {
        onFinish(
            shopName.trim().ifEmpty { "Buku Kas" },
            address.trim(),
            phone.trim(),
            selectedTemplate,
            paperWidthMm,
            willReplacePresets,
        )
    }

    BackHandler(enabled = step > 0 && !isSaving) {
        step -= 1
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                HorizontalDivider(color = MaterialTheme.ledgerColors.hairline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (step > 0) {
                        OutlinedButton(
                            onClick = { step -= 1 },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Kembali")
                        }
                    }
                    Button(
                        onClick = {
                            if (step < TOTAL_STEPS - 1) {
                                step += 1
                            } else if (isReopening && willReplacePresets) {
                                confirmReplacePresets = true
                            } else {
                                submitWizard()
                            }
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = when {
                                isSaving -> "Menyimpan..."
                                step < TOTAL_STEPS - 1 -> "Lanjut"
                                else -> "Simpan & mulai kasir"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Langkah ${step + 1} dari $TOTAL_STEPS",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.ledgerColors.mutedText,
                )
                TextButton(
                    onClick = onSkip,
                    enabled = !isSaving,
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text("Lewati")
                }
            }
            LinearProgressIndicator(
                progress = { (step + 1).toFloat() / TOTAL_STEPS.toFloat() },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
            )

            if (errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.ledgerColors.expenseContainer,
                    border = BorderStroke(1.dp, MaterialTheme.ledgerColors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.ledgerColors.expense,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            when (step) {
                0 -> Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = AppIcons.Ledger,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Text(
                        text = "Siapkan Buku Kas",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Isi identitas usaha untuk ditampilkan di kepala nota. Semua kolom bisa diubah nanti di Pengaturan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.ledgerColors.mutedText,
                    )
                    LedgerCard {
                        OutlinedTextField(
                            value = shopName,
                            onValueChange = { shopName = it.take(80) },
                            label = { Text("Nama usaha") },
                            placeholder = { Text("Contoh: Warung Maju") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it.take(200) },
                            label = { Text("Alamat (opsional)") },
                            placeholder = { Text("Contoh: Jl. Merdeka No. 10") },
                            maxLines = 2,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it.take(30) },
                            label = { Text("No. telepon / WA (opsional)") },
                            placeholder = { Text("081234567890") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                1 -> Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Pilih template preset",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Pilih jenis usaha agar item kasir langsung siap dipakai. Preset bisa ditambah atau dihapus kapan saja.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.ledgerColors.mutedText,
                    )
                    OutlinedTextField(
                        value = templateQuery,
                        onValueChange = { templateQuery = it.take(60) },
                        placeholder = { Text("Cari ATK, warteg, laundry, ...") },
                        leadingIcon = { Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isReopening && templateQuery.isBlank()) {
                            item(key = "__keep_existing__") {
                                val isSelected = selectedTemplateId == null
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.ledgerColors.hairline,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .selectable(
                                            selected = isSelected,
                                            role = Role.RadioButton,
                                            onClick = { selectedTemplateId = null },
                                        ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Pertahankan preset saat ini",
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                ),
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = "Tidak menghapus atau mengganti daftar preset yang sudah ada.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.ledgerColors.mutedText,
                                            )
                                        }
                                        if (isSelected) {
                                            Spacer(Modifier.width(8.dp))
                                            Icon(
                                                imageVector = AppIcons.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (filteredTemplates.isEmpty()) {
                            item {
                                Text(
                                    text = "Template tidak ditemukan. Kosongkan pencarian atau lanjut tanpa mengganti preset.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.ledgerColors.mutedText,
                                    modifier = Modifier.padding(vertical = 12.dp),
                                )
                            }
                        } else {
                            items(
                                items = filteredTemplates,
                                key = { it.id },
                                contentType = { "wizardTemplate" },
                            ) { tpl ->
                                val isSelected = tpl.id == selectedTemplateId
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.ledgerColors.hairline,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .selectable(
                                            selected = isSelected,
                                            role = Role.RadioButton,
                                            onClick = { selectedTemplateId = tpl.id },
                                        ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tpl.label,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                ),
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${tpl.items.size} item: ${tpl.items.take(3).joinToString(", ") { it.name }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.ledgerColors.mutedText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (isSelected) {
                                            Spacer(Modifier.width(8.dp))
                                            Icon(
                                                imageVector = AppIcons.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Kertas nota & ringkasan",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Atur ukuran kertas printer thermal jika Anda menggunakannya. Koneksi Bluetooth dan sync Google Drive tersedia di tab Pengaturan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.ledgerColors.mutedText,
                    )
                    LedgerCard {
                        Text(
                            text = "Lebar kertas printer thermal",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.ledgerColors.mutedText,
                        )
                        Spacer(Modifier.height(8.dp))
                        SegmentedTabs(
                            items = listOf(58, 80),
                            selected = paperWidthMm,
                            label = { "${it}mm" },
                            onSelect = { paperWidthMm = it },
                        )
                    }
                    LedgerCard {
                        SummaryRow("Nama usaha", shopName.trim().ifEmpty { "Buku Kas" })
                        HorizontalDivider(color = MaterialTheme.ledgerColors.hairline, modifier = Modifier.padding(vertical = 8.dp))
                        SummaryRow(
                            "Template preset",
                            selectedTemplate?.let { "${it.label} (${it.items.size} item)" }
                                ?: if (isReopening) "Pertahankan preset saat ini" else "Umum / Jasa",
                        )
                        HorizontalDivider(color = MaterialTheme.ledgerColors.hairline, modifier = Modifier.padding(vertical = 8.dp))
                        SummaryRow("Lebar nota", "${paperWidthMm}mm")
                    }
                    Text(
                        text = "Sudah punya file backup JSON? Lewati panduan ini lalu pilih Restore lokal di tab Pengaturan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.ledgerColors.mutedText,
                    )
                }
            }
        }
    }

    if (confirmReplacePresets && selectedTemplate != null) {
        AlertDialog(
            onDismissRequest = { confirmReplacePresets = false },
            title = { Text("Ganti seluruh preset?") },
            text = {
                Text(
                    "Semua preset saat ini akan dihapus dan diganti dengan template ${selectedTemplate.label} (${selectedTemplate.items.size} item). Riwayat transaksi lama tetap aman.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmReplacePresets = false
                        submitWizard()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.ledgerColors.expense),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Ya, ganti")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReplacePresets = false }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.ledgerColors.mutedText,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
