package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

/**
 * Modular VTU Provider & Backend Payment Verification Architecture.
 *
 * SECURITY RULE:
 * Private secrets (Paystack Secret Key, Flutterwave Secret Key, VTU Provider API Keys)
 * MUST reside strictly on your backend server proxy — NEVER inside the Android APK.
 * Requests from this app authenticate using the signed-in user's Firebase Auth ID token
 * (`Authorization: Bearer <idToken>`) over HTTPS only.
 */
data class ProviderDispatchResult(
    val accepted: Boolean,
    val status: TxStatus,
    val providerName: String,
    val providerRef: String?,
    val demoMode: Boolean,
    val message: String
)

data class ServerHealthResult(
    val reachable: Boolean,
    val httpCode: Int?,
    val latencyMs: Long,
    val endpointUrl: String,
    val detail: String
)

interface VtuProviderGateway {
    val demoModeActive: Boolean
    val gatewayLabel: String

    fun identifyNetwork(phoneNumber: String): String?

    suspend fun submitDataPurchase(
        reference: String,
        idempotencyKey: String,
        networkCode: String,
        planCode: String,
        phoneNumber: String,
        amountKobo: Long
    ): ProviderDispatchResult

    suspend fun submitAirtimePurchase(
        reference: String,
        idempotencyKey: String,
        networkCode: String,
        phoneNumber: String,
        amountKobo: Long
    ): ProviderDispatchResult

    suspend fun checkTransactionStatus(reference: String): ProviderDispatchResult

    suspend fun initiatePaymentFunding(
        gateway: PaymentGateway,
        reference: String,
        amountKobo: Long,
        email: String
    ): ProviderDispatchResult
}

/**
 * Retrofit contract for your deployed MLA Data Hub backend proxy.
 * Supply your Firebase Auth ID token in `Authorization: Bearer <idToken>`.
 */
interface MlaBackendApiService {
    @GET("health")
    suspend fun healthCheck(): Response<Map<String, Any>>

    @POST("vtu/data/purchase")
    suspend fun purchaseData(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: Map<String, Any>
    ): Response<Map<String, Any>>

    @POST("vtu/airtime/purchase")
    suspend fun purchaseAirtime(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: Map<String, Any>
    ): Response<Map<String, Any>>

    @GET("vtu/transactions/{reference}/status")
    suspend fun getTransactionStatus(
        @Header("Authorization") bearerToken: String,
        @Path("reference") reference: String
    ): Response<Map<String, Any>>

    @POST("payments/{gateway}/initialize")
    suspend fun initializePayment(
        @Header("Authorization") bearerToken: String,
        @Path("gateway") gateway: String,
        @Body body: Map<String, Any>
    ): Response<Map<String, Any>>

    @GET("payments/{gateway}/verify/{reference}")
    suspend fun verifyPayment(
        @Header("Authorization") bearerToken: String,
        @Path("gateway") gateway: String,
        @Path("reference") reference: String
    ): Response<Map<String, Any>>
}

