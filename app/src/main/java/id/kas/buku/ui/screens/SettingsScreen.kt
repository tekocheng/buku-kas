package id.kas.buku.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kas.buku.BukuKasApp
import id.kas.buku.cloud.DriveAuth
import id.kas.buku.cloud.DriveFileEntry
import id.kas.buku.cloud.DriveTokenResult
import id.kas.buku.data.BusinessTemplates
import id.kas.buku.data.ExportFormat
import id.kas.buku.data.RestoreMode
import id.kas.buku.data.ServiceEntity
import id.kas.buku.data.ShopProfile
import id.kas.buku.ui.components.LedgerCard
import id.kas.buku.ui.components.SectionLabel
import id.kas.buku.ui.components.SegmentedTabs
import id.kas.buku.ui.icons.AppIcons
import id.kas.buku.ui.theme.ledgerColors
import id.kas.buku.ui.theme.tabular
import id.kas.buku.ui.viewmodels.SettingsViewModel
import id.kas.buku.updater.AppUpdater
import id.kas.buku.updater.InstallResult
import id.kas.buku.util.BluetoothThermalPrinter
import id.kas.buku.util.Formatters
import id.kas.buku.util.PairedPrinter
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val services by viewModel.allServices.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val pendingInstallApk by viewModel.pendingInstallApk.collectAsStateWithLifecycle()
    val pendingBackup by viewModel.pendingBackup.collectAsStateWithLifecycle()
    val driveBackups by viewModel.driveBackups.collectAsStateWithLifecycle()
    val pendingShareIntent by viewModel.pendingShareIntent.collectAsStateWithLifecycle()

    LaunchedEffect(pendingInstallApk) {
        val apkFile = pendingInstallApk ?: return@LaunchedEffect
        viewModel.consumePendingInstallApk()
        when (val result = AppUpdater.installApk(context, apkFile)) {
            InstallResult.Launched ->
                viewModel.showUpdateMessage("Pemasang APK dibuka. Ikuti konfirmasi Android.")
            is InstallResult.NeedsInstallPermission -> {
                try {
                    context.startActivity(result.settingsIntent)
                    viewModel.showUpdateMessage("Izinkan instalasi dari Buku Kas, lalu ketuk Pasang APK lagi.")
                } catch (_: ActivityNotFoundException) {
                    viewModel.showUpdateMessage("Buka Setelan Android untuk mengizinkan instalasi APK.", isError = true)
                }
            }
            is InstallResult.Failed -> viewModel.showUpdateMessage(result.message, isError = true)
        }
    }

    LaunchedEffect(pendingShareIntent) {
        val intent = pendingShareIntent ?: return@LaunchedEffect
        viewModel.consumeShareIntent()
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            viewModel.showMessage("Tidak ada aplikasi tujuan untuk menerima file backup.", isError = true)
        }
    }

    var name by rememberSaveable { mutableStateOf(profile.shopName) }
    var address by rememberSaveable { mutableStateOf(profile.address) }
    var phone by rememberSaveable { mutableStateOf(profile.phone) }
    var footer by rememberSaveable { mutableStateOf(profile.receiptFooter) }

    LaunchedEffect(profile.shopName, profile.address, profile.phone, profile.receiptFooter) {
        name = profile.shopName
        address = profile.address
        phone = profile.phone
        footer = profile.receiptFooter
    }

    var editingServiceId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletingServiceId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showAddService by rememberSaveable { mutableStateOf(false) }
    var showTemplatePicker by rememberSaveable { mutableStateOf(false) }
    var pendingTemplateId by rememberSaveable { mutableStateOf<String?>(null) }

    val editingService = remember(services, editingServiceId) { editingServiceId?.let { id -> services.firstOrNull { it.id == id } } }
    val deletingService = remember(services, deletingServiceId) { deletingServiceId?.let { id -> services.firstOrNull { it.id == id } } }
    val pendingTemplate = remember(pendingTemplateId) { pendingTemplateId?.let { id -> BusinessTemplates.ALL.firstOrNull { it.id == id } } }

    var showPrinterPicker by rememberSaveable { mutableStateOf(false) }
    var pairedPrinters by remember { mutableStateOf<List<PairedPrinter>>(emptyList()) }
    var testingPrint by remember { mutableStateOf(false) }
    var pendingBtActionKey by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDriveActionKey by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDriveEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDriveEntryName by rememberSaveable { mutableStateOf<String?>(null) }

    fun dispatchDriveAction(key: String, token: String) {
        when (key) {
            "sync" -> viewModel.syncNowToDrive(token)
            "list" -> viewModel.loadDriveBackups(token)
            "download" -> {
                val id = pendingDriveEntryId
                val entryName = pendingDriveEntryName
                if (!id.isNullOrBlank() && !entryName.isNullOrBlank()) {
                    viewModel.downloadDriveBackupForRestore(token, DriveFileEntry(id = id, name = entryName))
                }
                pendingDriveEntryId = null
                pendingDriveEntryName = null
            }
        }
    }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val actionKey = pendingDriveActionKey
        pendingDriveActionKey = null
        if (result.resultCode == Activity.RESULT_OK && actionKey != null) {
            DriveAuth.extractTokenFromIntent(context, result.data)
                .onSuccess { token -> dispatchDriveAction(actionKey, token) }
                .onFailure { err ->
                    pendingDriveEntryId = null
                    pendingDriveEntryName = null
                    viewModel.showMessage(err.message ?: "Gagal mengambil token Google Drive.", isError = true)
                }
        } else {
            pendingDriveEntryId = null
            pendingDriveEntryName = null
            if (result.resultCode != Activity.RESULT_OK) {
                viewModel.showMessage("Izin Google Drive dibatalkan.", isError = true)
            }
        }
    }

    fun requestDriveAction(key: String, entry: DriveFileEntry? = null) {
        if (entry != null) {
            pendingDriveEntryId = entry.id
            pendingDriveEntryName = entry.name
        }
        scope.launch {
            when (val res = DriveAuth.requestToken(context)) {
                is DriveTokenResult.Token -> dispatchDriveAction(key, res.accessToken)
                is DriveTokenResult.NeedsConsent -> {
                    pendingDriveActionKey = key
                    driveConsentLauncher.launch(IntentSenderRequest.Builder(res.pendingIntent).build())
                }
                is DriveTokenResult.RetryableFailure -> {
                    pendingDriveEntryId = null
                    pendingDriveEntryName = null
                    viewModel.showMessage(res.message, isError = true)
                }
                is DriveTokenResult.Failure -> {
                    pendingDriveEntryId = null
                    pendingDriveEntryName = null
                    viewModel.showMessage(res.message, isError = true)
                }
            }
        }
    }

    var confirmReplacePreview by remember { mutableStateOf<id.kas.buku.data.BackupPreview?>(null) }

    val versionLabel = remember(context) {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "v${info.versionName}"
        }.getOrDefault("v1.0.0")
    }

    fun dispatchBtAction(key: String) {
        when (key) {
            "pick" -> {
                BluetoothThermalPrinter.listPairedDevices(context)
                    .onSuccess { list ->
                        pairedPrinters = list
                        showPrinterPicker = true
                    }
                    .onFailure { err ->
                        viewModel.showMessage(err.message ?: "Gagal membaca perangkat Bluetooth.", isError = true)
                    }
            }
            "test" -> {
                testingPrint = true
                val app = context.applicationContext as? BukuKasApp
                val sample = buildTestReceipt(profile)
                scope.launch {
                    val result = if (app != null) {
                        app.printReceipt(profile.printerAddress, sample, profile.autoCutPaper)
                    } else {
                        BluetoothThermalPrinter.printText(context, profile.printerAddress, sample, profile.autoCutPaper)
                    }
                    result
                        .onSuccess { viewModel.showMessage("Tes cetak terkirim.") }
                        .onFailure { err ->
                            viewModel.showMessage(err.message ?: "Tes cetak gagal.", isError = true)
                        }
                    testingPrint = false
                }
            }
        }
    }

    val btPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val actionKey = pendingBtActionKey
        pendingBtActionKey = null
        if (granted && actionKey != null) {
            dispatchBtAction(actionKey)
        } else if (!granted) {
            viewModel.showMessage("Izin Bluetooth diperlukan untuk mengakses printer.", isError = true)
        }
    }

    fun requestBtAction(key: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !BluetoothThermalPrinter.hasPermission(context)) {
            pendingBtActionKey = key
            btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            dispatchBtAction(key)
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) viewModel.exportJson(uri) }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri -> if (uri != null) viewModel.exportCsv(uri) }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.inspectBackup(uri) }

    val existingCategories = remember(services) {
        (services.map { it.category } + listOf("Jasa", "Produk", "Paket")).distinct().take(8)
    }
    val backupOverdue = profile.isBackupOverdue()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Pengaturan",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        if (status.busy || status.message != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (status.isError) MaterialTheme.ledgerColors.expenseContainer else MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.ledgerColors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (status.busy) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("Memproses...", style = MaterialTheme.typography.bodyMedium)
                            } else {
                                Text(
                                    text = status.message.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (status.isError) {
                                        MaterialTheme.ledgerColors.expense
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    },
                                )
                            }
                        }
                        if (!status.busy) {
                            TextButton(onClick = viewModel::clearMessage) { Text("OK") }
                        }
                    }
                }
            }
        }

        item {
            LedgerCard {
                SectionLabel("Profil usaha & nota")
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Nama usaha") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(200) },
                    label = { Text("Alamat") },
                    maxLines = 2,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(30) },
                    label = { Text("No. telepon / WA usaha") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = footer,
                    onValueChange = { footer = it.take(200) },
                    label = { Text("Catatan kaki nota") },
                    maxLines = 2,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.saveShopProfile(name, address, phone, footer) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Simpan profil")
                }
            }
        }

        item {
            SectionLabel(
                text = "Daftar preset (${services.count { it.active }}/${services.size} aktif)",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { showTemplatePicker = true },
                            modifier = Modifier.heightIn(min = 40.dp),
                        ) {
                            Text("Template")
                        }
                        TextButton(
                            onClick = { showAddService = true },
                            modifier = Modifier.heightIn(min = 40.dp),
                        ) {
                            Icon(AppIcons.Plus, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tambah")
                        }
                    }
                },
            )
        }

        if (services.isEmpty()) {
            item {
                LedgerCard {
                    Text(
                        text = "Belum ada preset. Ketuk Tambah atau pilih Template usaha.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.ledgerColors.mutedText,
                    )
                }
            }
        } else {
            items(
                items = services,
                key = { it.id },
                contentType = { "serviceRow" },
            ) { svc ->
                val priceLabel = remember(svc.category, svc.priceRupiah) {
                    "${svc.category} · ${Formatters.rupiah(svc.priceRupiah)}"
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.ledgerColors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingServiceId = svc.id },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = svc.name,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = if (svc.active) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.ledgerColors.mutedText
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = priceLabel,
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.ledgerColors.mutedText,
                            )
                        }
                        Switch(
                            checked = svc.active,
                            onCheckedChange = { viewModel.toggleServiceActive(svc) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.ledgerColors.mutedText,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                                uncheckedBorderColor = MaterialTheme.ledgerColors.hairline,
                            ),
                        )
                    }
                }
            }
        }

        item {
            LedgerCard {
                SectionLabel("Printer thermal Bluetooth")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (profile.printerAddress.isBlank()) {
                        "Belum ada printer dipilih."
                    } else {
                        "${profile.printerName} (${profile.printerAddress})"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Lebar kertas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.ledgerColors.mutedText,
                )
                Spacer(Modifier.height(6.dp))
                SegmentedTabs(
                    items = listOf(58, 80),
                    selected = profile.paperWidthMm,
                    label = { "${it}mm" },
                    onSelect = viewModel::setPaperWidth,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Potong kertas otomatis",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Aktifkan hanya untuk printer auto-cutter",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.ledgerColors.mutedText,
                        )
                    }
                    Switch(
                        checked = profile.autoCutPaper,
                        onCheckedChange = viewModel::setAutoCutPaper,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            uncheckedThumbColor = MaterialTheme.ledgerColors.mutedText,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                            uncheckedBorderColor = MaterialTheme.ledgerColors.hairline,
                        ),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { requestBtAction("pick") },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Icon(AppIcons.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pilih")
                    }
                    OutlinedButton(
                        onClick = { requestBtAction("test") },
                        enabled = profile.printerAddress.isNotBlank() && !testingPrint,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Icon(AppIcons.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (testingPrint) "Mencetak..." else "Tes cetak")
                    }
                }
                if (profile.printerAddress.isNotBlank()) {
                    TextButton(
                        onClick = viewModel::clearPrinter,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Lepas printer")
                    }
                }
            }
        }

        item {
            LedgerCard {
                SectionLabel("Backup & Cloud")
                Spacer(Modifier.height(6.dp))
                val syncStatusText = when {
                    profile.lastCloudSyncEpochMs > 0L ->
                        "Sync Drive terakhir: ${Formatters.formatDateTime(profile.lastCloudSyncEpochMs)}"
                    profile.lastBackupEpochMs > 0L ->
                        "Backup lokal terakhir: ${Formatters.formatDateTime(profile.lastBackupEpochMs)}"
                    else -> "Belum ada backup otomatis atau lokal yang tercatat."
                }
                Text(
                    text = syncStatusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (backupOverdue) MaterialTheme.ledgerColors.expense else MaterialTheme.ledgerColors.income,
                )
                if (profile.lastCloudError.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = profile.lastCloudError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.ledgerColors.expense,
                    )
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.ledgerColors.hairline)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sync otomatis Google Drive",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Simpan 7 snapshot harian terbaru di appDataFolder",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.ledgerColors.mutedText,
                        )
                    }
                    Switch(
                        checked = profile.driveSyncEnabled,
                        enabled = !status.busy,
                        onCheckedChange = { enable ->
                            if (enable) {
                                requestDriveAction("sync")
                            } else {
                                viewModel.disableDriveSync()
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            uncheckedThumbColor = MaterialTheme.ledgerColors.mutedText,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                            uncheckedBorderColor = MaterialTheme.ledgerColors.hairline,
                        ),
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { requestDriveAction("sync") },
                        enabled = !status.busy,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Icon(AppIcons.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sync sekarang")
                    }
                    OutlinedButton(
                        onClick = { requestDriveAction("list") },
                        enabled = !status.busy,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text("Restore Drive")
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.ledgerColors.hairline)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { exportJsonLauncher.launch("buku-kas-${LocalDate.now()}.json") },
                        enabled = !status.busy,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("JSON lokal")
                    }
                    OutlinedButton(
                        onClick = { exportCsvLauncher.launch("laporan-kas-${LocalDate.now()}.csv") },
                        enabled = !status.busy,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("CSV lokal")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { viewModel.shareBackupToCloud(ExportFormat.CSV) },
                        enabled = !status.busy,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text("Bagikan CSV")
                    }
                    OutlinedButton(
                        onClick = { viewModel.shareBackupToCloud(ExportFormat.JSON) },
                        enabled = !status.busy,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text("Bagikan JSON")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                    enabled = !status.busy,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Icon(AppIcons.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore lokal")
                }
            }
        }

        item {
            LedgerCard {
                SectionLabel("Pembaruan aplikasi")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Versi terpasang: $versionLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.ledgerColors.mutedText,
                )
                val info = updateState.info
                if (info != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Tersedia versi ${info.versionName}" +
                            if (info.apkSizeBytes > 0L) " · ${Formatters.formatBytes(info.apkSizeBytes.toString())}" else "",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (info.notes.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = info.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.ledgerColors.mutedText,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (updateState.downloading) {
                    Spacer(Modifier.height(10.dp))
                    val total = updateState.totalBytes
                    if (total > 0L) {
                        val progress = (updateState.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${Formatters.formatBytes(updateState.downloadedBytes.toString())} / ${Formatters.formatBytes(total.toString())}",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.ledgerColors.mutedText,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                    }
                }
                if (updateState.message != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = updateState.message.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (updateState.isError) MaterialTheme.ledgerColors.expense else MaterialTheme.ledgerColors.income,
                    )
                }
                Spacer(Modifier.height(12.dp))
                val canAutoInstall = info != null && info.apkDownloadUrl != null && info.expectedSha256 != null
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (updateState.downloadedApk != null || canAutoInstall) {
                        Button(
                            onClick = viewModel::downloadOrInstallUpdate,
                            enabled = !updateState.downloading && !updateState.checking,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Text(
                                when {
                                    updateState.downloading -> "Mengunduh..."
                                    updateState.downloadedApk != null -> "Pasang APK"
                                    else -> "Unduh & pasang"
                                },
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = viewModel::checkForUpdate,
                            enabled = !updateState.checking && !updateState.downloading,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Text(if (updateState.checking) "Memeriksa..." else "Cek pembaruan")
                        }
                    }
                    if (info != null) {
                        OutlinedButton(
                            onClick = {
                                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl))
                                try {
                                    context.startActivity(browserIntent)
                                } catch (_: ActivityNotFoundException) {
                                    viewModel.showUpdateMessage("Tidak ada browser untuk membuka halaman rilis.", isError = true)
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Text("Halaman rilis")
                        }
                    }
                }
                if ((updateState.downloadedApk != null || canAutoInstall) && !updateState.downloading) {
                    TextButton(
                        onClick = viewModel::checkForUpdate,
                        enabled = !updateState.checking,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text(if (updateState.checking) "Memeriksa..." else "Cek ulang")
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Buku Kas $versionLabel · Data tersimpan lokal di perangkat",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.ledgerColors.mutedText,
                    textAlign = TextAlign.Center,
                )
                TextButton(
                    onClick = viewModel::reopenSetupWizard,
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text("Ulangi panduan awal")
                }
            }
        }
    }

    if (showAddService || editingService != null) {
        ServiceFormDialog(
            existing = editingService,
            suggestedCategories = existingCategories,
            onDismiss = {
                showAddService = false
                editingServiceId = null
            },
            onSave = { svcName, categoryRaw, priceRaw ->
                val err = viewModel.saveService(editingService, svcName, categoryRaw, priceRaw)
                if (err == null) {
                    showAddService = false
                    editingServiceId = null
                }
                err
            },
            onRequestDelete = { target ->
                editingServiceId = null
                deletingServiceId = target.id
            },
        )
    }

    val deleteTarget = deletingService
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deletingServiceId = null },
            title = { Text("Hapus preset?") },
            text = {
                Text("\"${deleteTarget.name}\" akan dihapus dari daftar preset. Transaksi lama tetap tersimpan aman.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteService(deleteTarget)
                        deletingServiceId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.ledgerColors.expense),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingServiceId = null }) { Text("Batal") }
            },
        )
    }

    if (showTemplatePicker) {
        var templateQuery by rememberSaveable { mutableStateOf("") }
        val filteredTemplates = remember(templateQuery) {
            val q = templateQuery.trim().lowercase()
            if (q.isEmpty()) {
                BusinessTemplates.ALL
            } else {
                BusinessTemplates.ALL.filter { tpl ->
                    tpl.label.lowercase().contains(q) || tpl.items.any { it.name.lowercase().contains(q) }
                }
            }
        }
        AlertDialog(
            onDismissRequest = { showTemplatePicker = false },
            title = { Text("Pilih template usaha (${BusinessTemplates.ALL.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = templateQuery,
                        onValueChange = { templateQuery = it },
                        placeholder = { Text("Cari ATK, warteg, sepatu, ...") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Column(
                        modifier = Modifier
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        if (filteredTemplates.isEmpty()) {
                            Text(
                                text = "Template tidak ditemukan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.ledgerColors.mutedText,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        } else {
                            filteredTemplates.forEachIndexed { idx, tpl ->
                                if (idx > 0) HorizontalDivider(color = MaterialTheme.ledgerColors.hairline)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            pendingTemplateId = tpl.id
                                            showTemplatePicker = false
                                        }
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = tpl.label,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${tpl.items.size} item",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.ledgerColors.mutedText,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTemplatePicker = false }) { Text("Tutup") }
            },
        )
    }

    val tpl = pendingTemplate
    if (tpl != null) {
        AlertDialog(
            onDismissRequest = { pendingTemplateId = null },
            title = { Text("Muat template ${tpl.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih cara menerapkan ${tpl.items.size} preset:")
                    Button(
                        onClick = {
                            viewModel.applyTemplate(tpl, replaceAll = false)
                            pendingTemplateId = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text("Tambah yang belum ada")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.applyTemplate(tpl, replaceAll = true)
                            pendingTemplateId = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.ledgerColors.expense),
                        border = BorderStroke(1.dp, MaterialTheme.ledgerColors.expense.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text("Ganti seluruh preset")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingTemplateId = null }) { Text("Batal") }
            },
        )
    }

    if (showPrinterPicker) {
        AlertDialog(
            onDismissRequest = { showPrinterPicker = false },
            title = { Text("Pilih printer Bluetooth") },
            text = {
                if (pairedPrinters.isEmpty()) {
                    Text("Belum ada perangkat paired. Pasangkan printer thermal dari Pengaturan Bluetooth Android dulu.")
                } else {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        pairedPrinters.forEach { printer ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.savePrinter(printer.name, printer.address, profile.paperWidthMm)
                                        showPrinterPicker = false
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(printer.name, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        printer.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.ledgerColors.mutedText,
                                    )
                                }
                                if (printer.address == profile.printerAddress) {
                                    Icon(
                                        AppIcons.Check,
                                        contentDescription = "Terpilih",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.ledgerColors.hairline)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrinterPicker = false }) { Text("Tutup") }
            },
        )
    }

    val driveList = driveBackups
    if (driveList != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDriveBackups,
            title = { Text("Pilih backup Google Drive") },
            text = {
                if (driveList.isEmpty()) {
                    Text("Belum ada snapshot backup di Google Drive (appDataFolder).")
                } else {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        driveList.forEachIndexed { idx, entry ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.ledgerColors.hairline)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { requestDriveAction("download", entry) }
                                    .padding(vertical = 10.dp),
                            ) {
                                Text(entry.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                Text(
                                    text = "${Formatters.formatDriveTimestamp(entry.createdTime)} · ${Formatters.formatBytes(entry.size)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.ledgerColors.mutedText,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissDriveBackups) { Text("Tutup") }
            },
        )
    }

    val backupPreview = pendingBackup
    if (backupPreview != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissPendingBackup,
            title = { Text("Mode restore JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${backupPreview.label}: ${backupPreview.serviceCount} preset, ${backupPreview.transactionCount} transaksi.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (backupPreview.transactionCount == 0 && backupPreview.serviceCount == 0) {
                            MaterialTheme.ledgerColors.expense
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    Text("Pilih cara mengimpor backup:")
                    Button(
                        onClick = {
                            viewModel.importPreview(backupPreview, RestoreMode.MERGE)
                            viewModel.dismissPendingBackup()
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text("Gabung data (aman, skip duplikat)")
                    }
                    OutlinedButton(
                        onClick = {
                            confirmReplacePreview = backupPreview
                            viewModel.dismissPendingBackup()
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.ledgerColors.expense),
                        border = BorderStroke(1.dp, MaterialTheme.ledgerColors.expense.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text("Ganti seluruh data")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissPendingBackup) { Text("Batal") }
            },
        )
    }

    val replaceTarget = confirmReplacePreview
    if (replaceTarget != null) {
        val isEmptyBackup = replaceTarget.transactionCount == 0 && replaceTarget.serviceCount == 0
        AlertDialog(
            onDismissRequest = { confirmReplacePreview = null },
            title = { Text(if (isEmptyBackup) "Peringatan: backup kosong" else "Ganti seluruh data?") },
            text = {
                Text(
                    if (isEmptyBackup) {
                        "File ini berisi 0 preset dan 0 transaksi. Melanjutkan akan mengosongkan seluruh data di HP ini."
                    } else {
                        "Semua data di HP ini akan diganti dengan ${replaceTarget.serviceCount} preset dan ${replaceTarget.transactionCount} transaksi dari file backup."
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.importPreview(replaceTarget, RestoreMode.REPLACE)
                        confirmReplacePreview = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.ledgerColors.expense),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Ya, ganti")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReplacePreview = null }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun ServiceFormDialog(
    existing: ServiceEntity?,
    suggestedCategories: List<String>,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> String?,
    onRequestDelete: (ServiceEntity) -> Unit,
) {
    val formKey = existing?.id ?: -1L
    var name by rememberSaveable(formKey) { mutableStateOf(existing?.name.orEmpty()) }
    var category by rememberSaveable(formKey) { mutableStateOf(existing?.category ?: "Jasa") }
    var price by rememberSaveable(formKey) { mutableStateOf(existing?.priceRupiah?.toString().orEmpty()) }
    var error by rememberSaveable(formKey) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Tambah preset" else "Ubah preset") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(100); error = null },
                    label = { Text("Nama item / layanan") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it.take(40) },
                    label = { Text("Kategori") },
                    placeholder = { Text("Jasa, Produk, Kiloan, dll") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(suggestedCategories) { cat ->
                        val active = cat.equals(category.trim(), ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.ledgerColors.hairline,
                            ),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .selectable(selected = active, role = Role.Button, onClick = { category = cat }),
                        ) {
                            Text(
                                text = cat,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it.filter(Char::isDigit).take(12); error = null },
                    label = { Text("Harga (Rp)") },
                    prefix = { Text("Rp ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
                if (existing != null) {
                    OutlinedButton(
                        onClick = { onRequestDelete(existing) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.ledgerColors.expense),
                        border = BorderStroke(1.dp, MaterialTheme.ledgerColors.expense.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    ) {
                        Icon(AppIcons.Trash, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Hapus preset permanen")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { error = onSave(name, category, price) },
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

private fun buildTestReceipt(profile: ShopProfile): String {
    val line = "-".repeat(profile.lineWidthChars)
    return listOf(
        profile.shopName,
        line,
        "Tes cetak printer thermal ${profile.paperWidthMm}mm",
        "Status: OK",
        line,
    ).joinToString("\n")
}
