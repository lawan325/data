package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MlaRepository(
    val db: FirebaseFirestore,
    val dynamicGateway: DynamicVtuProviderGateway = DynamicVtuProviderGateway()
) {
    val vtuGateway: VtuProviderGateway get() = dynamicGateway

    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    /** Ensures profile & zero-initialized NGN wallet exist on first sign-in. */
    suspend fun ensureCustomerBootstrap(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        return try {
            val profileRef = db.collection("users").document(uid)
            val profileSnap = profileRef.get().await()
            if (!profileSnap.exists()) {
                val safeName = (user.displayName?.trim()?.take(100)).takeIf { !it.isNullOrBlank() && it.length >= 2 }
                    ?: "MLA Customer"
                val safeEmail = (user.email?.trim()?.take(160)).takeIf { !it.isNullOrBlank() && it.length >= 3 }
                    ?: "$uid@mladatahub.local"
                profileRef.set(
                    mapOf(
                        "userId" to uid,
                        "fullName" to safeName,
                        "email" to safeEmail,
                        "phoneNumber" to "",
                        "emailVerified" to user.isEmailVerified,
                        "accountStatus" to "ACTIVE",
                        "role" to "CUSTOMER",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                // Welcome in-app notification
                addNotification(
                    uid = uid,
                    title = "Welcome to MLA Data Hub",
                    message = "Your account is active in DEMO MODE. Fund your Demo Sandbox wallet to test data & airtime orders safely.",
                    category = "SYSTEM",
                    reference = null
                )
            }

            val walletRef = db.collection("wallets").document(uid)
            val walletSnap = walletRef.get().await()
            if (!walletSnap.exists()) {
                walletRef.set(
                    mapOf(
                        "userId" to uid,
                        "balanceKobo" to 0L,
                        "demoBalanceKobo" to 0L,
                        "totalCreditedKobo" to 0L,
                        "totalDebitedKobo" to 0L,
                        "currency" to "NGN",
                        "locked" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun resolveStaffRole(): StaffRole? {
        val user = auth.currentUser ?: return null
        if (!user.isEmailVerified) return null
        if (user.email.equals(MlaFormatters.BOOTSTRAPPED_SUPER_ADMIN_EMAIL, ignoreCase = true)) {
            return StaffRole.SUPER_ADMIN
        }
        return try {
            val snap = db.collection("admins").document(user.uid).get().await()
            if (snap.exists() && snap.getBoolean("active") == true) {
                StaffRole.fromRaw(snap.getString("role"))
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/${user.uid}")
            null
        }
    }

    /**
     * Real-time listener on /admins/{uid} so role revocation or deactivation immediately
     * closes any active Admin Portal session without waiting for an app restart.
     */
    fun observeStaffRole(): Flow<StaffRole?> = flow {
        val user = auth.currentUser
        if (user == null || !user.isEmailVerified) {
            emit(null)
            return@flow
        }
        if (user.email.equals(MlaFormatters.BOOTSTRAPPED_SUPER_ADMIN_EMAIL, ignoreCase = true)) {
            emit(StaffRole.SUPER_ADMIN)
            return@flow
        }
        val uid = user.uid
        emitAll(
            db.collection("admins").document(uid).snapshots()
                .map { snap ->
                    if (snap.exists() && snap.getBoolean("active") == true) {
                        StaffRole.fromRaw(snap.getString("role"))
                    } else {
                        null
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(null)
                }
        )
    }

    /**
     * Forces a fresh Firebase ID token refresh and queries Firestore directly from the server
     * (never trusting stale offline cache) before unlocking the private Admin Portal.
     */
    suspend fun verifyActiveStaffOnServer(): Result<StaffRole> {
        val user = auth.currentUser
            ?: return Result.failure(SecurityException("Sign in required."))
        return try {
            user.reload().await()
            user.getIdToken(true).await()
            if (!user.isEmailVerified) {
                return Result.failure(SecurityException("Verified email address required for staff access."))
            }
            val profileSnap = db.collection("users").document(user.uid)
                .get(com.google.firebase.firestore.Source.SERVER).await()
            if (profileSnap.exists() && profileSnap.getString("accountStatus") == "SUSPENDED") {
                return Result.failure(SecurityException("Account is suspended. Access denied."))
            }
            if (user.email.equals(MlaFormatters.BOOTSTRAPPED_SUPER_ADMIN_EMAIL, ignoreCase = true)) {
                return Result.success(StaffRole.SUPER_ADMIN)
            }
            val adminSnap = db.collection("admins").document(user.uid)
                .get(com.google.firebase.firestore.Source.SERVER).await()
            val role = if (adminSnap.exists() && adminSnap.getBoolean("active") == true) {
                StaffRole.fromRaw(adminSnap.getString("role"))
            } else {
                null
            }
            if (role != null) {
                Result.success(role)
            } else {
                Result.failure(SecurityException("Access denied. This account is not an authorized administrator."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(SecurityException(e.localizedMessage ?: "Unable to verify administrator privileges with server."))
        }
    }

    fun observeProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid).snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { handleFlowError(it, OperationType.GET, path, uid) }
        )
    }

    fun observeWallet(): Flow<WalletDoc?> = flow {
        val uid = requireUserId()
        val path = "wallets/$uid"
        emitAll(
            db.collection("wallets").document(uid).snapshots()
                .map { snap -> snap.toObject(WalletDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { handleFlowError(it, OperationType.GET, path, uid) }
        )
    }

    fun observeOrders(): Flow<List<OrderDoc>> = flow {
        val uid = requireUserId()
        val path = "orders"
        emitAll(
            db.collection("orders")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(OrderDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { handleFlowError(it, OperationType.LIST, path, uid) }
        )
    }

    fun observeWalletTransactions(): Flow<List<WalletTransactionDoc>> = flow {
        val uid = requireUserId()
        val path = "wallet_transactions"
        emitAll(
            db.collection("wallet_transactions")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WalletTransactionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { handleFlowError(it, OperationType.LIST, path, uid) }
        )
    }

    fun observePaymentRecords(): Flow<List<PaymentRecordDoc>> = flow {
        val uid = requireUserId()
        val path = "payment_records"
        emitAll(
            db.collection("payment_records")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRecordDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { handleFlowError(it, OperationType.LIST, path, uid) }
        )
    }

    fun observeRefunds(): Flow<List<RefundDoc>> = flow {
        val uid = requireUserId()
        val path = "refunds"
        emitAll(
            db.collection("refunds")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RefundDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { handleFlowError(it, OperationType.LIST, path, uid) }
        )
    }

    fun observeNotifications(): Flow<List<NotificationDoc>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/notifications"
        emitAll(
            db.collection("users").document(uid).collection("notifications")
                .snapshots()
                .map { snap ->
                    snap.toObjects(NotificationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { handleFlowError(it, OperationType.LIST, path, uid) }
        )
    }

    fun observeNetworks(): Flow<List<NetworkDoc>> = flow {
        val uid = requireUserId()
        val path = "networks"
        emitAll(
            db.collection("networks")
                .whereEqualTo("catalogPublic", true)
                .snapshots()
                .map { snap ->
                    val list = snap.toObjects(NetworkDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (list.isEmpty()) DefaultCatalog.defaultNetworks else list
                }
                .catch { handleFlowError(it, OperationType.LIST, path, uid) }
        )
    }

    fun observeDataPlans(): Flow<List<DataPlanDoc>> = flow {
        val uid = requireUserId()
        val path = "data_plans"
        emitAll(
            db.collection("data_plans")
                .whereEqualTo("catalogPublic", true)
                .snapshots()
                .map { snap ->
                    val list = snap.toObjects(DataPlanDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    val active = list.ifEmpty { DefaultCatalog.defaultDataPlans }
                    active.sortedWith(compareBy<DataPlanDoc> { it.networkCode }.thenBy { it.sellingPriceKobo })
                }
                .catch { handleFlowError(it, OperationType.LIST, path, uid) }
        )
    }

    suspend fun updateProfile(fullName: String, phoneNumber: String): Result<Unit> {
        val cleanName = fullName.trim()
        val cleanPhone = MlaFormatters.normalizeNigerianPhone(phoneNumber.trim())
        if (cleanName.length !in 2..100) {
            return Result.failure(IllegalArgumentException("Full name must be between 2 and 100 characters."))
        }
        if (cleanPhone.isNotEmpty() && !MlaFormatters.isValidNigerianPhone(cleanPhone)) {
            return Result.failure(IllegalArgumentException("Enter a valid 11-digit Nigerian phone number (e.g. 08031234567)."))
        }
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "fullName" to cleanName,
                    "phoneNumber" to cleanPhone,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /** Clearly isolated DEMO MODE sandbox top-up. NEVER modifies real balanceKobo. */
    suspend fun fundDemoSandboxWallet(amountNaira: Long): Result<String> {
        if (amountNaira !in 100L..1_000_000L) {
            return Result.failure(IllegalArgumentException("Demo funding amount must be between ₦100 and ₦1,000,000."))
        }
        val amountKobo = amountNaira * 100L
        var path = "wallets"
        return try {
            val uid = requireUserId()
            path = "wallets/$uid"
            val reference = MlaFormatters.generateReference("DEMO")
            val idempotencyKey = MlaFormatters.generateIdempotencyKey()
            val walletRef = db.collection("wallets").document(uid)
            val txRef = db.collection("wallet_transactions").document()

            db.runTransaction { txn ->
                val snap = txn.get(walletRef)
                val locked = snap.getBoolean("locked") == true
                if (locked) throw IllegalStateException("Wallet is currently locked by administration.")
                val before = (snap.get("demoBalanceKobo") as? Number)?.toLong() ?: 0L
                val after = before + amountKobo
                if (after > 10_000_000_000L) {
                    throw IllegalArgumentException("Demo sandbox wallet cap reached.")
                }
                txn.update(
                    walletRef,
                    mapOf(
                        "demoBalanceKobo" to after,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                txn.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "reference" to reference,
                        "idempotencyKey" to idempotencyKey,
                        "type" to "CREDIT",
                        "channel" to "DEMO_SANDBOX",
                        "amountKobo" to amountKobo,
                        "balanceBeforeKobo" to before,
                        "balanceAfterKobo" to after,
                        "status" to "SUCCESSFUL",
                        "demoTransaction" to true,
                        "description" to "DEMO MODE sandbox credit (non-monetary test funds)",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            addNotification(
                uid = uid,
                title = "Demo Wallet Funded",
                message = "Added ${MlaFormatters.formatNaira(amountKobo)} to your DEMO Sandbox wallet. Ref: $reference",
                category = "WALLET",
                reference = reference
            )
            Result.success(reference)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Initiates a Paystack or Flutterwave funding record strictly as PENDING.
     * NEVER credits the real wallet from the Android client.
     */
    suspend fun initiateRealGatewayFunding(gateway: PaymentGateway, amountNaira: Long): Result<String> {
        if (gateway == PaymentGateway.DEMO_SANDBOX) return fundDemoSandboxWallet(amountNaira)
        if (amountNaira !in 100L..5_000_000L) {
            return Result.failure(IllegalArgumentException("Funding amount must be between ₦100 and ₦5,000,000."))
        }
        val amountKobo = amountNaira * 100L
        var path = "payment_records"
        return try {
            val uid = requireUserId()
            val email = auth.currentUser?.email ?: "customer@mladatahub.com"
            val reference = MlaFormatters.generateReference(if (gateway == PaymentGateway.PAYSTACK) "PSK" else "FLW")
            val idempotencyKey = MlaFormatters.generateIdempotencyKey()
            val dispatch = vtuGateway.initiatePaymentFunding(gateway, reference, amountKobo, email)

            val walletSnap = db.collection("wallets").document(uid).get().await()
            val realBalance = (walletSnap.get("balanceKobo") as? Number)?.toLong() ?: 0L

            val payDoc = db.collection("payment_records").document()
            path = payDoc.path
            payDoc.set(
                mapOf(
                    "userId" to uid,
                    "reference" to reference,
                    "gateway" to gateway.name,
                    "amountKobo" to amountKobo,
                    "status" to "PENDING",
                    "verifiedByBackend" to false,
                    "demoRecord" to true,
                    "gatewayNote" to dispatch.message,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("wallet_transactions").document().set(
                mapOf(
                    "userId" to uid,
                    "reference" to reference,
                    "idempotencyKey" to idempotencyKey,
                    "type" to "CREDIT",
                    "channel" to gateway.name,
                    "amountKobo" to amountKobo,
                    "balanceBeforeKobo" to realBalance,
                    "balanceAfterKobo" to realBalance,
                    "status" to "PENDING",
                    "demoTransaction" to false,
                    "description" to "${gateway.label} funding initiated — awaiting server-side verification",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            addNotification(
                uid = uid,
                title = "${gateway.label} Funding Pending",
                message = "Ref $reference for ${MlaFormatters.formatNaira(amountKobo)} created. Wallets are credited only after backend verification.",
                category = "WALLET",
                reference = reference
            )
            Result.success(reference)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Submits a Mobile Data or Airtime order with idempotency key & atomic DEMO balance check.
     * Orders are ALWAYS created as PENDING — never falsely marked SUCCESSFUL without provider delivery confirmation.
     */
    suspend fun submitVtuOrder(
        serviceCategory: ServiceCategory,
        networkCode: String,
        planId: String,
        planName: String,
        planCode: String,
        phoneNumber: String,
        sellingPriceKobo: Long,
        providerCostKobo: Long,
        idempotencyKey: String = MlaFormatters.generateIdempotencyKey()
    ): Result<OrderDoc> {
        val cleanPhone = MlaFormatters.normalizeNigerianPhone(phoneNumber)
        if (!MlaFormatters.isValidNigerianPhone(cleanPhone)) {
            return Result.failure(IllegalArgumentException("Enter a valid 11-digit Nigerian phone number."))
        }
        if (sellingPriceKobo <= 0L || providerCostKobo < 0L) {
            return Result.failure(IllegalArgumentException("Invalid order amount."))
        }
        var path = "orders"
        return try {
            val uid = requireUserId()
            val reference = MlaFormatters.generateReference(if (serviceCategory == ServiceCategory.DATA) "DAT" else "AIR")
            val profitKobo = sellingPriceKobo - providerCostKobo

            val dispatch = when (serviceCategory) {
                ServiceCategory.DATA -> vtuGateway.submitDataPurchase(
                    reference, idempotencyKey, networkCode, planCode, cleanPhone, sellingPriceKobo
                )
                ServiceCategory.AIRTIME -> vtuGateway.submitAirtimePurchase(
                    reference, idempotencyKey, networkCode, cleanPhone, sellingPriceKobo
                )
                else -> return Result.failure(
                    IllegalStateException("${serviceCategory.label} is not yet activated. Connect a legitimate provider API first.")
                )
            }

            val walletRef = db.collection("wallets").document(uid)
            val orderRef = db.collection("orders").document()
            val txRef = db.collection("wallet_transactions").document()
            path = orderRef.path

            db.runTransaction { txn ->
                val walletSnap = txn.get(walletRef)
                if (walletSnap.getBoolean("locked") == true) {
                    throw IllegalStateException("Your wallet is locked. Contact MLA Data Hub support.")
                }
                val demoBefore = (walletSnap.get("demoBalanceKobo") as? Number)?.toLong() ?: 0L
                if (demoBefore < sellingPriceKobo) {
                    throw IllegalStateException(
                        "Insufficient DEMO Sandbox balance (${MlaFormatters.formatNaira(demoBefore)}). Fund your Demo Wallet first — real NGN is never debited in DEMO MODE."
                    )
                }
                val demoAfter = demoBefore - sellingPriceKobo

                txn.update(
                    walletRef,
                    mapOf(
                        "demoBalanceKobo" to demoAfter,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val orderPayload = mapOf(
                    "userId" to uid,
                    "reference" to reference,
                    "idempotencyKey" to idempotencyKey,
                    "serviceCategory" to serviceCategory.name,
                    "networkCode" to networkCode,
                    "planId" to planId,
                    "planName" to planName.take(120),
                    "phoneNumber" to cleanPhone,
                    "sellingPriceKobo" to sellingPriceKobo,
                    "providerCostKobo" to providerCostKobo,
                    "profitKobo" to profitKobo,
                    "status" to TxStatus.PENDING.name,
                    "providerName" to dispatch.providerName,
                    "providerRef" to dispatch.providerRef,
                    "demoOrder" to dispatch.demoMode,
                    "statusMessage" to dispatch.message.take(240),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                txn.set(orderRef, orderPayload)

                txn.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "reference" to reference,
                        "idempotencyKey" to idempotencyKey,
                        "type" to "DEBIT",
                        "channel" to "DEMO_SANDBOX",
                        "amountKobo" to sellingPriceKobo,
                        "balanceBeforeKobo" to demoBefore,
                        "balanceAfterKobo" to demoAfter,
                        "status" to TxStatus.PENDING.name,
                        "demoTransaction" to true,
                        "description" to "DEMO $planName for $cleanPhone (Pending provider API)",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            addNotification(
                uid = uid,
                title = "Order Submitted (Pending)",
                message = "$planName for $cleanPhone logged in DEMO MODE. Ref: $reference. No real data delivered.",
                category = "ORDER",
                reference = reference
            )

            Result.success(
                OrderDoc(
                    id = orderRef.id,
                    userId = uid,
                    reference = reference,
                    idempotencyKey = idempotencyKey,
                    serviceCategory = serviceCategory.name,
                    networkCode = networkCode,
                    planId = planId,
                    planName = planName,
                    phoneNumber = cleanPhone,
                    sellingPriceKobo = sellingPriceKobo,
                    providerCostKobo = providerCostKobo,
                    profitKobo = profitKobo,
                    status = TxStatus.PENDING.name,
                    providerName = dispatch.providerName,
                    providerRef = dispatch.providerRef,
                    demoOrder = dispatch.demoMode,
                    statusMessage = dispatch.message
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun requestRefund(order: OrderDoc, reason: String): Result<Unit> {
        val cleanReason = reason.trim()
        if (cleanReason.length !in 3..300) {
            return Result.failure(IllegalArgumentException("Please provide a refund reason (3–300 characters)."))
        }
        var path = "refunds"
        return try {
            val uid = requireUserId()
            val refundRef = db.collection("refunds").document()
            path = refundRef.path
            refundRef.set(
                mapOf(
                    "userId" to uid,
                    "orderId" to order.id,
                    "orderReference" to order.reference,
                    "amountKobo" to order.sellingPriceKobo,
                    "reason" to cleanReason,
                    "status" to "PENDING",
                    "demoRefund" to order.demoOrder,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            addNotification(
                uid = uid,
                title = "Refund Request Submitted",
                message = "Refund request for ${order.reference} (${MlaFormatters.formatNaira(order.sellingPriceKobo)}) is under review.",
                category = "WALLET",
                reference = order.reference
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/notifications/$notifId"
            db.collection("users").document(uid)
                .collection("notifications").document(notifId)
                .update(mapOf("read" to true))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun checkOrderStatus(reference: String): Result<ProviderDispatchResult> {
        return try {
            requireUserId()
            Result.success(vtuGateway.checkTransactionStatus(reference))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addNotification(
        uid: String,
        title: String,
        message: String,
        category: String,
        reference: String?
    ) {
        val path = "users/$uid/notifications"
        try {
            val payload = mapOf(
                "title" to title.take(100),
                "message" to message.take(300),
                "category" to category,
                "read" to false,
                "reference" to reference?.take(80),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("users").document(uid).collection("notifications").document().set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
        }
    }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, uid: String): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }
}