object BackendClientFactory {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun buildOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            // Never log credentials, cookies, or API keys
            redactHeader("Authorization")
            redactHeader("Cookie")
            redactHeader("Set-Cookie")
            redactHeader("X-Api-Key")
            level = if (com.example.BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }
        return OkHttpClient.Builder()
            .connectionSpecs(listOf(okhttp3.ConnectionSpec.MODERN_TLS))
            .followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    /**
     * Validates that a backend proxy URL strictly uses HTTPS on a public host and rejects
     * embedded credentials, loopback, link-local metadata, or private LAN IP ranges.
     */
    fun isValidHttpsUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 200 || trimmed.any { it.isWhitespace() }) return false
        return try {
            val uri = java.net.URI(trimmed)
            if (!"https".equals(uri.scheme, ignoreCase = true)) return false
            if (!uri.userInfo.isNullOrEmpty()) return false
            val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
            if (host.isEmpty() || !host.contains('.')) return false
            if (isBlockedInternalHost(host)) return false
            val port = uri.port
            port == -1 || port == 443 || port in 1024..65535
        } catch (_: Exception) {
            false
        }
    }

    private fun isBlockedInternalHost(host: String): Boolean {
        if (host == "localhost" || host == "0.0.0.0" || host == "::1" ||
            host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".localhost")
        ) {
            return true
        }
        val ipv4 = host.split('.')
        if (ipv4.size == 4 && ipv4.all { part -> part.toIntOrNull()?.let { it in 0..255 } == true }) {
            val a = ipv4[0].toInt()
            val b = ipv4[1].toInt()
            if (a == 0 || a == 10 || a == 127) return true
            if (a == 169 && b == 254) return true // Cloud metadata / link-local
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
            if (a == 100 && b in 64..127) return true // CGNAT
        }
        return false
    }

    fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    fun createService(baseUrl: String): MlaBackendApiService {
        require(isValidHttpsUrl(baseUrl)) { "Backend server URL must use HTTPS (e.g. https://api.mladatahub.com/v1/)." }
        val retrofit = Retrofit.Builder()
            .baseUrl(normalizeBaseUrl(baseUrl))
            .client(buildOkHttpClient())
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
        return retrofit.create(MlaBackendApiService::class.java)
    }

    /** Real HTTP health check against `<baseUrl>/health`. Never fakes connectivity. */
    suspend fun pingHealth(baseUrl: String): ServerHealthResult = withContext(Dispatchers.IO) {
        val trimmed = baseUrl.trim()
        if (!isValidHttpsUrl(trimmed)) {
            return@withContext ServerHealthResult(
                reachable = false,
                httpCode = null,
                latencyMs = 0L,
                endpointUrl = trimmed,
                detail = "Enter a valid HTTPS server URL (e.g. https://api.mladatahub.com/v1)."
            )
        }
        val targetUrl = "${normalizeBaseUrl(trimmed)}health"
        val start = System.currentTimeMillis()
        return@withContext try {
            val client = buildOkHttpClient()
            val req = Request.Builder().url(targetUrl).get().build()
            client.newCall(req).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    ServerHealthResult(
                        reachable = true,
                        httpCode = resp.code,
                        latencyMs = elapsed,
                        endpointUrl = targetUrl,
                        detail = "Server responded HTTP ${resp.code} in ${elapsed}ms."
                    )
                } else {
                    ServerHealthResult(
                        reachable = false,
                        httpCode = resp.code,
                        latencyMs = elapsed,
                        endpointUrl = targetUrl,
                        detail = "Server returned HTTP ${resp.code}: ${resp.message.ifBlank { "Unhealthy" }}."
                    )
                }
            }
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - start
            ServerHealthResult(
                reachable = false,
                httpCode = null,
                latencyMs = elapsed,
                endpointUrl = targetUrl,
                detail = e.localizedMessage ?: "Unable to reach server."
            )
        }
    }
}

/**
 * Live/Sandbox Retrofit client that talks to your deployed HTTPS backend proxy
 * using Firebase Auth ID Tokens. Never marks orders SUCCESSFUL unless the backend confirms it.
 */
