package id.kas.buku.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kas.buku.ui.components.EmptyLedgerState
import id.kas.buku.ui.components.LedgerCard
import id.kas.buku.ui.components.SectionLabel
import id.kas.buku.ui.components.SegmentedTabs
import id.kas.buku.ui.icons.AppIcons
import id.kas.buku.ui.theme.ledgerColors
import id.kas.buku.ui.theme.tabular
import id.kas.buku.ui.viewmodels.ReportViewModel
import id.kas.buku.util.DailyPoint
import id.kas.buku.util.Formatters
import id.kas.buku.util.ReportAggregator
import id.kas.buku.util.ReportPeriod
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    viewModel: ReportViewModel,
    modifier: Modifier = Modifier,
) {
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val rangeNotice by viewModel.rangeNotice.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    var showRangePicker by rememberSaveable { mutableStateOf(false) }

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

    val (resolvedStart, resolvedEnd) = filter.resolvedDates(today)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Rekap",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        item {
            SegmentedTabs(
                items = ReportPeriod.entries,
                selected = filter.period,
                label = { it.label },
                onSelect = { period ->
                    if (period == ReportPeriod.CUSTOM) {
                        showRangePicker = true
                    } else {
                        viewModel.selectPeriod(period)
                    }
                },
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val rangeText = if (resolvedStart == resolvedEnd) {
                        Formatters.formatFullDate(resolvedStart)
                    } else {
                        "${Formatters.formatShortDate(resolvedStart)} – ${Formatters.formatFullDate(resolvedEnd)}"
                    }
                    Text(
                        text = rangeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.ledgerColors.mutedText,
                    )
                    if (filter.period == ReportPeriod.CUSTOM) {
                        TextButton(
                            onClick = { showRangePicker = true },
                            modifier = Modifier.heightIn(min = 40.dp),
                        ) {
                            Text("Ubah rentang")
                        }
                    }
                }
                if (rangeNotice != null) {
                    Text(
                        text = rangeNotice.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.ledgerColors.expense,
                    )
                }
            }
        }

        item {
            LedgerCard {
                Text(
                    text = "Laba bersih",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.ledgerColors.mutedText,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = Formatters.rupiah(summary.netProfitRupiah),
                    style = MaterialTheme.typography.headlineSmall.tabular(),
                    color = if (summary.netProfitRupiah >= 0L) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.ledgerColors.expense
                    },
                )
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.ledgerColors.hairline)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pemasukan (${summary.incomeCount})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.ledgerColors.mutedText,
                        )
                        Text(
                            text = if (summary.incomeRupiah > 0L) "+${Formatters.rupiah(summary.incomeRupiah)}" else Formatters.rupiah(0L),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = if (summary.incomeRupiah > 0L) {
                                MaterialTheme.ledgerColors.income
                            } else {
                                MaterialTheme.ledgerColors.mutedText
                            },
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pengeluaran (${summary.expenseCount})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.ledgerColors.mutedText,
                        )
                        Text(
                            text = Formatters.expenseDisplay(summary.expenseRupiah),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = if (summary.expenseRupiah > 0L) {
                                MaterialTheme.ledgerColors.expense
                            } else {
                                MaterialTheme.ledgerColors.mutedText
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.ledgerColors.hairline)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Saldo laci tunai",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.ledgerColors.mutedText,
                    )
                    Text(
                        text = Formatters.rupiah(summary.cashInDrawerRupiah),
                        style = MaterialTheme.typography.titleSmall.tabular().copy(fontWeight = FontWeight.SemiBold),
                        color = if (summary.cashInDrawerRupiah < 0L) {
                            MaterialTheme.ledgerColors.expense
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }

        if (summary.dailyPoints.size > 1) {
            item {
                LedgerCard {
                    SectionLabel(
                        text = "Arus harian",
                        trailing = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LegendDot("Masuk", MaterialTheme.ledgerColors.income)
                                LegendDot("Keluar", MaterialTheme.ledgerColors.expense)
                            }
                        },
                    )
                    Spacer(Modifier.height(14.dp))
                    DailyBarsChart(points = summary.dailyPoints)
                }
            }
        }

        item {
            LedgerCard {
                SectionLabel("Metode bayar (pemasukan)")
                Spacer(Modifier.height(10.dp))
                summary.paymentTotals.forEachIndexed { idx, row ->
                    if (idx > 0) Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${row.method.label} (${row.count}) · ${row.percentOfIncome}%",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = Formatters.rupiah(row.totalRupiah),
                                style = MaterialTheme.typography.bodyMedium.tabular().copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            val fraction = (row.percentOfIncome / 100f).coerceIn(0f, 1f)
                            if (fraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (summary.topServices.isNotEmpty()) {
            item {
                LedgerCard {
                    SectionLabel("Item terlaris (maks. 6)")
                    Spacer(Modifier.height(10.dp))
                    summary.topServices.forEachIndexed { idx, svc ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = MaterialTheme.ledgerColors.hairline,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = svc.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${svc.count} kali",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.ledgerColors.mutedText,
                                )
                            }
                            Text(
                                text = Formatters.rupiah(svc.totalRupiah),
                                style = MaterialTheme.typography.bodyMedium.tabular().copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionLabel("Riwayat kode / plat")
        }

        if (summary.referenceSummaries.isEmpty()) {
            item {
                EmptyLedgerState(
                    icon = AppIcons.Report,
                    title = "Belum ada kode tercatat",
                    description = "Isi kolom kode / plat / meja saat mencatat transaksi untuk melacak kunjungan.",
                )
            }
        } else {
            items(
                items = summary.referenceSummaries,
                key = { it.referenceCode },
                contentType = { "refRow" },
            ) { ref ->
                LedgerCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ref.referenceCode,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val sub = buildList {
                                ref.customerName?.let { add(it) }
                                add("${ref.visits} transaksi")
                            }.joinToString(" · ")
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.ledgerColors.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = Formatters.rupiah(ref.totalSpentRupiah),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = MaterialTheme.ledgerColors.income,
                        )
                    }
                }
            }
        }
    }

    if (showRangePicker) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = filter.customStart.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            initialSelectedEndDateMillis = filter.customEnd.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showRangePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val s = state.selectedStartDateMillis
                        val e = state.selectedEndDateMillis ?: s
                        if (s != null && e != null) {
                            val start = Instant.ofEpochMilli(s).atZone(ZoneOffset.UTC).toLocalDate()
                            val end = Instant.ofEpochMilli(e).atZone(ZoneOffset.UTC).toLocalDate()
                            viewModel.setCustomRange(start, end)
                        }
                        showRangePicker = false
                    },
                ) { Text("Terapkan") }
            },
            dismissButton = {
                TextButton(onClick = { showRangePicker = false }) { Text("Batal") }
            },
        ) {
            DateRangePicker(
                state = state,
                title = {
                    Text(
                        text = "Pilih rentang tanggal (maks. 366 hari)",
                        modifier = Modifier.padding(16.dp),
                    )
                },
                modifier = Modifier.height(420.dp),
            )
        }
    }
}

