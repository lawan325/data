package com.example.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.DefaultCatalog
import com.example.data.MlaFormatters
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.MlaLogoBadge
import com.example.ui.components.NetworkBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MlaElectricGreen
import com.example.ui.theme.MlaNavyDeep
import com.example.ui.theme.MlaNavyPrimary

enum class PublicInfoPage(val title: String) {
    ABOUT("About Us"),
    PRICING("Data Pricing"),
    CONTACT("Contact Us"),
    PRIVACY("Privacy Policy"),
    TERMS("Terms & Conditions")
}

@Composable
fun AuthAndInfoScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var activePage by remember { mutableStateOf<PublicInfoPage?>(null) }

    // Defer silent auto-sign-in slightly so the initial MainActivity frame finishes SurfaceSyncGroup cleanly
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(350L)
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top Brand Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MlaLogoBadge(size = 42.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "MLA Data Hub",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "MLA Integrated Resources Ltd",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "NGN • ₦",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Executive Hero Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MlaNavyDeep)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_mla_hero_1796425827351),
                    contentDescription = "MLA Data Hub network background",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    MlaNavyDeep.copy(alpha = 0.94f),
                                    MlaNavyPrimary.copy(alpha = 0.72f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MlaElectricGreen.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, MlaElectricGreen.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "NIGERIA • AFRICA/LAGOS (WAT)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MlaElectricGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = "Fast, Trusted VTU & Mobile Data Platform",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Buy MTN, Airtel, Glo, and 9mobile data bundles & airtime with transparent wallet tracking, server-verified payments, and real-time order references.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("MTN", "AIRTEL", "GLO", "9MOBILE").forEach { net ->
                            NetworkBadge(networkCode = net, size = 32.dp)
                        }
                    }
                }
            }

            // Sign-In Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Secure Customer Access",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Sign in or register securely with your verified Google account. Your NGN wallet and order history sync safely via encrypted cloud storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            authError = null
                            isSigningIn = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isSigningIn = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isSigningIn = false
                                    authError = msg
                                },
                                scope = scope,
                                onAuthCancelled = {
                                    isSigningIn = false
                                }
                            )
                        },
                        enabled = !isSigningIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("google_sign_in_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MlaNavyPrimary,
                            contentColor = Color.White
                        )
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MlaElectricGreen,
                                strokeWidth = 2.5.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Verifying Google Account...")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Login,
                                contentDescription = null,
                                tint = MlaElectricGreen
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Sign in with Google",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    if (authError != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = authError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Text(
                        text = "Note: Google Sign-In is the provisioned identity provider in this environment (automatic verified email & account recovery). Email/password auth can also be enabled in the Firebase Console.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            DemoModeBanner()

            // Service Pillars Preview
            Text(
                text = "Platform Capabilities",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FeatureTile(
                    icon = Icons.Rounded.CellTower,
                    title = "Mobile Data",
                    subtitle = "SME, Corporate & Gifting",
                    modifier = Modifier.weight(1f)
                )
                FeatureTile(
                    icon = Icons.Rounded.PhoneAndroid,
                    title = "Airtime VTU",
                    subtitle = "All 4 NG networks",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FeatureTile(
                    icon = Icons.Rounded.Shield,
                    title = "Zero-Trust Ledger",
                    subtitle = "No negative balances",
                    modifier = Modifier.weight(1f)
                )
                FeatureTile(
                    icon = Icons.Rounded.Bolt,
                    title = "Bill Payments",
                    subtitle = "Expandable API modules",
                    modifier = Modifier.weight(1f)
                )
            }

            // Company & Legal Pages Navigation Links
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(
                    onClick = { activePage = PublicInfoPage.ABOUT },
                    modifier = Modifier.testTag("link_about_us")
                ) { Text("About") }
                TextButton(
                    onClick = { activePage = PublicInfoPage.PRICING },
                    modifier = Modifier.testTag("link_pricing")
                ) { Text("Pricing") }
                TextButton(
                    onClick = { activePage = PublicInfoPage.CONTACT },
                    modifier = Modifier.testTag("link_contact")
                ) { Text("Contact") }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                TextButton(
                    onClick = { activePage = PublicInfoPage.PRIVACY },
                    modifier = Modifier.testTag("link_privacy")
                ) { Text("Privacy Policy", style = MaterialTheme.typography.bodySmall) }
                TextButton(
                    onClick = { activePage = PublicInfoPage.TERMS },
                    modifier = Modifier.testTag("link_terms")
                ) { Text("Terms & Conditions", style = MaterialTheme.typography.bodySmall) }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "© 2026 MLA Integrated Resources Limited, Nigeria",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (activePage != null) {
        CompanyInfoDialog(page = activePage!!, onDismiss = { activePage = null })
    }
}

