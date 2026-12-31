package id.kas.buku

import id.kas.buku.data.BackupCodec
import id.kas.buku.data.BusinessTemplates
import id.kas.buku.data.ExpenseCategory
import id.kas.buku.data.PaymentMethod
import id.kas.buku.data.ServiceEntity
import id.kas.buku.data.ShopProfile
import id.kas.buku.data.TransactionEntity
import id.kas.buku.data.TransactionType
import id.kas.buku.data.readUtf8Bounded
import id.kas.buku.util.DateRanges
import id.kas.buku.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class FormattersAndBackupTest {
    @Test
    fun rupiahExpenseZeroAndPercentFormatting() {
        assertEquals("Rp 0", Formatters.rupiah(0L))
        assertEquals("Rp 15.000", Formatters.rupiah(15_000L))
        assertEquals("Rp 1.234.567.890", Formatters.rupiah(1_234_567_890L))
        assertEquals("-Rp 5.000", Formatters.rupiah(-5_000L))
        assertEquals("-Rp 9.223.372.036.854.775.808", Formatters.rupiah(Long.MIN_VALUE))
        assertEquals("Rp 0", Formatters.expenseDisplay(0L))
        assertEquals("-Rp 20.000", Formatters.expenseDisplay(20_000L))
        assertEquals("+Rp 40.000", Formatters.signedRupiah(TransactionType.INCOME, 40_000L))
        assertEquals(0, Formatters.percent(25_000L, 0L))
        assertEquals(15, Formatters.percent(25_000L, 165_000L))
        assertEquals(85, Formatters.percent(140_000L, 165_000L))
        assertEquals(25_000L, Formatters.parseRupiahDigits("Rp 25.000"))
        assertEquals(15_000L, Formatters.parseRupiahDigits("Rp 15.000,00"))
        assertEquals(15_000L, Formatters.parseRupiahDigits("15,000"))
        assertEquals("15000", Formatters.sanitizeRupiahInput("Rp 15.000,00"))
        assertNull(Formatters.parseRupiahDigits(""))
        assertNull(Formatters.parseRupiahDigits("1234567890123"))
        assertEquals("Rp 500rb", Formatters.compactRupiah(500_000L))
        assertEquals("Rp 999rb", Formatters.compactRupiah(999_499L))
        assertEquals("Rp 1jt", Formatters.compactRupiah(999_999L))
        assertEquals("Rp 2jt", Formatters.compactRupiah(2_000_000L))
        assertEquals("Rp 1M", Formatters.compactRupiah(999_999_999L))
        assertEquals("512 B", Formatters.formatBytes("512"))
        assertEquals("2,0 KB", Formatters.formatBytes("2048"))
        assertEquals("30/12/2026 11:00", Formatters.formatDriveTimestamp("2026-12-30T04:00:00Z", ZoneId.of("Asia/Jakarta")))
    }

    @Test
    fun referenceCategoryAndWhatsAppNormalization() {
        assertEquals("B 1234 ABC", Formatters.normalizeReference("  b   1234  abc "))
        assertNull(Formatters.normalizeReference("   "))
        assertEquals("Motor", Formatters.normalizeCategory("MOTOR"))
        assertEquals("Mobil", Formatters.normalizeCategory("MOBIL"))
        assertEquals("Kiloan", Formatters.normalizeCategory("  Kiloan "))
        assertEquals("Umum", Formatters.normalizeCategory("   "))
        assertEquals("6281234567890", Formatters.normalizeWhatsAppPhone("0812-3456-7890"))
        assertEquals("6281234567890", Formatters.normalizeWhatsAppPhone("+62 812 3456 7890"))
        assertEquals("6281234567890", Formatters.normalizeWhatsAppPhone("62081234567890"))
        assertEquals("6281234567890", Formatters.normalizeWhatsAppPhone("81234567890"))
        assertNull(Formatters.normalizeWhatsAppPhone("12345"))
    }

    @Test
    fun businessTemplatesAreValidAndUnique() {
        assertTrue(BusinessTemplates.ALL.size >= 5)
        assertTrue(BusinessTemplates.filter("atk").any { it.id == "atk" })
        assertEquals(BusinessTemplates.ALL.size, BusinessTemplates.filter("   ").size)
        for (tpl in BusinessTemplates.ALL) {
            assertTrue(tpl.label.isNotBlank())
            assertTrue(tpl.items.isNotEmpty())
            val names = mutableSetOf<String>()
            for (item in tpl.items) {
                assertTrue(item.name.isNotBlank())
                assertTrue(item.category.isNotBlank())
                assertTrue(item.priceRupiah >= 0L)
                assertTrue("Duplicate ${item.name} in ${tpl.id}", names.add(item.name.lowercase()))
            }
        }
    }

    @Test
    fun backupOverdueCalculation() {
        val now = 1_800_000_000_000L
        assertTrue(ShopProfile(lastBackupEpochMs = 0L).isBackupOverdue(now))
        assertFalse(ShopProfile(lastBackupEpochMs = now - 86_400_000L).isBackupOverdue(now))
        assertTrue(ShopProfile(lastBackupEpochMs = now - 8L * 86_400_000L).isBackupOverdue(now))
    }

    @Test
    fun csvFormulaInjectionAndRawAmount() {
        assertEquals("'=SUM(A1)", Formatters.csvCell("=SUM(A1)"))
        assertEquals("'-potong", Formatters.csvCell("-potong"))
        assertEquals("'@cmd", Formatters.csvCell("@cmd"))
        assertEquals("\"'+100,ok\"", Formatters.csvCell("+100,ok"))
        assertEquals("\"a, \"\"b\"\"\"", Formatters.csvCell("a, \"b\""))

        val tx = TransactionEntity(
            id = 1L,
            exportUuid = "tx-1",
            type = TransactionType.EXPENSE,
            amountRupiah = 40_000L,
            paymentMethod = PaymentMethod.TUNAI,
            serviceNameSnapshot = "=SUM(A1:A2)",
            expenseCategory = ExpenseCategory.LAINNYA,
            plateNumber = null,
            note = "Bahan, \"baru\"",
            createdAtEpochMs = ZonedDateTime.of(2026, 12, 30, 9, 0, 0, 0, ZoneId.of("Asia/Makassar"))
                .toInstant().toEpochMilli(),
        )
        val csv = BackupCodec.encodeCsv(listOf(tx), ZoneId.of("Asia/Makassar"))
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("'=SUM(A1:A2)"))
        assertTrue(csv.contains(",40000,"))
        assertTrue(csv.contains("\"Bahan, \"\"baru\"\"\""))
    }

    @Test
    fun localTimezoneBoundariesWita() {
        val zone = ZoneId.of("Asia/Makassar")
        val range = DateRanges.forLocalDate(LocalDate.of(2026, 12, 30), zone)

        val beforeStart = ZonedDateTime.of(2026, 12, 29, 23, 59, 59, 999_000_000, zone).toInstant().toEpochMilli()
        val exactStart = ZonedDateTime.of(2026, 12, 30, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        val endOfDay = ZonedDateTime.of(2026, 12, 30, 23, 59, 59, 999_000_000, zone).toInstant().toEpochMilli()
        val nextStart = ZonedDateTime.of(2026, 12, 31, 0, 0, 0, 0, zone).toInstant().toEpochMilli()

        assertFalse(beforeStart in range.startMsInclusive until range.endMsExclusive)
        assertTrue(exactStart in range.startMsInclusive until range.endMsExclusive)
        assertTrue(endOfDay in range.startMsInclusive until range.endMsExclusive)
        assertFalse(nextStart in range.startMsInclusive until range.endMsExclusive)
    }

    @Test
    fun backupJsonSupportsFreeFormShopProfileAndLegacyCarwashBackups() {
        val svc = ServiceEntity(
            id = 10L,
            exportUuid = "svc-uuid-1",
            name = "Cuci Kering",
            category = "Kiloan",
            priceRupiah = 7_000L,
        )
        val tx = TransactionEntity(
            id = 5L,
            exportUuid = "tx-uuid-1",
            type = TransactionType.INCOME,
            amountRupiah = 21_000L,
            paymentMethod = PaymentMethod.QRIS,
            serviceId = 10L,
            serviceNameSnapshot = "Cuci Kering",
            plateNumber = "NOTA 12",
            createdAtEpochMs = 1_798_592_400_000L,
        )
        val profile = ShopProfile(shopName = "Laundry Bersih", address = "Jl. Mawar 1", paperWidthMm = 80)
        val decoded = BackupCodec.decodeAndValidate(
            BackupCodec.encodeJson(listOf(svc), listOf(tx), shopProfile = profile),
            nowMs = 1_798_592_500_000L,
        )
        assertEquals("Kiloan", decoded.services.single().category)
        assertEquals("svc-uuid-1", decoded.transactions.single().serviceUuid)
        assertEquals("Laundry Bersih", decoded.shopProfile?.shopName)
        assertEquals(80, decoded.shopProfile?.paperWidthMm)

        val legacyV1 = """
            {
              "schemaVersion": 1,
              "exportedAtEpochMs": 1798592500000,
              "services": [
                {"exportUuid": "s1", "name": "Cuci Motor", "category": "MOTOR", "priceRupiah": 25000}
              ],
              "transactions": [
                {
                  "exportUuid": "t1",
                  "type": "EXPENSE",
                  "amountRupiah": 10000,
                  "paymentMethod": "TUNAI",
                  "serviceNameSnapshot": "Sabun",
                  "expenseCategory": "SABUN_KIMIA",
                  "createdAtEpochMs": 1798592400000
                }
              ]
            }
        """.trimIndent()
        val parsedLegacy = BackupCodec.decodeAndValidate(legacyV1, nowMs = 1_798_592_500_000L)
        assertEquals("MOTOR", parsedLegacy.services.single().category)
        assertEquals("SABUN_KIMIA", parsedLegacy.transactions.single().expenseCategory)
        assertEquals(ExpenseCategory.BAHAN_OPERASIONAL, ExpenseCategory.fromBackupCode("SABUN_KIMIA"))
        assertNull(parsedLegacy.shopProfile)
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsUnsupportedSchemaVersion() {
        BackupCodec.decodeAndValidate(
            """{"schemaVersion":99,"exportedAtEpochMs":1,"services":[],"transactions":[]}""",
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsZeroAmount() {
        BackupCodec.decodeAndValidate(
            """{"schemaVersion":1,"exportedAtEpochMs":1,"services":[],"transactions":[{"exportUuid":"tx-1","type":"INCOME","amountRupiah":0,"paymentMethod":"TUNAI","serviceNameSnapshot":"Item","createdAtEpochMs":1000}]}""",
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsIncomeWithExpenseCategory() {
        BackupCodec.decodeAndValidate(
            """{"schemaVersion":1,"exportedAtEpochMs":1,"services":[],"transactions":[{"exportUuid":"tx-1","type":"INCOME","amountRupiah":5000,"paymentMethod":"TUNAI","serviceNameSnapshot":"Item","expenseCategory":"LAINNYA","createdAtEpochMs":1000}]}""",
            nowMs = 10_000L,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsAmountAboveCeiling() {
        BackupCodec.decodeAndValidate(
            """{"schemaVersion":1,"exportedAtEpochMs":1,"services":[],"transactions":[{"exportUuid":"tx-1","type":"INCOME","amountRupiah":9223372036854775807,"paymentMethod":"TUNAI","serviceNameSnapshot":"Item","createdAtEpochMs":1000}]}""",
            nowMs = 10_000L,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsFarFutureTimestamp() {
        BackupCodec.decodeAndValidate(
            """{"schemaVersion":1,"exportedAtEpochMs":1,"services":[],"transactions":[{"exportUuid":"tx-1","type":"INCOME","amountRupiah":5000,"paymentMethod":"TUNAI","serviceNameSnapshot":"Item","createdAtEpochMs":2000000000000}]}""",
            nowMs = 1_000_000_000_000L,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsDuplicateTransactionUuid() {
        BackupCodec.decodeAndValidate(
            """{"schemaVersion":1,"exportedAtEpochMs":1,"services":[],"transactions":[{"exportUuid":"dup","type":"INCOME","amountRupiah":15000,"paymentMethod":"TUNAI","serviceNameSnapshot":"A","createdAtEpochMs":1000},{"exportUuid":"dup","type":"EXPENSE","amountRupiah":5000,"paymentMethod":"TUNAI","serviceNameSnapshot":"B","createdAtEpochMs":2000}]}""",
            nowMs = 10_000L,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsCorruptedJson() {
        BackupCodec.decodeAndValidate("{broken json")
    }

    @Test(expected = IllegalArgumentException::class)
    fun readUtf8BoundedRejectsOversizedStream() {
        val data = ByteArray(128) { 'a'.code.toByte() }
        readUtf8Bounded(ByteArrayInputStream(data), maxBytes = 64, label = "Tes")
    }
}
