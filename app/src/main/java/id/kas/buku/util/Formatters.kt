package id.kas.buku.util

import id.kas.buku.data.ShopProfile
import id.kas.buku.data.TransactionEntity
import id.kas.buku.data.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

object Formatters {
    private val indonesiaLocale = Locale.forLanguageTag("id-ID")
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", indonesiaLocale)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("dd MMM", indonesiaLocale)
    private val fullDateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", indonesiaLocale)
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", indonesiaLocale)
    private val isoDateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
    private val fileStampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.US)
    private val trailingDecimalRegex = Regex(""",\d{1,2}$""")

    fun rupiah(amount: Long): String {
        val negative = amount < 0L
        val digits = amount.toString().removePrefix("-")
        val len = digits.length
        val sb = StringBuilder(len + len / 3 + 4)
        if (negative) sb.append('-')
        sb.append("Rp ")
        for (i in 0 until len) {
            sb.append(digits[i])
            val remaining = len - 1 - i
            if (remaining > 0 && remaining % 3 == 0) {
                sb.append('.')
            }
        }
        return sb.toString()
    }

    fun signedRupiah(type: TransactionType, amount: Long): String =
        if (type == TransactionType.INCOME) "+${rupiah(amount)}" else "-${rupiah(amount)}"

    fun expenseDisplay(amount: Long): String =
        if (amount <= 0L) rupiah(0L) else "-${rupiah(amount)}"

    fun percent(part: Long, total: Long): Int {
        if (total <= 0L || part <= 0L) return 0
        return ((part.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    }

    fun normalizeCategory(raw: String): String = when (raw.trim()) {
        "MOTOR" -> "Motor"
        "MOBIL" -> "Mobil"
        "PAKET" -> "Paket"
        else -> raw.trim().ifEmpty { "Umum" }
    }

    // Strip Indonesian trailing cents (,00) so pasted prices do not multiply by 100.
    fun sanitizeRupiahInput(raw: String, maxDigits: Int = 12): String =
        raw.trim().replace(trailingDecimalRegex, "").filter(Char::isDigit).take(maxDigits)

    fun parseRupiahDigits(raw: String): Long? {
        val digits = raw.trim().replace(trailingDecimalRegex, "").filter(Char::isDigit)
        if (digits.isEmpty() || digits.length > 12) return null
        return digits.toLongOrNull()
    }

    fun normalizeReference(raw: String?): String? {
        if (raw == null) return null
        val cleaned = raw.trim().uppercase(Locale.ROOT).replace(Regex("\\s+"), " ")
        return cleaned.takeIf { it.isNotEmpty() }
    }

    fun normalizeWhatsAppPhone(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val digits = raw.filter(Char::isDigit)
        val normalized = when {
            digits.startsWith("620") -> "62" + digits.drop(3)
            digits.startsWith("62") -> digits
            digits.startsWith("0") -> "62" + digits.drop(1)
            digits.startsWith("8") -> "62$digits"
            else -> return null
        }
        return normalized.takeIf { it.length in 9..15 }
    }

    fun compactRupiah(amount: Long): String {
        val negative = amount < 0L
        val prefix = if (negative) "-Rp " else "Rp "
        val absDouble = if (amount == Long.MIN_VALUE) Long.MAX_VALUE.toDouble() else kotlin.math.abs(amount).toDouble()
        return when {
            absDouble >= 999_950_000.0 -> "${prefix}${"%.1f".format(indonesiaLocale, absDouble / 1_000_000_000.0).removeSuffix(",0")}M"
            absDouble >= 999_500.0 -> "${prefix}${"%.1f".format(indonesiaLocale, absDouble / 1_000_000.0).removeSuffix(",0")}jt"
            absDouble >= 1_000.0 -> "${prefix}${"%.0f".format(indonesiaLocale, absDouble / 1_000.0)}rb"
            else -> rupiah(amount)
        }
    }

    fun formatBytes(rawSize: String): String {
        val bytes = rawSize.toLongOrNull() ?: return "$rawSize B"
        return when {
            bytes >= 1_048_576L -> "${"%.1f".format(indonesiaLocale, bytes / 1_048_576.0)} MB"
            bytes >= 1_024L -> "${"%.1f".format(indonesiaLocale, bytes / 1_024.0)} KB"
            else -> "$bytes B"
        }
    }

    fun formatFileStamp(dateTime: LocalDateTime = LocalDateTime.now()): String =
        dateTime.format(fileStampFormatter)

    fun formatDriveTimestamp(isoUtc: String, zoneId: ZoneId = ZoneId.systemDefault()): String =
        runCatching {
            Instant.parse(isoUtc).atZone(zoneId).format(dateTimeFormatter)
        }.getOrElse {
            isoUtc.take(19).replace('T', ' ')
        }

    fun formatTime(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).format(timeFormatter)

    fun formatShortDate(date: LocalDate): String = date.format(shortDateFormatter)

    fun formatFullDate(date: LocalDate): String = date.format(fullDateFormatter)

    fun formatDateTime(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).format(dateTimeFormatter)

    fun formatIsoDateTime(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).format(isoDateTimeFormatter)

    fun csvCell(raw: String, guardFormula: Boolean = true): String {
        val guarded = if (guardFormula && raw.isNotEmpty() && raw[0] in "=+-@\t\r") {
            "'$raw"
        } else {
            raw
        }
        val escaped = guarded.replace("\"", "\"\"")
        return if (escaped.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"$escaped\""
        } else {
            escaped
        }
    }

    fun sanitizeAscii(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            sb.append(
                when {
                    ch == '\n' || ch == '\r' -> ch
                    ch == '\u2013' || ch == '\u2014' -> '-'
                    ch == '\u2022' || ch == '\u00B7' -> '*'
                    ch.code in 0x20..0x7E -> ch
                    else -> '?'
                },
            )
        }
        return sb.toString()
    }

    fun buildReceiptText(
        tx: TransactionEntity,
        profile: ShopProfile,
        lineWidth: Int = profile.lineWidthChars,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val w = lineWidth.coerceIn(24, 64)
        val divider = "-".repeat(w)
        val lines = mutableListOf<String>()
        lines += wrapText(profile.shopName.ifBlank { "Buku Kas" }, w).map { centerLine(it, w) }
        if (profile.address.isNotBlank()) lines += wrapText(profile.address, w).map { centerLine(it, w) }
        if (profile.phone.isNotBlank()) lines += wrapText(profile.phone, w).map { centerLine(it, w) }
        if (tx.type == TransactionType.EXPENSE) {
            lines += centerLine("BUKTI PENGELUARAN", w)
        }
        lines += divider
        lines += keyValue("No", "#${tx.id.coerceAtLeast(1)}", w)
        lines += keyValue("Waktu", formatDateTime(tx.createdAtEpochMs, zoneId), w)
        tx.expenseCategory?.let { lines += keyValueWrapped("Kategori", it.label, w) }
        tx.plateNumber?.let { lines += keyValueWrapped("Ref/Plat", it, w) }
        tx.customerName?.takeIf { it.isNotBlank() }?.let { lines += keyValueWrapped("Pelanggan", it, w) }
        lines += divider
        lines += keyValueWrapped(tx.serviceNameSnapshot, rupiah(tx.amountRupiah), w)
        lines += keyValue("Bayar", tx.paymentMethod.label, w)
        if (tx.note.isNotBlank()) {
            lines += wrapText("Catatan: ${tx.note}", w)
        }
        lines += divider
        lines += keyValue("TOTAL", rupiah(tx.amountRupiah), w)
        if (profile.receiptFooter.isNotBlank()) {
            lines += ""
            lines += wrapText(profile.receiptFooter, w).map { centerLine(it, w) }
        }
        return lines.joinToString("\n")
    }

    private fun centerLine(text: String, width: Int): String {
        val trimmed = text.trim()
        if (trimmed.length >= width) return trimmed.take(width)
        val leftPad = (width - trimmed.length) / 2
        return " ".repeat(leftPad) + trimmed
    }

    private fun keyValue(label: String, value: String, width: Int): String {
        val gap = width - label.length - value.length
        return if (gap >= 1) {
            label + " ".repeat(gap) + value
        } else {
            val maxLabel = (width - value.length - 1).coerceAtLeast(4)
            "${label.take(maxLabel)} $value"
        }
    }

    private fun keyValueWrapped(label: String, value: String, width: Int): List<String> {
        if (label.length + 1 + value.length <= width) {
            return listOf(label + " ".repeat(width - label.length - value.length) + value)
        }
        val wrapped = wrapText(label, width)
        if (wrapped.isEmpty()) return wrapText(value, width)
        val last = wrapped.last()
        return if (last.length + 1 + value.length <= width) {
            wrapped.dropLast(1) + (last + " ".repeat(width - last.length - value.length) + value)
        } else {
            val valueLines = if (value.length >= width) {
                wrapText(value, width)
            } else {
                listOf(" ".repeat(width - value.length) + value)
            }
            wrapped + valueLines
        }
    }

    private fun wrapText(text: String, width: Int): List<String> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val chunks = word.chunked(width)
            for (chunk in chunks) {
                if (current.isEmpty()) {
                    current.append(chunk)
                } else if (current.length + 1 + chunk.length <= width) {
                    current.append(' ').append(chunk)
                } else {
                    out += current.toString()
                    current = StringBuilder(chunk)
                }
            }
        }
        if (current.isNotEmpty()) out += current.toString()
        return out
    }
}
