package com.example.ui.customer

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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MlaFormatters
import com.example.data.PaymentGateway
import com.example.data.UiState
import com.example.data.WalletDoc
import com.example.data.WalletTransactionDoc
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MlaElectricGreen
import com.example.ui.theme.MlaNavyDeep
import com.example.ui.theme.MlaNavyPrimary
import com.example.ui.theme.StatusFailed
import com.example.ui.theme.StatusRefunded
import com.example.ui.theme.StatusSuccess

@Composable
fun WalletScreen(
    walletState: UiState<WalletDoc?>,
    walletTxState: UiState<List<WalletTransactionDoc>>,
    isBusy: Boolean,
    onFundWallet: (PaymentGateway, Long) -> Unit
) {
    val wallet = (walletState as? UiState.Success)?.data
    val txList = (walletTxState as? UiState.Success)?.data.orEmpty()

    var selectedGateway by remember { mutableStateOf(PaymentGateway.DEMO_SANDBOX) }
    var amountText by remember { mutableStateOf("5000") }
    var ledgerFilter by remember { mutableStateOf("ALL") }

    val filteredTx = remember(txList, ledgerFilter) {
        if (ledgerFilter == "ALL") txList else txList.filter { it.type == ledgerFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Wallet & Payments",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        // Dual Balance Cards (Real NGN vs DEMO Sandbox)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MlaNavyDeep)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "VERIFIED NGN",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                        Text(
                            text = MlaFormatters.formatNaira(wallet?.balanceKobo ?: 0L),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (wallet?.locked == true) "LOCKED" else "Backend-verified only",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (wallet?.locked == true) StatusFailed else Color.White.copy(alpha = 0.65f)
                        )
                    }
                }
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    border = BorderStroke(1.dp, MlaElectricGreen.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "DEMO SANDBOX",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = MlaFormatters.formatNaira(wallet?.demoBalanceKobo ?: 0L),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Non-monetary test funds",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
                        )
                    }
                }
            }
        }

        // Fund Wallet Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Fund Wallet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaymentGateway.entries.forEach { gw ->
                            FilterChip(
                                selected = selectedGateway == gw,
                                onClick = { selectedGateway = gw },
                                label = {
                                    Text(
                                        text = when (gw) {
                                            PaymentGateway.DEMO_SANDBOX -> "Demo"
                                            PaymentGateway.PAYSTACK -> "Paystack"
                                            PaymentGateway.FLUTTERWAVE -> "Flutterwave"
                                        }
                                    )
                                },
                                modifier = Modifier.testTag("gateway_chip_${gw.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1000L, 2500L, 5000L, 10000L).forEach { preset ->
                            OutlinedButton(
                                onClick = { amountText = preset.toString() },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("₦${preset / 1000}k", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { ch -> ch.isDigit() }.take(7) },
                        label = { Text("Amount in Naira (₦)") },
                        prefix = { Text("₦ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wallet_amount_input")
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when (selectedGateway) {
                                    PaymentGateway.DEMO_SANDBOX -> "Instant sandbox credit for testing VTU flows. Never affects real NGN balance."
                                    PaymentGateway.PAYSTACK -> "No card details are stored. Logs a PENDING Paystack reference awaiting backend /transaction/verify."
                                    PaymentGateway.FLUTTERWAVE -> "No card details are stored. Logs a PENDING Flutterwave v3 reference awaiting backend verification."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val parsedAmount = amountText.toLongOrNull() ?: 0L
                    Button(
                        onClick = { onFundWallet(selectedGateway, parsedAmount) },
                        enabled = parsedAmount >= 100L && !isBusy && wallet?.locked != true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("submit_fund_wallet_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedGateway == PaymentGateway.DEMO_SANDBOX) MlaElectricGreen else MlaNavyPrimary,
                            contentColor = if (selectedGateway == PaymentGateway.DEMO_SANDBOX) MlaNavyDeep else Color.White
                        )
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text(
                                text = when (selectedGateway) {
                                    PaymentGateway.DEMO_SANDBOX -> "Add ₦$parsedAmount Demo Funds"
                                    PaymentGateway.PAYSTACK -> "Initiate Paystack • ₦$parsedAmount"
                                    PaymentGateway.FLUTTERWAVE -> "Initiate Flutterwave • ₦$parsedAmount"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Ledger Header & Filter
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Wallet Ledger",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL", "CREDIT", "DEBIT", "REFUND").forEach { type ->
                        FilterChip(
                            selected = ledgerFilter == type,
                            onClick = { ledgerFilter = type },
                            label = { Text(type) }
                        )
                    }
                }
            }
        }

        if (filteredTx.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No wallet entries",
                    description = "Credits, debits, and refunds will appear in your immutable ledger with unique references.",
                    icon = Icons.Rounded.AccountBalanceWallet
                )
            }
        } else {
            items(filteredTx, key = { it.id }) { tx ->
                WalletLedgerRow(tx = tx)
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun WalletLedgerRow(tx: WalletTransactionDoc) {
    val (icon, tint, sign) = when (tx.type) {
        "CREDIT" -> Triple(Icons.Rounded.ArrowDownward, StatusSuccess, "+")
        "REFUND" -> Triple(Icons.Rounded.Replay, StatusRefunded, "+")
        else -> Triple(Icons.Rounded.ArrowUpward, StatusFailed, "-")
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = tint.copy(alpha = 0.14f),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tx.type,
                    tint = tint,
                    modifier = Modifier.padding(8.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tx.description,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${tx.channel} • ${MlaFormatters.formatLagosShort(tx.createdAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = tx.reference,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "$sign${MlaFormatters.formatNaira(tx.amountKobo)}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold
                    ),
                    color = tint
                )
                StatusPill(statusRaw = tx.status, demoTag = tx.demoTransaction)
            }
        }
    }
}