class RemoteVtuProviderGateway(
    private val baseUrl: String,
    private val environmentLabel: String
) : VtuProviderGateway {
    override val demoModeActive: Boolean = false
    override val gatewayLabel: String = "BACKEND_$environmentLabel"

    private val api: MlaBackendApiService by lazy { BackendClientFactory.createService(baseUrl) }

    override fun identifyNetwork(phoneNumber: String): String? =
        MlaFormatters.detectNigerianNetwork(phoneNumber)

    private suspend fun requireBearerToken(): String {
        val token = Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
            ?: throw IllegalStateException("Please sign in with Google before calling the backend server.")
        return "Bearer $token"
    }

    override suspend fun submitDataPurchase(
        reference: String,
        idempotencyKey: String,
        networkCode: String,
        planCode: String,
        phoneNumber: String,
        amountKobo: Long
    ): ProviderDispatchResult = withContext(Dispatchers.IO) {
        val resp = api.purchaseData(
            bearerToken = requireBearerToken(),
            idempotencyKey = idempotencyKey,
            body = mapOf(
                "reference" to reference,
                "networkCode" to networkCode,
                "planCode" to planCode,
                "phoneNumber" to phoneNumber,
                "amountKobo" to amountKobo
            )
        )
        parseOrderResponse(resp, reference)
    }

    override suspend fun submitAirtimePurchase(
        reference: String,
        idempotencyKey: String,
        networkCode: String,
        phoneNumber: String,
        amountKobo: Long
    ): ProviderDispatchResult = withContext(Dispatchers.IO) {
        val resp = api.purchaseAirtime(
            bearerToken = requireBearerToken(),
            idempotencyKey = idempotencyKey,
            body = mapOf(
                "reference" to reference,
                "networkCode" to networkCode,
                "phoneNumber" to phoneNumber,
                "amountKobo" to amountKobo
            )
        )
        parseOrderResponse(resp, reference)
    }

    override suspend fun checkTransactionStatus(reference: String): ProviderDispatchResult =
        withContext(Dispatchers.IO) {
            val resp = api.getTransactionStatus(
                bearerToken = requireBearerToken(),
                reference = reference
            )
            parseOrderResponse(resp, reference)
        }

    override suspend fun initiatePaymentFunding(
        gateway: PaymentGateway,
        reference: String,
        amountKobo: Long,
        email: String
    ): ProviderDispatchResult = withContext(Dispatchers.IO) {
        val resp = api.initializePayment(
            bearerToken = requireBearerToken(),
            gateway = gateway.name.lowercase(),
            body = mapOf(
                "reference" to reference,
                "amountKobo" to amountKobo,
                "email" to email
            )
        )
        if (!resp.isSuccessful) {
            throw IllegalStateException("Backend server error (HTTP ${resp.code()}): ${resp.message()}")
        }
        val body = resp.body().orEmpty()
        val msg = body["message"]?.toString()
            ?: "${gateway.label} funding initialized on server. Complete checkout and await webhook verification."
        val providerRef = body["providerRef"]?.toString() ?: body["authorizationUrl"]?.toString()
        ProviderDispatchResult(
            accepted = true,
            status = TxStatus.PENDING,
            providerName = gateway.name,
            providerRef = providerRef,
            demoMode = false,
            message = msg
        )
    }

    private fun parseOrderResponse(resp: Response<Map<String, Any>>, reference: String): ProviderDispatchResult {
        if (!resp.isSuccessful) {
            throw IllegalStateException("Backend server rejected request (HTTP ${resp.code()}): ${resp.message()}")
        }
        val body = resp.body().orEmpty()
        val rawStatus = body["status"]?.toString()?.uppercase()
        // Note: initial client-side order creation still records PENDING; backend updates Firestore on confirmed delivery.
        val status = TxStatus.fromRaw(rawStatus)
        val providerName = body["providerName"]?.toString() ?: gatewayLabel
        val providerRef = body["providerRef"]?.toString()
        val msg = body["message"]?.toString()
            ?: "Dispatched $reference to backend server (status: ${status.label})."
        return ProviderDispatchResult(
            accepted = true,
            status = status,
            providerName = providerName,
            providerRef = providerRef,
            demoMode = false,
            message = msg
        )
    }
}

/**
 * Clearly labelled DEMO MODE gateway used when no HTTPS backend server URL is configured.
 * Never marks orders SUCCESSFUL and never debits real NGN balances.
 */
class DemoVtuProviderGateway : VtuProviderGateway {
    override val demoModeActive: Boolean = true
    override val gatewayLabel: String = "DEMO_MODE"

    override fun identifyNetwork(phoneNumber: String): String? =
        MlaFormatters.detectNigerianNetwork(phoneNumber)

    override suspend fun submitDataPurchase(
        reference: String,
        idempotencyKey: String,
        networkCode: String,
        planCode: String,
        phoneNumber: String,
        amountKobo: Long
    ): ProviderDispatchResult = ProviderDispatchResult(
        accepted = true,
        status = TxStatus.PENDING,
        providerName = "DEMO_MODE",
        providerRef = "DEMO-$reference",
        demoMode = true,
        message = "DEMO MODE: Recorded as Pending. No real data was delivered and no real money was debited. Configure your HTTPS backend server URL in Admin Portal → Networks & APIs to activate live fulfillment."
    )