@Composable
private fun FeatureTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(22.dp)
            )
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun CompanyInfoDialog(
    page: PublicInfoPage,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = page.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (page) {
                    PublicInfoPage.ABOUT -> {
                        Text("MLA Data Hub is a modern VTU, mobile data, airtime, and digital bill payment platform owned and operated by MLA Integrated Resources Limited, Nigeria.")
                        Text("Our mission is to deliver trustworthy, transparent telecom services across MTN, Airtel, Glo, and 9mobile using strict financial controls, unique transaction references, and backend-verified payment processing.")
                        Text("Headquarters: Nigeria • Operating Time Zone: Africa/Lagos (WAT) • Currency: Nigerian Naira (₦).")
                    }
                    PublicInfoPage.PRICING -> {
                        Text(
                            text = "Reference mobile data catalog (₦). Prices are managed centrally by MLA Integrated Resources Limited.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        DefaultCatalog.defaultDataPlans.forEach { plan ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${plan.name} (${plan.validity})",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = MlaFormatters.formatNairaWhole(plan.sellingPriceKobo),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                    PublicInfoPage.CONTACT -> {
                        val ctx = LocalContext.current
                        Text(
                            text = "MLA Integrated Resources Limited",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text("Customer Care: Lawan Muhammad Abdul Hamid")
                        Text(
                            text = "WhatsApp / Phone: 09048709075",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    runCatching {
                                        val intent = android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse("https://wa.me/2349048709075?text=Hello%20MLA%20Data%20Hub%20Customer%20Care")
                                        )
                                        ctx.startActivity(intent)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MlaElectricGreen,
                                    contentColor = MlaNavyDeep
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("contact_whatsapp_button")
                            ) {
                                Text("WhatsApp", fontWeight = FontWeight.Bold)
                            }
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val intent = android.content.Intent(
                                            android.content.Intent.ACTION_DIAL,
                                            android.net.Uri.parse("tel:09048709075")
                                        )
                                        ctx.startActivity(intent)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("contact_call_button")
                            ) {
                                Text("Call")
                            }
                        }
                        Text("Email: lawanmuhammad325@gmail.com")
                        Text("Support Hours: Mon – Sun, 07:00 – 22:00 WAT (Africa/Lagos)")
                        Text(
                            text = "For transaction disputes, please quote your unique MLA reference (e.g. MLA-DAT-...).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PublicInfoPage.PRIVACY -> {
                        Text("1. Data We Collect: Verified Google account email, full name, optional Nigerian phone number, and transaction ledger records.")
                        Text("2. Card Security: MLA Data Hub NEVER stores credit/debit card numbers or CVVs. Real payments are handled exclusively by PCI-DSS certified gateways (Paystack / Flutterwave) and verified server-side.")
                        Text("3. Isolation: Customer profiles, wallets, and notifications are protected by zero-trust Firestore security rules scoped strictly to your authenticated account.")
                        Text("4. Compliance: Processed in accordance with the Nigeria Data Protection Act (NDPA).")
                    }
                    PublicInfoPage.TERMS -> {
                        Text("1. Service Mode: Until live VTU aggregator and payment gateway credentials are connected, all sandbox orders operate in clearly labelled DEMO MODE with zero monetary debit and no live telecom delivery.")
                        Text("2. Accurate Delivery Confirmation: Orders are never marked Successful unless confirmed by a verified provider response or authorized administrator.")
                        Text("3. Wallet Integrity: Wallets cannot carry negative balances. Real NGN credits require backend payment verification.")
                        Text("4. Refunds: Failed or unfulfilled orders may be submitted for refund review directly from Transaction History.")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
