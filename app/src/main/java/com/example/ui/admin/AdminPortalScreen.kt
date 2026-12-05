package com.example.ui.admin

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MlaFormatters
import com.example.data.OrderDoc
import com.example.data.TxStatus
import com.example.data.UserProfile
import com.example.data.WalletDoc
import com.example.ui.components.BarDatum
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.NetworkBadge
import com.example.ui.components.SimpleFinancialBarChart
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MlaElectricGreen
import com.example.ui.theme.MlaNavyDeep
import com.example.ui.theme.MlaTealAccent
import com.example.ui.theme.StatusFailed
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusRefunded
import com.example.ui.theme.StatusSuccess
import java.util.Locale

private val adminTabs = listOf(
    "Overview",
    "Orders",
    "Customers",
    "Data Plans",
    "Networks & APIs",
    "Payments & Refunds",
    "Staff RBAC",
    "Audit Logs"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPortalScreen(
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val message by viewModel.message.collectAsStateWithLifecycle()

    val users by viewModel.users.collectAsStateWithLifecycle()
    val wallets by viewModel.wallets.collectAsStateWithLifecycle()
    val orders by viewModel.orders.collectAsStateWithLifecycle()
    val dataPlans by viewModel.dataPlans.collectAsStateWithLifecycle()
    val networks by viewModel.networks.collectAsStateWithLifecycle()
    val refunds by viewModel.refunds.collectAsStateWithLifecycle()
    val paymentRecords by viewModel.paymentRecords.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val staffList by viewModel.staffList.collectAsStateWithLifecycle()
    val adminLogs by viewModel.adminLogs.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var includeDemoInReport by remember { mutableStateOf(true) }
    var editingOrder by remember { mutableStateOf<OrderDoc?>(null) }

    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message!!)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MlaNavyDeep,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = MlaElectricGreen
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to app")
                    }
                },
                title = {
                    Column {
                        Text("Private Admin Console", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${viewModel.staffRole.label} • Protected • Auto-locks",
                            style = MaterialTheme.typography.labelSmall,
                            color = MlaElectricGreen
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val csv = viewModel.exportOrdersCsv()
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_SUBJECT, "MLA Data Hub Financial Report CSV")
                                putExtra(Intent.EXTRA_TEXT, csv)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Export Orders CSV"))
                        },
                        modifier = Modifier.testTag("admin_export_csv_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = "Export CSV report")
                    }
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("admin_lock_button")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Lock and exit Admin Console")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                adminTabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label) },
                        modifier = Modifier.testTag("admin_tab_$idx")
                    )
                }
            }

            when (selectedTab) {
                0 -> AdminOverviewTab(
                    usersCount = users.size,
                    summary = viewModel.computeSummary(orders, includeDemoInReport),
                    includeDemo = includeDemoInReport,
                    onToggleDemo = { includeDemoInReport = it }
                )
                1 -> AdminOrdersTab(
                    orders = orders,
                    canEdit = viewModel.canManageCatalogAndFinance,
                    onSelectOrder = { editingOrder = it }
                )
                2 -> AdminCustomersTab(
                    users = users,
                    wallets = wallets,
                    canEdit = viewModel.canManageCatalogAndFinance,
                    onToggleUserStatus = viewModel::toggleUserStatus,
                    onToggleWalletLock = viewModel::toggleWalletLock
                )
                3 -> AdminDataPlansTab(
                    plans = dataPlans,
                    canEdit = viewModel.canManageCatalogAndFinance,
                    onSavePlan = viewModel::saveDataPlan
                )
                4 -> {
                    val isCheckingServer by viewModel.isCheckingServer.collectAsStateWithLifecycle()
                    val lastHealth by viewModel.lastHealthResult.collectAsStateWithLifecycle()
                    AdminNetworksAndProvidersTab(
                        networks = networks,
                        providers = providers,
                        canEdit = viewModel.canManageCatalogAndFinance,
                        isCheckingServer = isCheckingServer,
                        lastHealthResult = lastHealth,
                        onTestServerConnection = viewModel::testServerConnection,
                        onUpdateNetwork = viewModel::updateNetwork,
                        onUpdateProvider = viewModel::updateProvider
                    )
                }
                5 -> AdminRefundsTab(
                    refunds = refunds,
                    paymentRecords = paymentRecords,
                    canEdit = viewModel.canManageCatalogAndFinance,
                    onProcessRefund = viewModel::processRefund,
                    onVerifyPayment = viewModel::verifyPaymentRecord
                )
                6 -> AdminStaffRbacTab(
                    staffList = staffList,
                    isSuperAdmin = viewModel.isSuperAdmin,
                    onAssignRole = viewModel::assignStaffRole
                )
                7 -> AdminAuditLogsTab(logs = adminLogs)
            }
        }
    }

    if (editingOrder != null) {
        val ord = editingOrder!!
        var chosenStatus by remember(ord.id) { mutableStateOf(TxStatus.fromRaw(ord.status)) }
        var providerRef by remember(ord.id) { mutableStateOf(ord.providerRef ?: "") }
        var note by remember(ord.id) { mutableStateOf(ord.statusMessage) }

        AlertDialog(
            onDismissRequest = { editingOrder = null },
            title = { Text("Update Order Status", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${ord.reference} • ${ord.planName} (${ord.phoneNumber})",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                    )
                    Text(
                        text = "Sell: ${MlaFormatters.formatNaira(ord.sellingPriceKobo)} | Cost: ${MlaFormatters.formatNaira(ord.providerCostKobo)} | Profit: ${MlaFormatters.formatNaira(ord.profitKobo)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TxStatus.entries.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { st ->
                                    FilterChip(
                                        selected = chosenStatus == st,
                                        onClick = { chosenStatus = st },
                                        label = { Text(st.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = providerRef,
                        onValueChange = { providerRef = it.take(100) },
                        label = { Text("Provider Delivery Reference") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(240) },
                        label = { Text("Status Note") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateOrderStatus(ord, chosenStatus, providerRef.ifBlank { null }, note)
                        editingOrder = null
                    },
                    enabled = ord.status != TxStatus.REFUNDED.name
                ) { Text("Save Status") }
            },
            dismissButton = {
                TextButton(onClick = { editingOrder = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AdminOverviewTab(
    usersCount: Int,
    summary: FinancialSummary,
    includeDemo: Boolean,
    onToggleDemo: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Include DEMO Sandbox Orders", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Profit = Actual Selling Price − Provider Cost",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = includeDemo, onCheckedChange = onToggleDemo)
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiMetricCard(
                    label = "Customers",
                    value = usersCount.toString(),
                    icon = Icons.Rounded.Groups,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    label = "Transactions",
                    value = summary.totalOrders.toString(),
                    icon = Icons.Rounded.ReceiptLong,
                    accentColor = MlaTealAccent,
                    subtitle = String.format(Locale.US, "%.1f%% success", summary.successRatePercent),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiMetricCard(
                    label = "Total Revenue",
                    value = MlaFormatters.formatNairaWhole(summary.totalRevenueKobo),
                    icon = Icons.Rounded.Payments,
                    accentColor = StatusSuccess,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    label = "Gross Profit",
                    value = MlaFormatters.formatNairaWhole(summary.grossProfitKobo),
                    icon = Icons.Rounded.TrendingUp,
                    accentColor = MlaElectricGreen,
                    subtitle = "Cost: ${MlaFormatters.formatNairaWhole(summary.totalProviderCostKobo)}",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiMetricCard(
                    label = "Pending Orders",
                    value = summary.pendingOrders.toString(),
                    icon = Icons.Rounded.Schedule,
                    accentColor = StatusPending,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    label = "Failed Orders",
                    value = summary.failedOrders.toString(),
                    icon = Icons.Rounded.ErrorOutline,
                    accentColor = StatusFailed,
                    subtitle = "Refunds: ${MlaFormatters.formatNairaWhole(summary.totalRefundedKobo)}",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Financial Breakdown Bar Chart
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Revenue vs Cost vs Profit (₦)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    SimpleFinancialBarChart(
                        items = listOf(
                            BarDatum("Revenue", (summary.totalRevenueKobo / 100f), StatusSuccess),
                            BarDatum("Cost", (summary.totalProviderCostKobo / 100f), MlaTealAccent),
                            BarDatum("Profit", (summary.grossProfitKobo / 100f).coerceAtLeast(0f), MlaElectricGreen),
                            BarDatum("Refunds", (summary.totalRefundedKobo / 100f), StatusRefunded)
                        )
                    )
                }
            }
        }

        // Period Sales Summary (Daily / Weekly / Monthly)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Confirmed Sales by Period", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    PeriodRow("Daily Sales (24h)", MlaFormatters.formatNaira(summary.dailySalesKobo))
                    PeriodRow("Weekly Sales (7d)", MlaFormatters.formatNaira(summary.weeklySalesKobo))
                    PeriodRow("Monthly Sales (30d)", MlaFormatters.formatNaira(summary.monthlySalesKobo))
                    PeriodRow("Successful Orders", "${summary.successfulOrders} of ${summary.totalOrders}")
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun PeriodRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun AdminOrdersTab(
    orders: List<OrderDoc>,
    canEdit: Boolean,
    onSelectOrder: (OrderDoc) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (orders.isEmpty()) {
            item { EmptyStateCard("No orders recorded", "Customer data and airtime orders will appear here.") }
        } else {
            items(orders, key = { it.id }) { ord ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NetworkBadge(ord.networkCode, size = 34.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ord.planName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${ord.phoneNumber} • ${ord.reference}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(ord.status, demoTag = ord.demoOrder)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Sell ${MlaFormatters.formatNairaWhole(ord.sellingPriceKobo)} • Profit ${MlaFormatters.formatNairaWhole(ord.profitKobo)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.secondary
                            )
                            if (canEdit && ord.status != TxStatus.REFUNDED.name) {
                                OutlinedButton(
                                    onClick = { onSelectOrder(ord) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Review", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminCustomersTab(
    users: List<UserProfile>,
    wallets: List<WalletDoc>,
    canEdit: Boolean,
    onToggleUserStatus: (UserProfile) -> Unit,
    onToggleWalletLock: (WalletDoc) -> Unit
) {
    val walletByUid = remember(wallets) { wallets.associateBy { it.userId } }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (users.isEmpty()) {
            item { EmptyStateCard("No customers yet", "Registered Google Sign-In users appear here.") }
        } else {
            items(users, key = { it.userId }) { user ->
                val wallet = walletByUid[user.userId]
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(user.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (user.phoneNumber.isNotBlank()) {
                                    Text(user.phoneNumber, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono))
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (user.accountStatus == "ACTIVE") StatusSuccess.copy(alpha = 0.14f) else StatusFailed.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = user.accountStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (user.accountStatus == "ACTIVE") StatusSuccess else StatusFailed,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (wallet != null) {
                            Text(
                                text = "NGN: ${MlaFormatters.formatNaira(wallet.balanceKobo)} • DEMO: ${MlaFormatters.formatNaira(wallet.demoBalanceKobo)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (canEdit) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onToggleUserStatus(user) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, null, Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (user.accountStatus == "ACTIVE") "Suspend" else "Activate",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                if (wallet != null) {
                                    OutlinedButton(
                                        onClick = { onToggleWalletLock(wallet) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (wallet.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (wallet.locked) "Unlock Wallet" else "Lock Wallet",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
