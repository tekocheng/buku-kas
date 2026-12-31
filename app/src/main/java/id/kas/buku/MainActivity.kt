package id.kas.buku

import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.kas.buku.cloud.DriveSyncScheduler
import id.kas.buku.ui.icons.AppIcons
import id.kas.buku.ui.screens.CashierScreen
import id.kas.buku.ui.screens.HistoryScreen
import id.kas.buku.ui.screens.ReportScreen
import id.kas.buku.ui.screens.SettingsScreen
import id.kas.buku.ui.screens.SetupWizardScreen
import id.kas.buku.ui.theme.BukuKasTheme
import id.kas.buku.ui.theme.ledgerColors
import id.kas.buku.ui.viewmodels.CashierViewModel
import id.kas.buku.ui.viewmodels.HistoryViewModel
import id.kas.buku.ui.viewmodels.ReportViewModel
import id.kas.buku.ui.viewmodels.SettingsViewModel
import id.kas.buku.updater.AppUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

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
            CashierViewModel(app.database.serviceDao(), app.database.transactionDao(), app::markCloudDirty) as T
        modelClass.isAssignableFrom(HistoryViewModel::class.java) ->
            HistoryViewModel(app.database.transactionDao(), app::markCloudDirty) as T
        modelClass.isAssignableFrom(ReportViewModel::class.java) ->
            ReportViewModel(app.database.transactionDao()) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) -> {
            val currentVersion = AppUpdater.currentVersionName(app)
            SettingsViewModel(
                database = app.database,
                shopPrefs = app.shopPrefs,
                backupStorage = app.backupStorage,
                onDataChanged = app::markCloudDirty,
                onClearCloudDirty = app::clearCloudDirty,
                onScheduleDriveSync = { DriveSyncScheduler.scheduleDailySync(app) },
                onEnqueueFollowUpSync = { DriveSyncScheduler.enqueueDebouncedSync(app, followUp = true) },
                onCancelDriveSync = { DriveSyncScheduler.cancelAll(app) },
                currentVersion = currentVersion,
                onCheckUpdate = { AppUpdater.checkForUpdate(currentVersion) },
                onDownloadUpdate = { info, onProgress -> AppUpdater.downloadAndVerifyApk(app, info, onProgress) },
                onUpdateFound = app::updateAvailableCache,
                onReopenSetupWizard = app::reopenSetupWizard,
                availableUpdateFlow = app.availableUpdate,
            ) as T
        }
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
                BukuKasRoot(app = app, factory = factory, onExit = ::finish)
            }
        }
    }
}

@Composable
private fun BukuKasRoot(
    app: BukuKasApp,
    factory: ViewModelProvider.Factory,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile by app.shopPrefs.profile.collectAsStateWithLifecycle()
    val availableUpdate by app.availableUpdate.collectAsStateWithLifecycle()

    var setupChecked by remember { mutableStateOf(profile.setupCompleted) }
    var sawMainScreen by remember { mutableStateOf(profile.setupCompleted) }
    var wizardSaving by remember { mutableStateOf(false) }
    var wizardError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        app.markSetupCompletedIfExistingUser()
        setupChecked = true
    }

    LaunchedEffect(profile.setupCompleted, setupChecked) {
        if (setupChecked && profile.setupCompleted) {
            sawMainScreen = true
        }
    }

    if (!setupChecked) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    if (!profile.setupCompleted) {
        SetupWizardScreen(
            initialShopName = profile.shopName,
            initialAddress = profile.address,
            initialPhone = profile.phone,
            initialPaperWidthMm = profile.paperWidthMm,
            isReopening = sawMainScreen,
            isSaving = wizardSaving,
            errorMessage = wizardError,
            onSkip = { app.skipSetup() },
            onFinish = { shopName, address, phone, template, paperWidthMm, replacePresets ->
                if (wizardSaving) return@SetupWizardScreen
                wizardSaving = true
                wizardError = null
                scope.launch {
                    try {
                        app.completeSetup(shopName, address, phone, template, paperWidthMm, replacePresets)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        wizardError = e.message ?: "Gagal menyimpan pengaturan awal."
                    } finally {
                        wizardSaving = false
                    }
                }
            },
        )
        return
    }

    LaunchedEffect(Unit) {
        app.checkUpdateIfDue()
    }

    val tabs = AppTab.entries
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    var lastBackPressMs by remember { mutableLongStateOf(0L) }

    val cashierVm: CashierViewModel = viewModel(factory = factory)
    val historyVm: HistoryViewModel = viewModel(factory = factory)
    val reportVm: ReportViewModel = viewModel(factory = factory)
    val settingsVm: SettingsViewModel = viewModel(factory = factory)
    val stateHolder = rememberSaveableStateHolder()

    BackHandler {
        if (pagerState.currentPage != 0) {
            lastBackPressMs = 0L
            scope.launch { pagerState.animateScrollToPage(0) }
        } else {
            val now = SystemClock.elapsedRealtime()
            if (now - lastBackPressMs < 2_000L) {
                onExit()
            } else {
                lastBackPressMs = now
                Toast.makeText(context, "Tekan kembali sekali lagi untuk keluar", Toast.LENGTH_SHORT).show()
            }
        }
    }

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
                    tabs.forEachIndexed { index, tab ->
                        val selected = pagerState.currentPage == index
                        val showUpdateDot = tab == AppTab.SETTINGS && availableUpdate != null
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (pagerState.currentPage != index) {
                                    scope.launch { pagerState.animateScrollToPage(index) }
                                }
                            },
                            icon = {
                                if (showUpdateDot) {
                                    BadgedBox(
                                        badge = { Badge(containerColor = MaterialTheme.colorScheme.primary) },
                                    ) {
                                        Icon(imageVector = tab.icon, contentDescription = null)
                                    }
                                } else {
                                    Icon(imageVector = tab.icon, contentDescription = null)
                                }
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
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 0,
            key = { tabs[it].name },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) { page ->
            val tab = tabs[page]
            stateHolder.SaveableStateProvider(tab.name) {
                when (tab) {
                    AppTab.CASHIER -> CashierScreen(viewModel = cashierVm, shopProfile = profile)
                    AppTab.HISTORY -> HistoryScreen(viewModel = historyVm, shopProfile = profile)
                    AppTab.REPORT -> ReportScreen(viewModel = reportVm)
                    AppTab.SETTINGS -> SettingsScreen(viewModel = settingsVm)
                }
            }
        }
    }
}