@Composable
private fun LegendDot(label: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.ledgerColors.mutedText,
        )
    }
}

@Composable
private fun DailyBarsChart(points: List<DailyPoint>) {
    val incomeColor = MaterialTheme.ledgerColors.income
    val expenseColor = MaterialTheme.ledgerColors.expense
    val baselineColor = MaterialTheme.ledgerColors.hairline
    val chartPoints = remember(points) { ReportAggregator.bucketDailyPoints(points, maxBars = 45) }
    val maxVal = chartPoints.maxOfOrNull { maxOf(it.incomeRupiah, it.expenseRupiah) }?.coerceAtLeast(1L) ?: 1L
    val maxIncome = chartPoints.maxOfOrNull { it.incomeRupiah } ?: 0L
    val maxExpense = chartPoints.maxOfOrNull { it.expenseRupiah } ?: 0L
    val startLabel = Formatters.formatShortDate(points.first().date)
    val endLabel = Formatters.formatShortDate(points.last().date)
    val chartDescription = "Grafik arus kas $startLabel sampai $endLabel. " +
        "Pemasukan tertinggi ${Formatters.rupiah(maxIncome)}, pengeluaran tertinggi ${Formatters.rupiah(maxExpense)}."

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = if (points.size > chartPoints.size) {
                "Maks ${Formatters.compactRupiah(maxVal)} (dikelompokkan)"
            } else {
                "Maks ${Formatters.compactRupiah(maxVal)}"
            },
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.ledgerColors.mutedText,
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
                .semantics { contentDescription = chartDescription },
        ) {
            val count = chartPoints.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.36f).coerceIn(1.5f, 22f)
            val gap = (barWidth * 0.25f).coerceIn(1f, 6f)
            val chartHeight = size.height - 2f

            drawLine(
                color = baselineColor,
                start = Offset(0f, chartHeight),
                end = Offset(size.width, chartHeight),
                strokeWidth = 2f,
            )

            chartPoints.forEachIndexed { idx, p ->
                val centerX = slotWidth * idx + slotWidth / 2f
                val incH = (p.incomeRupiah.toFloat() / maxVal.toFloat()) * (chartHeight - 4f)
                val expH = (p.expenseRupiah.toFloat() / maxVal.toFloat()) * (chartHeight - 4f)

                if (incH > 0f) {
                    drawRoundRect(
                        color = incomeColor,
                        topLeft = Offset(centerX - barWidth - gap / 2f, chartHeight - incH),
                        size = Size(barWidth, incH),
                        cornerRadius = CornerRadius(4f, 4f),
                    )
                }
                if (expH > 0f) {
                    drawRoundRect(
                        color = expenseColor,
                        topLeft = Offset(centerX + gap / 2f, chartHeight - expH),
                        size = Size(barWidth, expH),
                        cornerRadius = CornerRadius(4f, 4f),
                    )
                }
            }
        }

        val labelIndices = if (chartPoints.size <= 5) {
            chartPoints.indices.toList()
        } else {
            (0 until 5).map { i -> i * (chartPoints.size - 1) / 4 }.distinct()
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            labelIndices.forEach { i ->
                Text(
                    text = Formatters.formatShortDate(chartPoints[i].date),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.ledgerColors.mutedText,
                )
            }
        }
    }
}
