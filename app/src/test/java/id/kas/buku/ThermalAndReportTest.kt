package id.kas.buku

import id.kas.buku.data.ExpenseCategory
import id.kas.buku.data.PaymentMethod
import id.kas.buku.data.ShopProfile
import id.kas.buku.data.TransactionEntity
import id.kas.buku.data.TransactionType
import id.kas.buku.util.EscPosEncoder
import id.kas.buku.util.Formatters
import id.kas.buku.util.ReportAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ThermalAndReportTest {
    @Test
    fun receiptRespectsLineWidthFor58mmAnd80mm() {
        val tx = TransactionEntity(
            id = 42L,
            exportUuid = "tx-42",
            type = TransactionType.INCOME,
            amountRupiah = 75_000L,
            paymentMethod = PaymentMethod.QRIS,
            serviceNameSnapshot = "Paket Express",
            plateNumber = "NOTA 42",
            customerName = "Budi",
            note = "Tolong bungkus terpisah dan beri catatan khusus pelanggan",
            createdAtEpochMs = ZonedDateTime.of(2026, 12, 30, 10, 15, 0, 0, ZoneId.of("Asia/Makassar"))
                .toInstant().toEpochMilli(),
        )
        val profile58 = ShopProfile(
            shopName = "Usaha Maju",
            address = "Jl. Sudirman No 123 Makassar",
            paperWidthMm = 58,
        )
        val receipt58 = Formatters.buildReceiptText(tx, profile58, zoneId = ZoneId.of("Asia/Makassar"))
        assertTrue(receipt58.lines().all { it.length <= 32 })

        val profile80 = profile58.copy(paperWidthMm = 80)
        val receipt80 = Formatters.buildReceiptText(tx, profile80, zoneId = ZoneId.of("Asia/Makassar"))
        assertTrue(receipt80.lines().all { it.length <= 48 })
    }

    @Test
    fun receiptWrapsLongItemsAndLabelsExpenseReceipts() {
        val tx = TransactionEntity(
            id = 7L,
            exportUuid = "tx-7",
            type = TransactionType.EXPENSE,
            amountRupiah = 50_000L,
            paymentMethod = PaymentMethod.TUNAI,
            serviceNameSnapshot = "Pembelian Detergen Konsentrat Kemasan Jerigen Besar",
            expenseCategory = ExpenseCategory.BAHAN_OPERASIONAL,
            createdAtEpochMs = ZonedDateTime.of(2026, 12, 30, 10, 15, 0, 0, ZoneId.of("Asia/Makassar"))
                .toInstant().toEpochMilli(),
        )
        val receipt = Formatters.buildReceiptText(tx, ShopProfile(paperWidthMm = 58), zoneId = ZoneId.of("Asia/Makassar"))
        assertTrue(receipt.contains("BUKTI PENGELUARAN"))
        assertTrue(receipt.contains("Bahan & stok"))
        assertTrue(receipt.contains("Jerigen Besar"))
        assertTrue(receipt.lines().all { it.length <= 32 })
    }

    @Test
    fun receiptWrapsLongShopNameAndValuesWithin58mm() {
        val tx = TransactionEntity(
            id = 9L,
            exportUuid = "tx-9",
            type = TransactionType.INCOME,
            amountRupiah = 35_000L,
            paymentMethod = PaymentMethod.TUNAI,
            serviceNameSnapshot = "Cuci Motor",
            plateNumber = "B1234ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789",
            customerName = "Budi Santoso Pelanggan Setia Cabang Utama",
            createdAtEpochMs = ZonedDateTime.of(2026, 12, 30, 10, 15, 0, 0, ZoneId.of("Asia/Makassar"))
                .toInstant().toEpochMilli(),
        )
        val profile = ShopProfile(
            shopName = "Usaha Cuci Kendaraan dan Laundry Maju Jaya Abadi",
            paperWidthMm = 58,
        )
        val receipt = Formatters.buildReceiptText(tx, profile, zoneId = ZoneId.of("Asia/Makassar"))
        assertTrue(receipt.contains("Abadi"))
        assertTrue(receipt.lines().all { it.length <= 32 })
    }

    @Test
    fun escPosEncoderEmitsInitAsciiAndOptionalCutBytes() {
        val withoutCut = EscPosEncoder.encodeText("Buku Kas — Usaha • OK", cutPaper = false)
        assertEquals(0x1B.toByte(), withoutCut[0])
        assertEquals(0x40.toByte(), withoutCut[1])
        val bodyNoCut = withoutCut.copyOfRange(5, withoutCut.size - 4).toString(Charsets.US_ASCII)
        assertTrue(bodyNoCut.contains("Buku Kas - Usaha * OK"))
        assertEquals(listOf<Byte>(0x1B, 0x64, 0x04), withoutCut.takeLast(3))

        val withCut = EscPosEncoder.encodeText("Buku Kas — Usaha • OK", cutPaper = true)
        val bodyCut = withCut.copyOfRange(5, withCut.size - 8).toString(Charsets.US_ASCII)
        assertTrue(bodyCut.contains("Buku Kas - Usaha * OK"))
        assertEquals(listOf<Byte>(0x1D, 0x56, 0x41, 0x10), withCut.takeLast(4))
    }

    @Test
    fun reportAggregatorHandlesEmptyListWithZeroPercent() {
        val day = LocalDate.of(2026, 12, 30)
        val summary = ReportAggregator.summarize(emptyList(), day, day, ZoneId.of("Asia/Makassar"))
        assertEquals(0L, summary.incomeRupiah)
        assertEquals(0L, summary.expenseRupiah)
        assertEquals(0L, summary.netProfitRupiah)
        assertEquals(0L, summary.cashInDrawerRupiah)
        assertEquals(PaymentMethod.entries.size, summary.paymentTotals.size)
        assertTrue(summary.paymentTotals.all { it.totalRupiah == 0L && it.count == 0 && it.percentOfIncome == 0 })
    }

    @Test
    fun reportAggregatorComputesPercentagesCashDrawerAndGroupsNormalizedReferences() {
        val zone = ZoneId.of("Asia/Makassar")
        val d1 = ZonedDateTime.of(2026, 12, 29, 23, 30, 0, 0, zone).toInstant().toEpochMilli()
        val d2 = ZonedDateTime.of(2026, 12, 30, 0, 30, 0, 0, zone).toInstant().toEpochMilli()
        // Ordered newest-first to match TransactionDao.observeInRange.
        val rows = listOf(
            TransactionEntity(
                id = 3L,
                exportUuid = "3",
                type = TransactionType.EXPENSE,
                amountRupiah = 20_000L,
                paymentMethod = PaymentMethod.TUNAI,
                serviceNameSnapshot = "Bahan",
                expenseCategory = ExpenseCategory.BAHAN_OPERASIONAL,
                createdAtEpochMs = d2,
            ),
            TransactionEntity(
                id = 2L,
                exportUuid = "2",
                type = TransactionType.INCOME,
                amountRupiah = 25_000L,
                paymentMethod = PaymentMethod.TUNAI,
                serviceNameSnapshot = "Jasa B",
                plateNumber = "B 1234  AB",
                customerName = "",
                customerPhone = null,
                createdAtEpochMs = d2,
            ),
            TransactionEntity(
                id = 1L,
                exportUuid = "1",
                type = TransactionType.INCOME,
                amountRupiah = 140_000L,
                paymentMethod = PaymentMethod.QRIS,
                serviceNameSnapshot = "Paket A",
                plateNumber = "b 1234 ab",
                customerName = "Andi",
                customerPhone = "081234567890",
                createdAtEpochMs = d1,
            ),
        )

        val summary = ReportAggregator.summarize(
            rows,
            LocalDate.of(2026, 12, 29),
            LocalDate.of(2026, 12, 30),
            zone,
        )

        assertEquals(165_000L, summary.incomeRupiah)
        assertEquals(20_000L, summary.expenseRupiah)
        assertEquals(145_000L, summary.netProfitRupiah)
        assertEquals(5_000L, summary.cashInDrawerRupiah)
        assertEquals(15, summary.paymentTotals.first { it.method == PaymentMethod.TUNAI }.percentOfIncome)
        assertEquals(85, summary.paymentTotals.first { it.method == PaymentMethod.QRIS }.percentOfIncome)
        assertEquals(0, summary.paymentTotals.first { it.method == PaymentMethod.TRANSFER }.percentOfIncome)

        assertEquals(1, summary.referenceSummaries.size)
        val ref = summary.referenceSummaries.single()
        assertEquals("B 1234 AB", ref.referenceCode)
        assertEquals(2, ref.visits)
        assertEquals(165_000L, ref.totalSpentRupiah)
        assertEquals("Andi", ref.customerName)
        assertEquals("081234567890", ref.customerPhone)
    }

    @Test
    fun reportAggregatorKeepsFirstRowOnEqualTimestampTie() {
        val zone = ZoneId.of("Asia/Makassar")
        val sameTs = ZonedDateTime.of(2026, 12, 30, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        // Ordered newest-first (id DESC) to match TransactionDao.observeInRange.
        val rows = listOf(
            TransactionEntity(
                id = 2L,
                exportUuid = "2",
                type = TransactionType.INCOME,
                amountRupiah = 30_000L,
                paymentMethod = PaymentMethod.TUNAI,
                serviceNameSnapshot = "Jasa B",
                plateNumber = "B 5678 CD",
                customerName = "Budi",
                customerPhone = "",
                createdAtEpochMs = sameTs,
            ),
            TransactionEntity(
                id = 1L,
                exportUuid = "1",
                type = TransactionType.INCOME,
                amountRupiah = 20_000L,
                paymentMethod = PaymentMethod.QRIS,
                serviceNameSnapshot = "Jasa A",
                plateNumber = "b 5678  cd",
                customerName = "Andi",
                customerPhone = "081234567890",
                createdAtEpochMs = sameTs,
            ),
        )

        val day = LocalDate.of(2026, 12, 30)
        val summary = ReportAggregator.summarize(rows, day, day, zone)
        val ref = summary.referenceSummaries.single()
        assertEquals("B 5678 CD", ref.referenceCode)
        assertEquals(2, ref.visits)
        assertEquals(50_000L, ref.totalSpentRupiah)
        assertEquals("Budi", ref.customerName)
        assertEquals("081234567890", ref.customerPhone)
    }

    @Test
    fun reportAggregatorCapsRangeAndBucketsDailyPoints() {
        val start = LocalDate.of(2025, 1, 1)
        val summary = ReportAggregator.summarize(emptyList(), start, start.plusYears(3), ZoneId.of("Asia/Makassar"))
        assertEquals(ReportAggregator.MAX_CUSTOM_RANGE_DAYS.toInt(), summary.dailyPoints.size)
        val bucketed = ReportAggregator.bucketDailyPoints(summary.dailyPoints, maxBars = 45)
        assertTrue(bucketed.size <= 45)
    }
}
