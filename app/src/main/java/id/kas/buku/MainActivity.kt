package id.kas.buku

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.kas.buku.ui.icons.AppIcons
import id.kas.buku.ui.screens.CashierScreen
import id.kas.buku.ui.screens.HistoryScreen
import id.kas.buku.ui.screens.ReportScreen
import id.kas.buku.ui.screens.SettingsScreen
import id.kas.buku.ui.theme.BukuKasTheme
import id.kas.buku.ui.theme.ledgerColors
import id.kas.buku.ui.viewmodels.CashierViewModel
import id.kas.buku.ui.viewmodels.HistoryViewModel
import id.kas.buku.ui.viewmodels.ReportViewModel
import id.kas.buku.ui.viewmodels.SettingsViewModel

private enum class AppTab(val label: String, val icon: ImageVector) {
    CASHIER("Kasir", AppIcons.Cashier),
    HISTORY("Riwayat", AppIcons.History),
    REPORT("Rekap", AppIcons.Report),
    SETTINGS("Pengaturan", AppIcons.Settings),
}

private class AppViewModelFactory(private val app: BukuKasApp) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(CashierViewModel::class.java) ->
            CashierViewModel(app.database.serviceDao(), app.database.transactionDao()) as T
        modelClass.isAssignableFrom(HistoryViewModel::class.java) ->
            HistoryViewModel(app.database.transactionDao()) as T
        modelClass.isAssignableFrom(ReportViewModel::class.java) ->
            ReportViewModel(app.database.transactionDao()) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
            SettingsViewModel(app.database, app.shopPrefs, app.backupStorage) as T
        else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as BukuKasApp
        val factory = AppViewModelFactory(app)

        setContent {
            BukuKasTheme {
                BukuKasRoot(app = app, factory = factory)
            }
        }
    }
}

@Composable
private fun BukuKasRoot(
    app: BukuKasApp,
    factory: ViewModelProvider.Factory,
) {
    var currentTab by rememberSaveable { mutableStateOf(AppTab.CASHIER) }
    val profile by app.shopPrefs.profile.collectAsStateWithLifecycle()

    val cashierVm: CashierViewModel = viewModel(factory = factory)
    val historyVm: HistoryViewModel = viewModel(factory = factory)
    val reportVm: ReportViewModel = viewModel(factory = factory)
    val settingsVm: SettingsViewModel = viewModel(factory = factory)
    val stateHolder = rememberSaveableStateHolder()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                HorizontalDivider(color = MaterialTheme.ledgerColors.hairline)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = tab == currentTab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.ledgerColors.mutedText,
                                unselectedTextColor = MaterialTheme.ledgerColors.mutedText,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        Crossfade(
            targetState = currentTab,
            animationSpec = tween(durationMillis = 120),
            label = "tabCrossfade",
        ) { tab ->
            stateHolder.SaveableStateProvider(tab.name) {
                when (tab) {
                    AppTab.CASHIER -> CashierScreen(
                        viewModel = cashierVm,
                        shopProfile = profile,
                        modifier = contentModifier,
                    )
                    AppTab.HISTORY -> HistoryScreen(
                        viewModel = historyVm,
                        shopProfile = profile,
                        modifier = contentModifier,
                    )
                    AppTab.REPORT -> ReportScreen(
                        viewModel = reportVm,
                        modifier = contentModifier,
                    )
                    AppTab.SETTINGS -> SettingsScreen(
                        viewModel = settingsVm,
                        modifier = contentModifier,
                    )
                }
            }
        }
    }
}
