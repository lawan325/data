package com.example.ui.customer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.DataPlanDoc
import com.example.data.MlaFormatters
import com.example.data.NetworkDoc
import com.example.data.OrderDoc
import com.example.data.WalletDoc
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NetworkSelectorCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MlaElectricGreen
import com.example.ui.theme.MlaNavyDeep
import com.example.ui.theme.MlaNavyPrimary

@Composable
fun ServicesScreen(
    initialTab: Int,
    networks: List<NetworkDoc>,
    dataPlans: List<DataPlanDoc>,
    wallet: WalletDoc?,
    isBusy: Boolean,
    lastCreatedOrder: OrderDoc?,
    onSubmitDataOrder: (DataPlanDoc, String, String) -> Unit,
    onSubmitAirtimeOrder: (String, Long, String, String) -> Unit,
    onDismissReceipt: () -> Unit,
    onGoToWallet: () -> Unit,
    onGoToHistory: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    LaunchedEffect(initialTab) { selectedTab = initialTab.coerceIn(0, 2) }

    var selectedNetwork by remember { mutableStateOf("MTN") }
    var phoneNumber by remember { mutableStateOf("") }
    var detectedHint by remember { mutableStateOf<String?>(null) }

    // Data purchase state
    var selectedPlanType by remember { mutableStateOf("ALL") }
    var selectedPlan by remember { mutableStateOf<DataPlanDoc?>(null) }
    var showDataConfirm by remember { mutableStateOf(false) }
    var pendingIdempotencyKey by remember { mutableStateOf(MlaFormatters.generateIdempotencyKey()) }

    // Airtime purchase state
    var airtimeAmountText by remember { mutableStateOf("500") }
    var showAirtimeConfirm by remember { mutableStateOf(false) }

    val activePlansForNetwork = remember(dataPlans, selectedNetwork, selectedPlanType) {
        dataPlans.filter { plan ->
            plan.active &&
                plan.networkCode.equals(selectedNetwork, ignoreCase = true) &&
                (selectedPlanType == "ALL" || plan.planType.equals(selectedPlanType, ignoreCase = true))
        }
    }

    val networkList = if (networks.isEmpty()) listOf("MTN", "AIRTEL", "GLO", "9MOBILE") else networks.map { it.code }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Mobile Data") },
                modifier = Modifier.testTag("tab_mobile_data")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Airtime") },
                modifier = Modifier.testTag("tab_airtime")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Digital Bills") },
                modifier = Modifier.testTag("tab_digital_bills")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { DemoModeBanner(compact = true) }

            // Balance Strip
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Demo Sandbox Balance",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = MlaFormatters.formatNaira(wallet?.demoBalanceKobo ?: 0L),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        TextButton(onClick = onGoToWallet) {
                            Text("Top Up")
                        }
                    }
                }
            }

            if (selectedTab == 0 || selectedTab == 1) {
                // Step 1: Select Network
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "1. Select Network",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("MTN", "AIRTEL", "GLO", "9MOBILE").forEach { code ->
                                val netDoc = networks.firstOrNull { it.code == code }
                                val isEnabled = (netDoc?.active ?: true) &&
                                    if (selectedTab == 0) (netDoc?.dataEnabled ?: true) else (netDoc?.airtimeEnabled ?: true)
                                NetworkSelectorCard(
                                    code = code,
                                    name = netDoc?.name ?: code,
                                    selected = selectedNetwork == code,
                                    enabled = isEnabled,
                                    onClick = {
                                        selectedNetwork = code
                                        selectedPlan = null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("network_card_${code.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // Step 2: Enter Phone Number (with auto-prefix detection)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "2. Beneficiary Phone Number",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = phoneNumber,
                            onValueChange = { raw ->
                                val filtered = raw.filter { it.isDigit() || it == '+' }.take(14)
                                phoneNumber = filtered
                                val detected = MlaFormatters.detectNigerianNetwork(filtered)
                                detectedHint = detected
                                if (detected != null && detected in networkList && filtered.length == 4) {
                                    selectedNetwork = detected
                                    selectedPlan = null
                                }
                            },
                            label = { Text("Nigerian phone number (e.g. 08031234567)") },
                            leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            isError = phoneNumber.isNotEmpty() && !MlaFormatters.isValidNigerianPhone(phoneNumber),
                            supportingText = {
                                when {
                                    phoneNumber.isNotEmpty() && !MlaFormatters.isValidNigerianPhone(phoneNumber) ->
                                        Text("Enter a valid 11-digit number (070, 080, 081, 090, 091)")
                                    detectedHint != null ->
                                        Text("Detected prefix: $detectedHint (verify if number is ported)")
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("phone_number_input")
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                // Step 3: Select Data Plan
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "3. Choose $selectedNetwork Data Plan",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("ALL", "SME", "CORPORATE", "GIFTING").forEach { type ->
                                FilterChip(
                                    selected = selectedPlanType == type,
                                    onClick = { selectedPlanType = type },
                                    label = { Text(type) }
                                )
                            }
                        }
                    }
                }

                if (activePlansForNetwork.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "No plans in this filter",
                            description = "Try switching to ALL plan types or another network."
                        )
                    }
                } else {
                    items(activePlansForNetwork, key = { it.id }) { plan ->
                        val isSelected = selectedPlan?.id == plan.id
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { selectedPlan = plan }
                                .testTag("plan_card_${plan.id}"),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MlaElectricGreen else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = plan.dataVolume,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = plan.planType,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${plan.name} • Valid ${plan.validity}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = MlaFormatters.formatNairaWhole(plan.sellingPriceKobo),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }

                item {
                    val canProceed = selectedPlan != null && MlaFormatters.isValidNigerianPhone(phoneNumber) && !isBusy
                    Button(
                        onClick = {
                            pendingIdempotencyKey = MlaFormatters.generateIdempotencyKey()
                            showDataConfirm = true
                        },
                        enabled = canProceed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("review_data_order_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MlaNavyPrimary,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = if (selectedPlan != null) {
                                "Review & Confirm • ${MlaFormatters.formatNairaWhole(selectedPlan!!.sellingPriceKobo)}"
                            } else {
                                "Select a Plan & Phone Number"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (selectedTab == 1) {
                // Airtime Amount Selection
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "3. Airtime Amount (₦)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(100L, 200L, 500L, 1000L).forEach { preset ->
                                OutlinedButton(
                                    onClick = { airtimeAmountText = preset.toString() },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(vertical = 8.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("₦$preset", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = airtimeAmountText,
                            onValueChange = { airtimeAmountText = it.filter { ch -> ch.isDigit() }.take(6) },
                            label = { Text("Custom amount (₦50 – ₦50,000)") },
                            prefix = { Text("₦ ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("airtime_amount_input")
                        )
                        val parsedAmt = airtimeAmountText.toLongOrNull() ?: 0L
                        val canBuy = parsedAmt in 50L..50_000L && MlaFormatters.isValidNigerianPhone(phoneNumber) && !isBusy
                        Button(
                            onClick = {
                                pendingIdempotencyKey = MlaFormatters.generateIdempotencyKey()
                                showAirtimeConfirm = true
                            },
                            enabled = canBuy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("review_airtime_order_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MlaNavyPrimary,
                                contentColor = Color.White
                            )
                        ) {
                            Text(
                                text = if (parsedAmt >= 50L) "Review $selectedNetwork Airtime • ₦$parsedAmt" else "Enter Valid Amount",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (selectedTab == 2) {
                item {
                    Text(
                        text = "Expandable Digital Services",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Per platform policy, these services remain deactivated until their legitimate provider APIs are connected, verified, and tested.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                item {
                    ExpandableLockedServiceCard(
                        icon = Icons.Rounded.Bolt,
                        title = "Electricity Bills",
                        subtitle = "IKEDC, EKEDC, AEDC, IBEDC, KEDCO, PHED, JED, EEDC",
                        apiRequirement = "Requires verified DISCO meter lookup & token vend API integration on backend proxy."
                    )
                }
                item {
                    ExpandableLockedServiceCard(
                        icon = Icons.Rounded.Tv,
                        title = "Cable TV Subscriptions",
                        subtitle = "DStv, GOtv, StarTimes, Showmax",
                        apiRequirement = "Requires smartcard/IUC validation & bouquet renewal API credentials from an authorized aggregator."
                    )
                }
                item {
                    ExpandableLockedServiceCard(
                        icon = Icons.Rounded.School,
                        title = "Educational PINs",
                        subtitle = "WAEC Result Checker, NECO Token, NABTEB, JAMB e-PIN",
                        apiRequirement = "Requires licensed examination board PIN vending API connection and automated receipt delivery."
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    // Step 4 & 5: Data Confirmation Modal
    if (showDataConfirm && selectedPlan != null) {
        val plan = selectedPlan!!
        AlertDialog(
            onDismissRequest = { if (!isBusy) showDataConfirm = false },
            title = { Text("Confirm Data Purchase", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConfirmRow("Network", plan.networkCode)
                    ConfirmRow("Plan", "${plan.name} (${plan.validity})")
                    ConfirmRow("Phone", MlaFormatters.normalizeNigerianPhone(phoneNumber))
                    ConfirmRow("Total Amount", MlaFormatters.formatNaira(plan.sellingPriceKobo), isMono = true)
                    ConfirmRow("Execution Mode", "DEMO MODE (Sandbox)")
                    HorizontalDivider()
                    Text(
                        text = "This deducts from your DEMO Sandbox balance only and records a PENDING order. No real money is charged and no real data is delivered until live API credentials are configured.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDataConfirm = false
                        onSubmitDataOrder(plan, phoneNumber, pendingIdempotencyKey)
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("confirm_submit_data_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MlaElectricGreen,
                        contentColor = MlaNavyDeep
                    )
                ) {
                    if (isBusy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Text("Submit Order", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDataConfirm = false }) { Text("Cancel") }
            }
        )
    }

    // Airtime Confirmation Modal
    if (showAirtimeConfirm) {
        val amt = airtimeAmountText.toLongOrNull() ?: 0L
        AlertDialog(
            onDismissRequest = { if (!isBusy) showAirtimeConfirm = false },
            title = { Text("Confirm Airtime Purchase", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConfirmRow("Network", selectedNetwork)
                    ConfirmRow("Phone", MlaFormatters.normalizeNigerianPhone(phoneNumber))
                    ConfirmRow("Total Amount", MlaFormatters.formatNaira(amt * 100L), isMono = true)
                    ConfirmRow("Execution Mode", "DEMO MODE (Sandbox)")
                    HorizontalDivider()
                    Text(
                        text = "Order will be logged with status PENDING in DEMO MODE. No real airtime will be delivered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAirtimeConfirm = false
                        onSubmitAirtimeOrder(selectedNetwork, amt, phoneNumber, pendingIdempotencyKey)
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("confirm_submit_airtime_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MlaElectricGreen,
                        contentColor = MlaNavyDeep
                    )
                ) {
                    Text("Submit Order", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAirtimeConfirm = false }) { Text("Cancel") }
            }
        )
    }

    // Step 7 & 8: Order Submitted Receipt with Reference & Status
    if (lastCreatedOrder != null) {
        AlertDialog(
            onDismissRequest = onDismissReceipt,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = { Text("Order Submitted", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(statusRaw = lastCreatedOrder.status, demoTag = lastCreatedOrder.demoOrder)
                    ConfirmRow("Reference", lastCreatedOrder.reference, isMono = true)
                    ConfirmRow("Service", lastCreatedOrder.planName)
                    ConfirmRow("Recipient", lastCreatedOrder.phoneNumber, isMono = true)
                    ConfirmRow("Amount", MlaFormatters.formatNaira(lastCreatedOrder.sellingPriceKobo), isMono = true)
                    HorizontalDivider()
                    Text(
                        text = lastCreatedOrder.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onDismissReceipt()
                    onGoToHistory()
                }) {
                    Text("Track Status")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissReceipt) { Text("Done") }
            }
        )
    }
}

@Composable
private fun ConfirmRow(label: String, value: String, isMono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = if (isMono) JetBrainsMono else MaterialTheme.typography.bodySmall.fontFamily,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

@Composable
private fun ExpandableLockedServiceCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    apiRequirement: String
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(11.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("INACTIVE", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand"
                )
            }
            AnimatedVisibility(visible = expanded) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = apiRequirement,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}
