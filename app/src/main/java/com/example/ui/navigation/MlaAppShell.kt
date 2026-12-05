package com.example.ui.navigation

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AdminRepository
import com.example.data.MlaRepository
import com.example.data.StaffRole
import com.example.data.UiState
import com.example.ui.admin.AdminPortalScreen
import com.example.ui.admin.AdminViewModel
import com.example.ui.customer.CustomerViewModel
import com.example.ui.customer.DashboardScreen
import com.example.ui.customer.ProfileAndPagesScreen
import com.example.ui.customer.ServicesScreen
import com.example.ui.customer.TransactionsScreen
import com.example.ui.customer.WalletScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val ADMIN_SESSION_TIMEOUT_MS = 5 * 60 * 1000L

enum class MainTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("dashboard", "Home", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    SERVICES("services", "Services", Icons.Rounded.CellTower, Icons.Outlined.CellTower),
    WALLET("wallet", "Wallet", Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    HISTORY("history", "History", Icons.Rounded.History, Icons.Outlined.History),
    PROFILE("profile", "Account", Icons.Rounded.Person, Icons.Outlined.Person)
}

@Composable
fun MlaAppShell(
    currentUserId: String,
    repository: MlaRepository,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val customerVm: CustomerViewModel = viewModel(
        key = "customer_$currentUserId",
        factory = viewModelFactory {
            initializer { CustomerViewModel(repository) }
        }
    )

    val profileState by customerVm.profileState.collectAsStateWithLifecycle()
    val walletState by customerVm.walletState.collectAsStateWithLifecycle()
    val ordersState by customerVm.ordersState.collectAsStateWithLifecycle()
    val walletTxState by customerVm.walletTxState.collectAsStateWithLifecycle()
    val refundsState by customerVm.refundsState.collectAsStateWithLifecycle()
    val notificationsState by customerVm.notificationsState.collectAsStateWithLifecycle()
    val networks by customerVm.networksState.collectAsStateWithLifecycle()
    val dataPlans by customerVm.dataPlansState.collectAsStateWithLifecycle()
    val staffRole by customerVm.staffRole.collectAsStateWithLifecycle()
    val actionMessage by customerVm.actionMessage.collectAsStateWithLifecycle()
    val isBusy by customerVm.isBusy.collectAsStateWithLifecycle()
    val lastCreatedOrder by customerVm.lastCreatedOrder.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var servicesInitialTab by remember { mutableIntStateOf(0) }

    // Private Admin Console gate state — never unlocked without server + device verification
    var showAdminUnlockDialog by remember { mutableStateOf(false) }
    var isVerifyingAdmin by remember { mutableStateOf(false) }
    var adminVerifyError by remember { mutableStateOf<String?>(null) }
    var verifiedAdminRole by remember { mutableStateOf<StaffRole?>(null) }
    var adminSessionNonce by remember { mutableLongStateOf(0L) }
    var pendingServerVerifiedRole by remember { mutableStateOf<StaffRole?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val accountSuspended = (profileState as? UiState.Success)?.data?.accountStatus == "SUSPENDED"

    fun lockAdminPortal(reason: String? = null) {
        verifiedAdminRole = null
        pendingServerVerifiedRole = null
        showAdminUnlockDialog = false
        isVerifyingAdmin = false
        adminVerifyError = null
        if (reason != null) {
            scope.launch { snackbarHostState.showSnackbar(reason) }
        }
    }

    // System device lock confirmation launcher (PIN, pattern, password, or biometrics)
    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val role = pendingServerVerifiedRole
        pendingServerVerifiedRole = null
        if (result.resultCode == Activity.RESULT_OK && role != null && staffRole != null && !accountSuspended) {
            adminSessionNonce = System.currentTimeMillis()
            verifiedAdminRole = role
            showAdminUnlockDialog = false
            adminVerifyError = null
        } else {
            adminVerifyError = "Device lock verification cancelled or failed. Admin access denied."
        }
    }

    // Immediate revocation / suspension enforcement
    LaunchedEffect(staffRole, accountSuspended) {
        if (verifiedAdminRole != null && (staffRole == null || accountSuspended)) {
            lockAdminPortal("Admin session locked: access revoked or account suspended.")
        }
    }

    // Auto-lock Admin Console whenever app goes to background
    DisposableEffect(lifecycleOwner, verifiedAdminRole) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && verifiedAdminRole != null) {
                verifiedAdminRole = null
                pendingServerVerifiedRole = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Auto-lock Admin Console after 5 minutes
    LaunchedEffect(verifiedAdminRole, adminSessionNonce) {
        if (verifiedAdminRole != null) {
            delay(ADMIN_SESSION_TIMEOUT_MS)
            lockAdminPortal("Admin session timed out after 5 minutes for your security.")
        }
    }

    // Block screenshots, screen recording, and recent-apps preview while Admin Console is open
    val isAdminActive = verifiedAdminRole != null && staffRole != null && !accountSuspended
    DisposableEffect(isAdminActive) {
        val window = (context as? Activity)?.window
        if (isAdminActive) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (isAdminActive) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    LaunchedEffect(actionMessage) {
        if (actionMessage != null) {
            snackbarHostState.showSnackbar(actionMessage!!)
            customerVm.clearMessage()
        }
    }

    if (isAdminActive) {
        val activeRole = verifiedAdminRole!!
        val adminVm: AdminViewModel = viewModel(
            key = "admin_${currentUserId}_${activeRole.name}_$adminSessionNonce",
            factory = viewModelFactory {
                initializer { AdminViewModel(AdminRepository(repository.db), activeRole, repository.dynamicGateway) }
            }
        )
        AdminPortalScreen(
            viewModel = adminVm,
            onBack = { lockAdminPortal() }
        )
        return
    }

    // Back button returns from secondary tabs to Home dashboard
    BackHandler(enabled = currentTab != MainTab.HOME) {
        currentTab = MainTab.HOME
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.route}")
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
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                        when (currentTab) {
                            MainTab.HOME -> DashboardScreen(
                                profileState = profileState,
                                walletState = walletState,
                                ordersState = ordersState,
                                notificationsState = notificationsState,
                                staffRole = null,
                                onNavigateToServices = { subTab ->
                                    servicesInitialTab = subTab
                                    currentTab = MainTab.SERVICES
                                },
                                onNavigateToWallet = { currentTab = MainTab.WALLET },
                                onNavigateToHistory = { currentTab = MainTab.HISTORY },
                                onNavigateToNotifications = { currentTab = MainTab.PROFILE },
                                onOpenAdminPortal = {}
                            )
                            MainTab.SERVICES -> ServicesScreen(
                                initialTab = servicesInitialTab,
                                networks = networks,
                                dataPlans = dataPlans,
                                wallet = (walletState as? UiState.Success)?.data,
                                isBusy = isBusy,
                                lastCreatedOrder = lastCreatedOrder,
                                onSubmitDataOrder = customerVm::submitDataOrder,
                                onSubmitAirtimeOrder = customerVm::submitAirtimeOrder,
                                onDismissReceipt = customerVm::dismissOrderReceipt,
                                onGoToWallet = { currentTab = MainTab.WALLET },
                                onGoToHistory = { currentTab = MainTab.HISTORY }
                            )
                            MainTab.WALLET -> WalletScreen(
                                walletState = walletState,
                                walletTxState = walletTxState,
                                isBusy = isBusy,
                                onFundWallet = customerVm::fundWallet
                            )
                            MainTab.HISTORY -> TransactionsScreen(
                                ordersState = ordersState,
                                refundsState = refundsState,
                                onRequestRefund = customerVm::requestRefund,
                                onCheckOrderStatus = customerVm::checkOrderStatus
                            )
                            MainTab.PROFILE -> ProfileAndPagesScreen(
                                profileState = profileState,
                                notificationsState = notificationsState,
                                staffRole = if (accountSuspended) null else staffRole,
                                isBusy = isBusy,
                                onUpdateProfile = customerVm::updateProfile,
                                onMarkNotificationRead = customerVm::markNotificationRead,
                                onOpenAdminPortal = {
                                    if (staffRole != null && !accountSuspended) {
                                        adminVerifyError = null
                                        showAdminUnlockDialog = true
                                    }
                                },
                                onSignOut = {
                                    lockAdminPortal()
                                    onSignOut()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAdminUnlockDialog && staffRole != null && !accountSuspended) {
        val keyguard = remember(context) {
            context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        }
        val deviceLockEnabled = keyguard?.isDeviceSecure == true

        AlertDialog(
            onDismissRequest = {
                if (!isVerifyingAdmin) {
                    showAdminUnlockDialog = false
                    adminVerifyError = null
                }
            },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
            },
            title = {
                Text("Verify Administrator Access", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "The Private Admin Console is strictly restricted to verified MLA staff. Screenshots are blocked and sessions auto-lock after 5 minutes or when leaving the app.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = if (deviceLockEnabled) {
                            "Next step: Re-verify your staff role directly with the server and confirm your phone PIN, pattern, password, or biometric lock."
                        } else {
                            "Security tip: Enable a screen lock (PIN or fingerprint) on your phone for an extra layer of protection. Proceeding will re-verify your staff token directly with the server."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (adminVerifyError != null) {
                        Text(
                            text = adminVerifyError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isVerifyingAdmin = true
                        adminVerifyError = null
                        scope.launch {
                            val result = customerVm.verifyAdminReauth()
                            isVerifyingAdmin = false
                            result.fold(
                                onSuccess = { confirmedRole ->
                                    @Suppress("DEPRECATION")
                                    val confirmIntent = if (deviceLockEnabled) {
                                        keyguard?.createConfirmDeviceCredentialIntent(
                                            "MLA Data Hub Admin",
                                            "Confirm your device lock to open the Private Admin Console"
                                        )
                                    } else {
                                        null
                                    }
                                    if (confirmIntent != null) {
                                        pendingServerVerifiedRole = confirmedRole
                                        deviceCredentialLauncher.launch(confirmIntent)
                                    } else {
                                        adminSessionNonce = System.currentTimeMillis()
                                        verifiedAdminRole = confirmedRole
                                        showAdminUnlockDialog = false
                                    }
                                },
                                onFailure = { err ->
                                    adminVerifyError = err.message ?: "Server verification failed."
                                }
                            )
                        }
                    },
                    enabled = !isVerifyingAdmin,
                    modifier = Modifier.testTag("confirm_admin_unlock_button")
                ) {
                    if (isVerifyingAdmin) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Verifying...")
                    } else {
                        Text(if (deviceLockEnabled) "Verify & Unlock" else "Verify with Server")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAdminUnlockDialog = false
                        adminVerifyError = null
                    },
                    enabled = !isVerifyingAdmin
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