    override suspend fun submitAirtimePurchase(
        reference: String,
        idempotencyKey: String,
        networkCode: String,
        phoneNumber: String,
        amountKobo: Long
    ): ProviderDispatchResult = ProviderDispatchResult(
        accepted = true,
        status = TxStatus.PENDING,
        providerName = "DEMO_MODE",
        providerRef = "DEMO-$reference",
        demoMode = true,
        message = "DEMO MODE: Airtime order logged as Pending. No real airtime was delivered. Connect your HTTPS backend server URL to fulfill."
    )

    override suspend fun checkTransactionStatus(reference: String): ProviderDispatchResult =
        ProviderDispatchResult(
            accepted = true,
            status = TxStatus.PENDING,
            providerName = "DEMO_MODE",
            providerRef = "DEMO-$reference",
            demoMode = true,
            message = "DEMO MODE: External backend server not yet connected. Status remains Pending until verified by an authorized backend or admin."
        )

    override suspend fun initiatePaymentFunding(
        gateway: PaymentGateway,
        reference: String,
        amountKobo: Long,
        email: String
    ): ProviderDispatchResult = ProviderDispatchResult(
        accepted = true,
        status = TxStatus.PENDING,
        providerName = gateway.name,
        providerRef = null,
        demoMode = gateway == PaymentGateway.DEMO_SANDBOX,
        message = when (gateway) {
            PaymentGateway.PAYSTACK -> "Pending backend verification: Connect your HTTPS backend server with Paystack secret key & webhook to complete real wallet funding."
            PaymentGateway.FLUTTERWAVE -> "Pending backend verification: Connect your HTTPS backend server with Flutterwave v3 secret key & webhook to complete real wallet funding."
            PaymentGateway.DEMO_SANDBOX -> "DEMO MODE sandbox credit applied. This is test balance only and holds zero real monetary value."
        }
    )
}

/**
 * Runtime router that uses [RemoteVtuProviderGateway] when an admin configures a valid HTTPS
 * backend URL with SANDBOX/LIVE environment, and otherwise safely uses [DemoVtuProviderGateway].
 */
class DynamicVtuProviderGateway : VtuProviderGateway {
    @Volatile
    private var delegate: VtuProviderGateway = DemoVtuProviderGateway()

    @Volatile
    var configuredBaseUrl: String = ""
        private set

    fun configure(baseUrl: String, environment: String) {
        val cleanUrl = baseUrl.trim()
        val env = environment.uppercase()
        if (env != "DEMO" && BackendClientFactory.isValidHttpsUrl(cleanUrl)) {
            configuredBaseUrl = cleanUrl
            delegate = RemoteVtuProviderGateway(cleanUrl, env)
        } else {
            configuredBaseUrl = cleanUrl
            delegate = DemoVtuProviderGateway()
        }
    }

    override val demoModeActive: Boolean get() = delegate.demoModeActive
    override val gatewayLabel: String get() = delegate.gatewayLabel
    override fun identifyNetwork(phoneNumber: String): String? = delegate.identifyNetwork(phoneNumber)

    override suspend fun submitDataPurchase(
        reference: String,
        idempotencyKey: String,
        networkCode: String,
        planCode: String,
        phoneNumber: String,
        amountKobo: Long
    ): ProviderDispatchResult = delegate.submitDataPurchase(reference, idempotencyKey, networkCode, planCode, phoneNumber, amountKobo)

    override suspend fun submitAirtimePurchase(
        reference: String,
        idempotencyKey: String,
        networkCode: String,
        phoneNumber: String,
        amountKobo: Long
    ): ProviderDispatchResult = delegate.submitAirtimePurchase(reference, idempotencyKey, networkCode, phoneNumber, amountKobo)

    override suspend fun checkTransactionStatus(reference: String): ProviderDispatchResult =
        delegate.checkTransactionStatus(reference)

    override suspend fun initiatePaymentFunding(
        gateway: PaymentGateway,
        reference: String,
        amountKobo: Long,
        email: String
    ): ProviderDispatchResult = delegate.initiatePaymentFunding(gateway, reference, amountKobo, email)
}
