package com.example

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.GuardTab
import com.example.ui.GuardUiState
import com.example.ui.GuardViewModel
import com.example.ui.UiStrings
import com.example.ui.components.SafaShieldEmblem
import com.example.ui.screens.AdminPinGateScreen
import com.example.ui.screens.AdminSettingsScreen
import com.example.ui.screens.AllowlistScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FirstLaunchPinSetupScreen
import com.example.ui.screens.ProtectionsScreen
import com.example.ui.screens.RecoveryCodeModalDialog
import com.example.ui.stringsFor
import com.example.ui.theme.SafaGuardTheme

class MainActivity : ComponentActivity() {

    private val viewModel: GuardViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.refreshPermissionStatus()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            SafaGuardTheme(language = uiState.prefs.language) {
                SafaGuardRoot(
                    uiState = uiState,
                    viewModel = viewModel,
                    onOpenAccessibilitySettings = ::openAccessibilitySettings,
                    onOpenOverlaySettings = ::openOverlaySettings,
                    onRequestDeviceAdmin = ::requestDeviceAdmin
                )
            }
        }
    }

    private fun openAccessibilitySettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    private fun openOverlaySettings() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
    }

    private fun requestDeviceAdmin() {
        runCatching {
            val component = ComponentName(this, LockerDeviceAdminReceiver::class.java)
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component)
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    getString(R.string.device_admin_description)
                )
            }
            startActivity(intent)
        }
    }
}

private data class NavDestination(
    val tab: GuardTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SafaGuardRoot(
    uiState: GuardUiState,
    viewModel: GuardViewModel,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRequestDeviceAdmin: () -> Unit
) {
    val strings = stringsFor(uiState.prefs.language)
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusBannerMessage) {
        val message = uiState.statusBannerMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.dismissBanner()
        }
    }

    if (!uiState.prefs.isLoaded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    if (!uiState.prefs.isPinConfigured) {
        FirstLaunchPinSetupScreen(
            strings = strings,
            language = uiState.prefs.language,
            onLanguageChange = viewModel::setLanguage,
            onCreatePin = viewModel::completeInitialSetup,
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
        )
        return
    }

    if (!uiState.isAdminSessionUnlocked) {
        AdminPinGateScreen(
            strings = strings,
            language = uiState.prefs.language,
            lockoutUntilMillis = uiState.prefs.pinLockoutUntilMillis,
            onLanguageChange = viewModel::setLanguage,
            onVerifyPin = viewModel::verifyAdminPin,
            onResetWithRecovery = viewModel::resetPinWithRecovery,
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
        )
        return
    }

    // Back from secondary tabs returns to Overview dashboard
    BackHandler(enabled = uiState.currentTab != GuardTab.DASHBOARD) {
        viewModel.selectTab(GuardTab.DASHBOARD)
    }

    val destinations = remember(strings) {
        listOf(
            NavDestination(
                tab = GuardTab.DASHBOARD,
                label = strings.navDashboard,
                selectedIcon = Icons.Filled.Shield,
                unselectedIcon = Icons.Outlined.Shield,
                testTag = "nav_dashboard"
            ),
            NavDestination(
                tab = GuardTab.ALLOWLIST,
                label = strings.navAllowlist,
                selectedIcon = Icons.Filled.Apps,
                unselectedIcon = Icons.Outlined.Apps,
                testTag = "nav_allowlist"
            ),
            NavDestination(
                tab = GuardTab.PROTECTIONS,
                label = strings.navProtections,
                selectedIcon = Icons.Filled.Security,
                unselectedIcon = Icons.Outlined.Security,
                testTag = "nav_protections"
            ),
            NavDestination(
                tab = GuardTab.ADMIN,
                label = strings.navAdmin,
                selectedIcon = Icons.Filled.AdminPanelSettings,
                unselectedIcon = Icons.Outlined.AdminPanelSettings,
                testTag = "nav_admin"
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SafaShieldEmblem(size = 32.dp)
                            Column {
                                Text(
                                    text = strings.appTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = strings.appSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { viewModel.lockAdminSession() },
                            modifier = Modifier.testTag("lock_admin_session_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Lock Admin Session",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        destinations.forEach { dest ->
                            val selected = uiState.currentTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        destinations.forEach { dest ->
                            val selected = uiState.currentTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    TabContent(
                        uiState = uiState,
                        strings = strings,
                        viewModel = viewModel,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        onOpenOverlaySettings = onOpenOverlaySettings,
                        onRequestDeviceAdmin = onRequestDeviceAdmin,
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }

    val pendingRecoveryCode = uiState.freshlyGeneratedRecoveryCode
    if (pendingRecoveryCode != null) {
        RecoveryCodeModalDialog(
            code = pendingRecoveryCode,
            strings = strings,
            onAcknowledge = viewModel::acknowledgeRecoveryCode
        )
    }
}

@Composable
private fun TabContent(
    uiState: GuardUiState,
    strings: UiStrings,
    viewModel: GuardViewModel,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (uiState.currentTab) {
        GuardTab.DASHBOARD -> DashboardScreen(
            uiState = uiState,
            strings = strings,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onOpenOverlaySettings = onOpenOverlaySettings,
            onRequestDeviceAdmin = onRequestDeviceAdmin,
            onOpenAllowlistTab = { viewModel.selectTab(GuardTab.ALLOWLIST) },
            onResumeLockNow = { viewModel.setTimedUnlock(0) },
            onToggleGuardEnabled = viewModel::setGuardEnabled,
            onRefreshStatus = {
                viewModel.refreshPermissionStatus()
                viewModel.refreshInstalledApps()
            },
            modifier = modifier
        )

        GuardTab.ALLOWLIST -> AllowlistScreen(
            uiState = uiState,
            strings = strings,
            onSearchChange = viewModel::setSearchQuery,
            onFilterChange = viewModel::setFilterMode,
            onToggleApp = viewModel::toggleAppAllowed,
            onApplyStarter = viewModel::applyStarterAllowlist,
            onLockAll = viewModel::lockAllApps,
            modifier = modifier
        )

        GuardTab.PROTECTIONS -> ProtectionsScreen(
            uiState = uiState,
            strings = strings,
            onAutoLockNewAppsChange = viewModel::setAutoLockNewApps,
            onAllowBasicSettingsChange = viewModel::setAllowBasicSettings,
            onBlockStoreInstallerChange = viewModel::setBlockInstallersAndStore,
            onAllowEmergencyChange = viewModel::setAllowEmergencyAndDialer,
            onGuardEnabledChange = viewModel::setGuardEnabled,
            onTimedUnlock = viewModel::setTimedUnlock,
            modifier = modifier
        )

        GuardTab.ADMIN -> AdminSettingsScreen(
            uiState = uiState,
            strings = strings,
            onLanguageChange = viewModel::setLanguage,
            onChangePin = viewModel::changePin,
            onRotateRecoveryCode = viewModel::rotateRecoveryCode,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onOpenOverlaySettings = onOpenOverlaySettings,
            onRequestDeviceAdmin = onRequestDeviceAdmin,
            modifier = modifier
        )
    }
}
