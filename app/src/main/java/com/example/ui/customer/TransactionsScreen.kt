package com.example.ui.customer

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.MlaFormatters
import com.example.data.OrderDoc
import com.example.data.RefundDoc
import com.example.data.TxStatus
import com.example.data.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono

@Composable
fun TransactionsScreen(
    ordersState: UiState<List<OrderDoc>>,
    refundsState: UiState<List<RefundDoc>>,
    onRequestRefund: (OrderDoc, String) -> Unit,
    onCheckOrderStatus: (String) -> Unit = {}
) {
    val orders = (ordersState as? UiState.Success)?.data.orEmpty()
    val refunds = (refundsState as? UiState.Success)?.data.orEmpty()

    var statusFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedOrder by remember { mutableStateOf<OrderDoc?>(null) }
    var refundOrderTarget by remember { mutableStateOf<OrderDoc?>(null) }
    var refundReason by remember { mutableStateOf("") }

    val filtered = remember(orders, statusFilter, searchQuery) {
        orders.filter { o ->
            val matchStatus = statusFilter == "ALL" || o.status == statusFilter
            val q = searchQuery.trim().lowercase()
            val matchQuery = q.isEmpty() ||
                o.reference.lowercase().contains(q) ||
                o.phoneNumber.lowercase().contains(q) ||
                o.planName.lowercase().contains(q)
            matchStatus && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Transaction History",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search reference, phone, or plan") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_input")
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = statusFilter == "ALL",
                    onClick = { statusFilter = "ALL" },
                    label = { Text("All (${orders.size})") }
                )
                TxStatus.entries.forEach { st ->
                    val count = orders.count { it.status == st.name }
                    FilterChip(
                        selected = statusFilter == st.name,
                        onClick = { statusFilter = st.name },
                        label = { Text("${st.label} ($count)") }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No matching orders",
                    description = "Orders placed for Mobile Data and Airtime appear here with live status tracking.",
                    icon = Icons.Rounded.History
                )
            }
        } else {
            items(filtered, key = { it.id }) { order ->
                OrderActivityRow(
                    order = order,
                    onClick = { selectedOrder = order }
                )
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }

    if (selectedOrder != null) {
        val o = selectedOrder!!
        val existingRefund = refunds.firstOrNull { it.orderId == o.id }
        AlertDialog(
            onDismissRequest = { selectedOrder = null },
            title = { Text("Transaction Receipt", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(statusRaw = o.status, demoTag = o.demoOrder)
                    DetailLine("Reference", o.reference, mono = true)
                    DetailLine("Category", o.serviceCategory)
                    DetailLine("Network", o.networkCode)
                    DetailLine("Plan", o.planName)
                    DetailLine("Recipient", o.phoneNumber, mono = true)
                    DetailLine("Total Paid", MlaFormatters.formatNaira(o.sellingPriceKobo), mono = true)
                    DetailLine("Provider", o.providerName)
                    DetailLine("Date (WAT)", MlaFormatters.formatLagosTime(o.createdAt))
                    if (!o.providerRef.isNullOrBlank()) {
                        DetailLine("Provider Ref", o.providerRef, mono = true)
                    }
                    HorizontalDivider()
                    Text(
                        text = o.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (o.status == TxStatus.PENDING.name || o.status == TxStatus.PROCESSING.name) {
                            OutlinedButton(
                                onClick = {
                                    onCheckOrderStatus(o.reference)
                                    selectedOrder = null
                                },
                                modifier = Modifier.weight(1f).testTag("verify_order_status_button")
                            ) {
                                Text("Verify Status")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val receiptText = buildString {
                                    appendLine("MLA DATA HUB — TRANSACTION RECEIPT")
                                    appendLine("MLA Integrated Resources Limited")
                                    appendLine("Reference: ${o.reference}")
                                    appendLine("Status: ${o.status}${if (o.demoOrder) " (DEMO MODE)" else ""}")
                                    appendLine("Service: ${o.planName} (${o.networkCode})")
                                    appendLine("Recipient: ${o.phoneNumber}")
                                    appendLine("Amount: ${MlaFormatters.formatNaira(o.sellingPriceKobo)}")
                                    appendLine("Date (WAT): ${MlaFormatters.formatLagosTime(o.createdAt)}")
                                    appendLine("Support WhatsApp: 09048709075 (Lawan Muhammad Abdul Hamid)")
                                }
                                runCatching {
                                    val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_SUBJECT, "MLA Receipt ${o.reference}")
                                        putExtra(android.content.Intent.EXTRA_TEXT, receiptText)
                                    }
                                    ctx.startActivity(android.content.Intent.createChooser(shareIntent, "Share Receipt"))
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("share_receipt_button")
                        ) {
                            Text("Share Receipt")
                        }
                    }
                    if (existingRefund != null) {
                        Text(
                            text = "Refund status: ${existingRefund.status}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedOrder = null }) { Text("Close") }
            },
            dismissButton = {
                if (existingRefund == null && o.status != TxStatus.REFUNDED.name) {
                    OutlinedButton(
                        onClick = {
                            refundOrderTarget = o
                            refundReason = ""
                            selectedOrder = null
                        },
                        modifier = Modifier.testTag("request_refund_button")
                    ) {
                        Text("Request Refund")
                    }
                }
            }
        )
    }

    if (refundOrderTarget != null) {
        val target = refundOrderTarget!!
        AlertDialog(
            onDismissRequest = { refundOrderTarget = null },
            title = { Text("Request Refund", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Order ${target.reference} • ${MlaFormatters.formatNaira(target.sellingPriceKobo)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                    )
                    OutlinedTextField(
                        value = refundReason,
                        onValueChange = { refundReason = it.take(300) },
                        label = { Text("Reason for refund") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRequestRefund(target, refundReason)
                        refundOrderTarget = null
                    },
                    enabled = refundReason.trim().length >= 3
                ) {
                    Text("Submit Request")
                }
            },
            dismissButton = {
                TextButton(onClick = { refundOrderTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = if (mono) JetBrainsMono else MaterialTheme.typography.bodySmall.fontFamily,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}
