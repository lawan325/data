package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

// --- ENUMS (uppercase names match firestore.rules exact strings) ---

enum class StaffRole(val label: String) {
    SUPER_ADMIN("Super Admin"),
    ADMIN("Admin"),
    CUSTOMER_SUPPORT("Customer Support"),
    FINANCE_MANAGER("Finance Manager");

    companion object {
        fun fromRaw(raw: String?): StaffRole? =
            entries.firstOrNull { it.name == raw }
    }
}

enum class TxStatus(val label: String) {
    PENDING("Pending"),
    PROCESSING("Processing"),
    SUCCESSFUL("Successful"),
    FAILED("Failed"),
    REFUNDED("Refunded");

    companion object {
        fun fromRaw(raw: String?): TxStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class ServiceCategory(val label: String) {
    DATA("Mobile Data"),
    AIRTIME("Airtime"),
    ELECTRICITY("Electricity Bills"),
    CABLE_TV("Cable TV"),
    EDUCATION("Educational PINs");

    companion object {
        fun fromRaw(raw: String?): ServiceCategory =
            entries.firstOrNull { it.name == raw } ?: DATA
    }
}

enum class PaymentGateway(val label: String) {
    PAYSTACK("Paystack"),
    FLUTTERWAVE("Flutterwave"),
    DEMO_SANDBOX("Demo Sandbox")
}

// --- FIRESTORE DATA MODELS (@Keep, @IgnoreExtraProperties, no is-prefixed Booleans) ---

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val emailVerified: Boolean = false,
    val accountStatus: String = "ACTIVE",
    val role: String = "CUSTOMER",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminRoleDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val fullName: String = "",
    val role: String = "CUSTOMER_SUPPORT",
    val active: Boolean = true,
    val assignedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WalletDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val balanceKobo: Long = 0L,
    val demoBalanceKobo: Long = 0L,
    val totalCreditedKobo: Long = 0L,
    val totalDebitedKobo: Long = 0L,
    val currency: String = "NGN",
    val locked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WalletTransactionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val reference: String = "",
    val idempotencyKey: String = "",
    val type: String = "CREDIT",
    val channel: String = "DEMO_SANDBOX",
    val amountKobo: Long = 0L,
    val balanceBeforeKobo: Long = 0L,
    val balanceAfterKobo: Long = 0L,
    val status: String = "PENDING",
    val demoTransaction: Boolean = true,
    val description: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OrderDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val reference: String = "",
    val idempotencyKey: String = "",
    val serviceCategory: String = "DATA",
    val networkCode: String = "MTN",
    val planId: String = "",
    val planName: String = "",
    val phoneNumber: String = "",
    val sellingPriceKobo: Long = 0L,
    val providerCostKobo: Long = 0L,
    val profitKobo: Long = 0L,
    val status: String = "PENDING",
    val providerName: String = "DEMO_MODE",
    val providerRef: String? = null,
    val demoOrder: Boolean = true,
    val statusMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NetworkDoc(
    @DocumentId val id: String = "",
    val code: String = "MTN",
    val name: String = "MTN Nigeria",
    val active: Boolean = true,
    val dataEnabled: Boolean = true,
    val airtimeEnabled: Boolean = true,
    val providerConnected: Boolean = false,
    val catalogPublic: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DataPlanDoc(
    @DocumentId val id: String = "",
    val networkCode: String = "MTN",
    val planCode: String = "",
    val name: String = "",
    val dataVolume: String = "",
    val validity: String = "",
    val planType: String = "SME",
    val providerCostKobo: Long = 0L,
    val sellingPriceKobo: Long = 0L,
    val active: Boolean = true,
    val catalogPublic: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val profitKobo: Long get() = sellingPriceKobo - providerCostKobo
}

@Keep
@IgnoreExtraProperties
data class PaymentRecordDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val reference: String = "",
    val gateway: String = "PAYSTACK",
    val amountKobo: Long = 0L,
    val status: String = "PENDING",
    val verifiedByBackend: Boolean = false,
    val demoRecord: Boolean = true,
    val gatewayNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VtuProviderDoc(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = "VTU",
    val baseUrl: String = "",
    val environment: String = "DEMO",
    val configured: Boolean = false,
    val active: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RefundDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderId: String = "",
    val orderReference: String = "",
    val amountKobo: Long = 0L,
    val reason: String = "",
    val status: String = "PENDING",
    val demoRefund: Boolean = true,
    val reviewedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminLogDoc(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val actorRole: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = "SYSTEM",
    val read: Boolean = false,
    val reference: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

// --- CURRENCY, TIMEZONE (Africa/Lagos) & NIGERIAN TELECOM HELPERS ---

object MlaFormatters {
    const val BOOTSTRAPPED_SUPER_ADMIN_EMAIL = "lawanmuhammad325@gmail.com"
    private val lagosTz: TimeZone = TimeZone.getTimeZone("Africa/Lagos")

    fun formatNaira(kobo: Long): String {
        val naira = kobo / 100.0
        val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val sign = if (kobo < 0) "-" else ""
        return "${sign}₦${formatter.format(kotlin.math.abs(naira))}"
    }

    fun formatNairaWhole(kobo: Long): String {
        val naira = kobo / 100L
        val formatter = NumberFormat.getNumberInstance(Locale.US)
        return "₦${formatter.format(naira)}"
    }

    fun formatLagosTime(timestamp: Timestamp?): String {
        if (timestamp == null) return "Just now"
        val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm 'WAT'", Locale.US).apply {
            timeZone = lagosTz
        }
        return sdf.format(timestamp.toDate())
    }

    fun formatLagosShort(timestamp: Timestamp?): String {
        if (timestamp == null) return "Now"
        val sdf = SimpleDateFormat("dd MMM, HH:mm", Locale.US).apply {
            timeZone = lagosTz
        }
        return sdf.format(timestamp.toDate())
    }

    fun generateReference(prefix: String): String {
        val datePart = SimpleDateFormat("yyMMdd", Locale.US).apply {
            timeZone = lagosTz
        }.format(Date())
        val randPart = UUID.randomUUID().toString().replace("-", "").take(8).uppercase(Locale.US)
        return "MLA-$prefix-$datePart-$randPart"
    }

    fun generateIdempotencyKey(): String =
        "idem_${UUID.randomUUID().toString().replace("-", "")}"

    fun normalizeNigerianPhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.startsWith("234") && digits.length == 13 -> "0${digits.drop(3)}"
            else -> digits
        }
    }

    fun isValidNigerianPhone(raw: String): Boolean {
        val normalized = normalizeNigerianPhone(raw)
        return normalized.length == 11 && normalized.startsWith("0") && normalized[1] in listOf('7', '8', '9')
    }

    /** Identifies Nigerian network prefix from local 11-digit number (advisory only due to MNP). */
    fun detectNigerianNetwork(raw: String): String? {
        val phone = normalizeNigerianPhone(raw)
        if (phone.length < 4) return null
        val p4 = phone.take(4)
        val p5 = if (phone.length >= 5) phone.take(5) else ""
        val mtnPrefixes = setOf("0803", "0806", "0703", "0706", "0813", "0816", "0810", "0814", "0903", "0906", "0913", "0916")
        val airtelPrefixes = setOf("0802", "0808", "0708", "0812", "0701", "0902", "0901", "0904", "0907", "0912", "0911")
        val gloPrefixes = setOf("0805", "0807", "0705", "0815", "0811", "0905", "0915")
        val nineMobilePrefixes = setOf("0809", "0817", "0818", "0909", "0908")
        return when {
            p5 in setOf("07025", "07026", "0704") || p4 in mtnPrefixes -> "MTN"
            p4 in airtelPrefixes -> "AIRTEL"
            p4 in gloPrefixes -> "GLO"
            p4 in nineMobilePrefixes -> "9MOBILE"
            else -> null
        }
    }
}
