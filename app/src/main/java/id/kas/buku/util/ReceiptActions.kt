package id.kas.buku.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

object ReceiptActions {
    fun sendViaWhatsApp(context: Context, phoneRaw: String?, receiptText: String): Boolean {
        val normalized = Formatters.normalizeWhatsAppPhone(phoneRaw)
        if (normalized != null) {
            val encoded = Uri.encode(receiptText)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$normalized?text=$encoded"))
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
                // Fall through to generic share sheet when no WhatsApp/browser handler exists.
            }
        }
        return sharePlainText(context, receiptText)
    }

    fun sharePlainText(context: Context, text: String): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        return try {
            context.startActivity(Intent.createChooser(intent, "Kirim nota"))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
