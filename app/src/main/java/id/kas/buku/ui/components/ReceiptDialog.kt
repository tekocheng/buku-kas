package id.kas.buku.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import id.kas.buku.BukuKasApp
import id.kas.buku.data.ShopProfile
import id.kas.buku.data.TransactionEntity
import id.kas.buku.ui.icons.AppIcons
import id.kas.buku.ui.theme.ledgerColors
import id.kas.buku.util.BluetoothThermalPrinter
import id.kas.buku.util.Formatters
import id.kas.buku.util.ReceiptActions
import kotlinx.coroutines.launch

@Composable
fun ReceiptDialog(
    transaction: TransactionEntity,
    profile: ShopProfile,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val receiptText = remember(transaction, profile) {
        Formatters.buildReceiptText(transaction, profile)
    }

    var printing by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    fun runPrint() {
        printing = true
        feedback = null
        isError = false
        val app = context.applicationContext as? BukuKasApp
        scope.launch {
            val result = if (app != null) {
                app.printReceipt(
                    printerAddress = profile.printerAddress,
                    receiptText = receiptText,
                    cutPaper = profile.autoCutPaper,
                )
            } else {
                BluetoothThermalPrinter.printText(
                    context = context,
                    printerAddress = profile.printerAddress,
                    receiptText = receiptText,
                    cutPaper = profile.autoCutPaper,
                )
            }
            printing = false
            result.onSuccess {
                feedback = "Nota dikirim ke printer."
                isError = false
            }.onFailure { err ->
                feedback = err.message ?: "Gagal mencetak nota."
                isError = true
            }
        }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            runPrint()
        } else {
            feedback = "Izin Bluetooth diperlukan untuk mencetak."
            isError = true
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.ledgerColors.hairline),
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Pratinjau nota",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(onClick = onDismiss) {
                        Text("Tutup")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.ledgerColors.hairline),
                ) {
                    Text(
                        text = receiptText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = if (profile.paperWidthMm >= 80) 11.sp else 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp),
                    )
                }

                if (feedback != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = feedback.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) MaterialTheme.ledgerColors.expense else MaterialTheme.ledgerColors.income,
                    )
                }

                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        val opened = ReceiptActions.sendViaWhatsApp(context, transaction.customerPhone, receiptText)
                        if (!opened) {
                            feedback = "Tidak ada aplikasi untuk berbagi nota."
                            isError = true
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (transaction.customerPhone.isNullOrBlank()) "Bagikan nota" else "Kirim WhatsApp")
                }

                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        if (profile.printerAddress.isBlank()) {
                            feedback = "Pilih printer Bluetooth di tab Pengaturan."
                            isError = true
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            !BluetoothThermalPrinter.hasPermission(context)
                        ) {
                            btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        } else {
                            runPrint()
                        }
                    },
                    enabled = !printing,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    if (printing) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Mencetak...")
                    } else {
                        Icon(AppIcons.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Cetak thermal ${profile.paperWidthMm}mm")
                    }
                }
            }
        }
    }
}
