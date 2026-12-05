package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AdminLogDoc
import com.example.data.AdminRoleDoc
import com.example.data.DataPlanDoc
import com.example.data.MlaFormatters
import com.example.data.NetworkDoc
import com.example.data.RefundDoc
import com.example.data.StaffRole
import com.example.data.VtuProviderDoc
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NetworkBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MlaElectricGreen
import com.example.ui.theme.MlaNavyDeep
import com.example.ui.theme.StatusFailed
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusSuccess

@Composable
fun AdminDataPlansTab(
    plans: List<DataPlanDoc>,
    canEdit: Boolean,
    onSavePlan: (
        existingId: String?,
        networkCode: String,
        planCode: String,
        name: String,
        dataVolume: String,
        validity: String,
        planType: String,
        providerCostNaira: Long,
        sellingPriceNaira: Long,
        active: Boolean
    ) -> Unit
) {
    var editingPlan by remember { mutableStateOf<DataPlanDoc?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (canEdit) {
            item {
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MlaElectricGreen, contentColor = MlaNavyDeep)
                ) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add New Data Plan", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (plans.isEmpty()) {
            item { EmptyStateCard("No data plans found", "Add plans or wait for initial catalog seed.") }
        } else {
            items(plans, key = { it.id }) { plan ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NetworkBadge(plan.networkCode, size = 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${plan.name} ${if (!plan.active) "(INACTIVE)" else ""}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${plan.planCode} • ${plan.planType} • ${plan.validity}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Cost ${MlaFormatters.formatNairaWhole(plan.providerCostKobo)} → Sell ${MlaFormatters.formatNairaWhole(plan.sellingPriceKobo)} (Profit ${MlaFormatters.formatNairaWhole(plan.profitKobo)})",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = if (plan.profitKobo >= 0) StatusSuccess else StatusFailed
                            )
                        }
                        if (canEdit) {
                            IconButton(onClick = { editingPlan = plan }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit plan")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingPlan != null) {
        DataPlanEditorDialog(
            initial = editingPlan,
            onDismiss = {
                showCreateDialog = false
                editingPlan = null
            },
            onSave = { net, code, name, vol, valStr, type, cost, sell, active ->
                onSavePlan(editingPlan?.id, net, code, name, vol, valStr, type, cost, sell, active)
                showCreateDialog = false
                editingPlan = null
            }
        )
    }
}

@Composable
private fun DataPlanEditorDialog(
    initial: DataPlanDoc?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, Long, Long, Boolean) -> Unit
) {
    var network by remember { mutableStateOf(initial?.networkCode ?: "MTN") }
    var planCode by remember { mutableStateOf(initial?.planCode ?: "") }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var volume by remember { mutableStateOf(initial?.dataVolume ?: "1GB") }
    var validity by remember { mutableStateOf(initial?.validity ?: "30 Days") }
    var planType by remember { mutableStateOf(initial?.planType ?: "SME") }
    var costText by remember { mutableStateOf(((initial?.providerCostKobo ?: 25000L) / 100L).toString()) }
    var sellText by remember { mutableStateOf(((initial?.sellingPriceKobo ?: 30000L) / 100L).toString()) }
    var active by remember { mutableStateOf(initial?.active ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Data Plan" else "Edit Data Plan", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("MTN", "AIRTEL", "GLO", "9MOBILE").forEach { net ->
                        FilterChip(
                            selected = network == net,
                            onClick = { network = net },
                            label = { Text(if (net == "9MOBILE") "9MB" else net, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(value = planCode, onValueChange = { planCode = it.take(60) }, label = { Text("Plan Code") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it.take(100) }, label = { Text("Display Name") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = volume, onValueChange = { volume = it.take(40) }, label = { Text("Volume") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = validity, onValueChange = { validity = it.take(40) }, label = { Text("Validity") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("SME", "CORPORATE", "GIFTING").forEach { t ->
                        FilterChip(selected = planType == t, onClick = { planType = t }, label = { Text(t, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it.filter(Char::isDigit).take(7) },
                        label = { Text("Cost (₦)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellText,
                        onValueChange = { sellText = it.filter(Char::isDigit).take(7) },
                        label = { Text("Sell (₦)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                val margin = (sellText.toLongOrNull() ?: 0L) - (costText.toLongOrNull() ?: 0L)
                Text(
                    text = "Margin: ₦$margin per order",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = if (margin >= 0) StatusSuccess else StatusFailed
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Plan Active", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        network, planCode, name, volume, validity, planType,
                        costText.toLongOrNull() ?: 0L, sellText.toLongOrNull() ?: 0L, active
                    )
                },
                enabled = name.trim().length >= 2 && planCode.isNotBlank() && (sellText.toLongOrNull() ?: 0L) > 0L
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AdminNetworksAndProvidersTab(
    networks: List<NetworkDoc>,
    providers: List<VtuProviderDoc>,
    canEdit: Boolean,
    isCheckingServer: Boolean = false,
    lastHealthResult: com.example.data.ServerHealthResult? = null,
    onTestServerConnection: (String) -> Unit = {},
    onUpdateNetwork: (NetworkDoc, Boolean, Boolean, Boolean) -> Unit,
    onUpdateProvider: (VtuProviderDoc, String, String, String) -> Unit
) {
    var editingProvider by remember { mutableStateOf<VtuProviderDoc?>(null) }
    val primaryProvider = providers.firstOrNull { it.id == "vtu_primary" }
    var quickServerUrl by remember(primaryProvider?.baseUrl) { mutableStateOf(primaryProvider?.baseUrl ?: "") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Real Server Connection & Health Check Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MlaNavyDeep),
                border = BorderStroke(
                    1.dp,
                    if (lastHealthResult?.reachable == true) MlaElectricGreen else Color.White.copy(alpha = 0.25f)
                )
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Server Connection Status",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "• Firebase Auth & Firestore: CONNECTED",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MlaElectricGreen
                    )
                    val proxyConnected = primaryProvider != null &&
                        primaryProvider.environment != "DEMO" &&
                        com.example.data.BackendClientFactory.isValidHttpsUrl(primaryProvider.baseUrl)
                    Text(
                        text = if (proxyConnected) "• VTU / Payment Proxy: ${primaryProvider!!.environment} (${primaryProvider.baseUrl})"
                        else "• VTU / Payment Proxy: NOT CONNECTED (DEMO MODE)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = if (proxyConnected) MlaElectricGreen else StatusPending
                    )
                    OutlinedTextField(
                        value = quickServerUrl,
                        onValueChange = { quickServerUrl = it.take(200) },
                        label = { Text("Backend HTTPS Base URL") },
                        placeholder = { Text("https://api.mladatahub.com/v1") },
                        singleLine = true,
                        enabled = canEdit && !isCheckingServer,
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            disabledTextColor = Color.White.copy(alpha = 0.6f),
                            focusedBorderColor = MlaElectricGreen,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.45f),
                            focusedLabelColor = MlaElectricGreen,
                            unfocusedLabelColor = Color.White.copy(alpha = 0.78f),
                            focusedPlaceholderColor = Color.White.copy(alpha = 0.45f),
                            unfocusedPlaceholderColor = Color.White.copy(alpha = 0.45f),
                            cursorColor = MlaElectricGreen
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onTestServerConnection(quickServerUrl) },
                            enabled = quickServerUrl.isNotBlank() && !isCheckingServer,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MlaElectricGreen,
                                contentColor = MlaNavyDeep
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (isCheckingServer) "Testing..." else "Test /health",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (canEdit && primaryProvider != null) {
                            OutlinedButton(
                                onClick = {
                                    val env = if (com.example.data.BackendClientFactory.isValidHttpsUrl(quickServerUrl)) "SANDBOX" else "DEMO"
                                    onUpdateProvider(primaryProvider, quickServerUrl, env, primaryProvider.notes)
                                },
                                enabled = !isCheckingServer,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save URL")
                            }
                        }
                    }
                    if (lastHealthResult != null) {
                        Text(
                            text = lastHealthResult.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (lastHealthResult.reachable) MlaElectricGreen else Color(0xFFFCA5A5)
                        )
                    }
                    Text(
                        text = "Requests attach your Firebase Auth ID token (Bearer). Keep Paystack, Flutterwave & VTU secret keys strictly on your server.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }

        item { Text("Telecom Networks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(networks, key = { it.code }) { net ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NetworkBadge(net.code, size = 32.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(net.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (net.providerConnected) "Provider API Connected" else "DEMO MODE (API not connected)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (net.providerConnected) StatusSuccess else StatusPending
                            )
                        }
                        Switch(
                            checked = net.active,
                            enabled = canEdit,
                            onCheckedChange = { onUpdateNetwork(net, it, net.dataEnabled, net.airtimeEnabled) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = net.dataEnabled,
                            enabled = canEdit,
                            onClick = { onUpdateNetwork(net, net.active, !net.dataEnabled, net.airtimeEnabled) },
                            label = { Text("Data") }
                        )
                        FilterChip(
                            selected = net.airtimeEnabled,
                            enabled = canEdit,
                            onClick = { onUpdateNetwork(net, net.active, net.dataEnabled, !net.airtimeEnabled) },
                            label = { Text("Airtime") }
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Text("Provider & Gateway Metadata", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "Security: Private API secrets must be stored ONLY on your backend server — never entered in client UI.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(providers, key = { it.id }) { prov ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${prov.name} (${prov.category})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Env: ${prov.environment} • ${if (prov.baseUrl.isBlank()) "URL not set" else prov.baseUrl}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(prov.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (canEdit) {
                        IconButton(onClick = { editingProvider = prov }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit provider metadata")
                        }
                    }
                }
            }
        }
    }

    if (editingProvider != null) {
        val p = editingProvider!!
        var url by remember(p.id) { mutableStateOf(p.baseUrl) }
        var env by remember(p.id) { mutableStateOf(p.environment) }
        var notes by remember(p.id) { mutableStateOf(p.notes) }
        AlertDialog(
            onDismissRequest = { editingProvider = null },
            title = { Text("Edit ${p.name}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = url, onValueChange = { url = it.take(200) }, label = { Text("Public Base URL") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("DEMO", "SANDBOX", "LIVE").forEach { e ->
                            FilterChip(selected = env == e, onClick = { env = e }, label = { Text(e) })
                        }
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it.take(300) }, label = { Text("Integration Notes") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateProvider(p, url, env, notes)
                    editingProvider = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingProvider = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AdminRefundsTab(
    refunds: List<RefundDoc>,
    paymentRecords: List<com.example.data.PaymentRecordDoc> = emptyList(),
    canEdit: Boolean,
    onProcessRefund: (RefundDoc, Boolean) -> Unit,
    onVerifyPayment: (com.example.data.PaymentRecordDoc, Boolean) -> Unit = { _, _ -> }
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "Paystack / Flutterwave Payment Reconciliation",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Only verify after confirming settlement inside your Paystack/Flutterwave dashboard or backend webhook.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (paymentRecords.isEmpty()) {
            item {
                EmptyStateCard(
                    "No gateway funding records",
                    "Initiated Paystack & Flutterwave funding references appear here for reconciliation."
                )
            }
        } else {
            items(paymentRecords, key = { it.id }) { rec ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "${rec.gateway} • ${rec.reference}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = MlaFormatters.formatNaira(rec.amountKobo),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = "Status: ${rec.status} • Backend Verified: ${if (rec.verifiedByBackend) "Yes" else "No"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (rec.status == "VERIFIED") StatusSuccess else StatusPending
                        )
                        if (rec.gatewayNote.isNotBlank()) {
                            Text(rec.gatewayNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (canEdit && rec.status == "PENDING") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onVerifyPayment(rec, true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess, contentColor = Color.White)
                                ) { Text("Verify & Credit NGN") }
                                OutlinedButton(onClick = { onVerifyPayment(rec, false) }) { Text("Mark Failed") }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            Text("Refund Requests", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        if (refunds.isEmpty()) {
            item { EmptyStateCard("No refund requests", "Customer refund requests appear here for finance review.", Icons.Rounded.Replay) }
        } else {
            items(refunds, key = { it.id }) { ref ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(ref.orderReference, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono))
                            Text(
                                text = MlaFormatters.formatNaira(ref.amountKobo),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(ref.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "Status: ${ref.status} • ${if (ref.demoRefund) "DEMO Wallet" else "Verified NGN"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        if (canEdit && ref.status == "PENDING") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onProcessRefund(ref, true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess, contentColor = Color.White)
                                ) { Text("Approve & Credit") }
                                OutlinedButton(onClick = { onProcessRefund(ref, false) }) { Text("Reject") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminStaffRbacTab(
    staffList: List<AdminRoleDoc>,
    isSuperAdmin: Boolean,
    onAssignRole: (String, String, String, StaffRole, Boolean) -> Unit
) {
    var uid by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(StaffRole.CUSTOMER_SUPPORT) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AdminPanelSettings, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (isSuperAdmin) "Super Admin access: You can create staff accounts and assign RBAC roles."
                        else "Read-only: Only Super Admin can create administrators and assign permissions.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        if (isSuperAdmin) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Assign Staff Role", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = uid, onValueChange = { uid = it.take(128) }, label = { Text("User Firebase UID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = fullName, onValueChange = { fullName = it.take(100) }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = email, onValueChange = { email = it.take(160) }, label = { Text("Email Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        StaffRole.entries.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { r ->
                                    FilterChip(
                                        selected = selectedRole == r,
                                        onClick = { selectedRole = r },
                                        label = { Text(r.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = {
                                onAssignRole(uid, email, fullName, selectedRole, true)
                                uid = ""
                                email = ""
                                fullName = ""
                            },
                            enabled = uid.isNotBlank() && email.contains("@") && fullName.length >= 2,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Assign Role") }
                    }
                }
            }
        }

        items(staffList, key = { it.uid }) { staff ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(staff.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(staff.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${StaffRole.fromRaw(staff.role)?.label ?: staff.role} • ${if (staff.active) "Active" else "Revoked"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (staff.active) StatusSuccess else StatusFailed
                        )
                    }
                    if (isSuperAdmin) {
                        Switch(
                            checked = staff.active,
                            onCheckedChange = { newActive ->
                                onAssignRole(
                                    staff.uid,
                                    staff.email,
                                    staff.fullName,
                                    StaffRole.fromRaw(staff.role) ?: StaffRole.CUSTOMER_SUPPORT,
                                    newActive
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AdminAuditLogsTab(logs: List<AdminLogDoc>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (logs.isEmpty()) {
            item { EmptyStateCard("No audit logs yet", "Every administrative action is recorded immutably here.", Icons.Rounded.History) }
        } else {
            items(logs, key = { it.id }) { log ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(log.action, style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold))
                            Text(MlaFormatters.formatLagosShort(log.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(log.details, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "${log.actorEmail} (${log.actorRole}) • ${log.targetType}/${log.targetId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
