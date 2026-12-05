package com.example.data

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

class AdminRepository(private val db: FirebaseFirestore) {

    private val auth = Firebase.auth

    private fun requireActor(): Pair<String, String> {
        val user = auth.currentUser
            ?: throw IllegalStateException("Admin must be signed in with Google.")
        return user.uid to (user.email ?: "admin@mladatahub.com")
    }

    /** Seeds default Nigerian networks, data plans, and non-secret provider metadata if empty. */
    suspend fun seedCatalogIfEmpty(actorRole: StaffRole): Result<Unit> {
        return try {
            val netSnap = db.collection("networks").limit(1).get().await()
            if (netSnap.isEmpty) {
                for (net in DefaultCatalog.defaultNetworks) {
                    db.collection("networks").document(net.code).set(
                        mapOf(
                            "code" to net.code,
                            "name" to net.name,
                            "active" to net.active,
                            "dataEnabled" to net.dataEnabled,
                            "airtimeEnabled" to net.airtimeEnabled,
                            "providerConnected" to net.providerConnected,
                            "catalogPublic" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val planSnap = db.collection("data_plans").limit(1).get().await()
            if (planSnap.isEmpty) {
                for (plan in DefaultCatalog.defaultDataPlans) {
                    db.collection("data_plans").document(plan.id).set(
                        mapOf(
                            "networkCode" to plan.networkCode,
                            "planCode" to plan.planCode,
                            "name" to plan.name,
                            "dataVolume" to plan.dataVolume,
                            "validity" to plan.validity,
                            "planType" to plan.planType,
                            "providerCostKobo" to plan.providerCostKobo,
                            "sellingPriceKobo" to plan.sellingPriceKobo,
                            "active" to plan.active,
                            "catalogPublic" to true,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val provSnap = db.collection("vtu_providers").limit(1).get().await()
            if (provSnap.isEmpty) {
                for (prov in DefaultCatalog.defaultProviders) {
                    db.collection("vtu_providers").document(prov.id).set(
                        mapOf(
                            "name" to prov.name,
                            "category" to prov.category,
                            "baseUrl" to prov.baseUrl,
                            "environment" to prov.environment,
                            "configured" to prov.configured,
                            "active" to prov.active,
                            "notes" to prov.notes,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            if (netSnap.isEmpty || planSnap.isEmpty || provSnap.isEmpty) {
                logAction(actorRole, "SEED_CATALOG", "SYSTEM", "default_catalog", "Initialized default Nigerian networks, data plans, and provider metadata")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "data_plans")
            Result.failure(e)
        }
    }

    fun observeAllUsers(): Flow<List<UserProfile>> = observeCollection("users") { snap ->
        snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
    }

    fun observeAllWallets(): Flow<List<WalletDoc>> = observeCollection("wallets") { snap ->
        snap.toObjects(WalletDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    fun observeAllOrders(): Flow<List<OrderDoc>> = observeCollection("orders") { snap ->
        snap.toObjects(OrderDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
    }

    fun observeAllDataPlans(): Flow<List<DataPlanDoc>> = observeCollection("data_plans") { snap ->
        snap.toObjects(DataPlanDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedWith(compareBy<DataPlanDoc> { it.networkCode }.thenBy { it.sellingPriceKobo })
    }

    fun observeAllNetworks(): Flow<List<NetworkDoc>> = observeCollection("networks") { snap ->
        snap.toObjects(NetworkDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    fun observeAllRefunds(): Flow<List<RefundDoc>> = observeCollection("refunds") { snap ->
        snap.toObjects(RefundDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
    }

    fun observeAllPaymentRecords(): Flow<List<PaymentRecordDoc>> = observeCollection("payment_records") { snap ->
        snap.toObjects(PaymentRecordDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
    }

    /** Atomically marks a PENDING Paystack/Flutterwave payment VERIFIED (crediting real NGN wallet) or FAILED. */
    suspend fun verifyPaymentRecord(
        record: PaymentRecordDoc,
        approve: Boolean,
        note: String,
        actorRole: StaffRole
    ): Result<Unit> {
        val path = "payment_records/${record.id}"
        return try {
            val newStatus = if (approve) "VERIFIED" else "FAILED"
            val cleanNote = note.trim().ifBlank {
                if (approve) "Verified by finance admin (${actorRole.label})" else "Marked failed during reconciliation"
            }.take(240)

            db.runTransaction { txn ->
                val payRef = db.collection("payment_records").document(record.id)
                val walletRef = db.collection("wallets").document(record.userId)
                val txRef = db.collection("wallet_transactions").document()

                val walletSnap = txn.get(walletRef)
                if (approve) {
                    val before = (walletSnap.get("balanceKobo") as? Number)?.toLong() ?: 0L
                    val after = before + record.amountKobo
                    val totalCred = (walletSnap.get("totalCreditedKobo") as? Number)?.toLong() ?: 0L
                    txn.update(
                        walletRef,
                        mapOf(
                            "balanceKobo" to after,
                            "totalCreditedKobo" to totalCred + record.amountKobo,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    txn.set(
                        txRef,
                        mapOf(
                            "userId" to record.userId,
                            "reference" to "${record.reference}-VER".take(80),
                            "idempotencyKey" to MlaFormatters.generateIdempotencyKey(),
                            "type" to "CREDIT",
                            "channel" to record.gateway,
                            "amountKobo" to record.amountKobo,
                            "balanceBeforeKobo" to before,
                            "balanceAfterKobo" to after,
                            "status" to "SUCCESSFUL",
                            "demoTransaction" to false,
                            "description" to "${record.gateway} funding verified (${record.reference})",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                txn.update(
                    payRef,
                    mapOf(
                        "status" to newStatus,
                        "verifiedByBackend" to approve,
                        "gatewayNote" to cleanNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            db.collection("users").document(record.userId).collection("notifications").document().set(
                mapOf(
                    "title" to if (approve) "Wallet Funded (${record.gateway})" else "Payment Failed",
                    "message" to if (approve) {
                        "${MlaFormatters.formatNaira(record.amountKobo)} credited to your verified NGN wallet. Ref: ${record.reference}"
                    } else {
                        "Payment ${record.reference} was marked failed: $cleanNote"
                    }.take(300),
                    "category" to "WALLET",
                    "read" to false,
                    "reference" to record.reference,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logAction(
                actorRole,
                if (approve) "VERIFY_PAYMENT_CREDIT" else "REJECT_PAYMENT",
                "PAYMENT_RECORD",
                record.id,
                "${record.gateway} ${record.reference}: ${MlaFormatters.formatNaira(record.amountKobo)} -> $newStatus"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeAllProviders(): Flow<List<VtuProviderDoc>> = observeCollection("vtu_providers") { snap ->
        snap.toObjects(VtuProviderDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    fun observeAllStaff(): Flow<List<AdminRoleDoc>> = observeCollection("admins") { snap ->
        snap.toObjects(AdminRoleDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    fun observeAdminLogs(): Flow<List<AdminLogDoc>> = observeCollection("admin_logs") { snap ->
        snap.toObjects(AdminLogDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
    }

    suspend fun updateOrderStatus(
        order: OrderDoc,
        newStatus: TxStatus,
        providerRef: String?,
        statusMessage: String,
        actorRole: StaffRole
    ): Result<Unit> {
        val path = "orders/${order.id}"
        return try {
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "statusMessage" to statusMessage.trim().take(240),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!providerRef.isNullOrBlank()) {
                updates["providerRef"] = providerRef.trim().take(100)
            }
            db.collection("orders").document(order.id).update(updates).await()

            // Notify customer
            db.collection("users").document(order.userId).collection("notifications").document().set(
                mapOf(
                    "title" to "Order ${newStatus.label}",
                    "message" to "Order ${order.reference} (${order.planName}) is now ${newStatus.label}. $statusMessage".take(300),
                    "category" to "ORDER",
                    "read" to false,
                    "reference" to order.reference,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logAction(actorRole, "UPDATE_ORDER_STATUS", "ORDER", order.id, "${order.reference}: ${order.status} -> ${newStatus.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleUserAccountStatus(user: UserProfile, actorRole: StaffRole): Result<Unit> {
        val newStatus = if (user.accountStatus == "ACTIVE") "SUSPENDED" else "ACTIVE"
        val path = "users/${user.userId}"
        return try {
            db.collection("users").document(user.userId).update(
                mapOf(
                    "accountStatus" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAction(actorRole, "TOGGLE_USER_STATUS", "USER", user.userId, "${user.email} -> $newStatus")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleWalletLock(wallet: WalletDoc, actorRole: StaffRole): Result<Unit> {
        val newLock = !wallet.locked
        val path = "wallets/${wallet.userId}"
        return try {
            db.collection("wallets").document(wallet.userId).update(
                mapOf(
                    "locked" to newLock,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAction(actorRole, if (newLock) "LOCK_WALLET" else "UNLOCK_WALLET", "WALLET", wallet.userId, "Locked=$newLock")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun processRefund(refund: RefundDoc, approve: Boolean, actorRole: StaffRole): Result<Unit> {
        val path = "refunds/${refund.id}"
        return try {
            val (actorUid, _) = requireActor()
            val newStatus = if (approve) "PROCESSED" else "REJECTED"

            db.runTransaction { txn ->
                val refundRef = db.collection("refunds").document(refund.id)
                val walletRef = db.collection("wallets").document(refund.userId)
                val orderRef = db.collection("orders").document(refund.orderId)
                val txRef = db.collection("wallet_transactions").document()

                val walletSnap = txn.get(walletRef)
                val orderSnap = txn.get(orderRef)

                if (approve) {
                    val balanceField = if (refund.demoRefund) "demoBalanceKobo" else "balanceKobo"
                    val before = (walletSnap.get(balanceField) as? Number)?.toLong() ?: 0L
                    val after = before + refund.amountKobo
                    val walletUpdates = mutableMapOf<String, Any>(
                        balanceField to after,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!refund.demoRefund) {
                        val totalCred = (walletSnap.get("totalCreditedKobo") as? Number)?.toLong() ?: 0L
                        walletUpdates["totalCreditedKobo"] = totalCred + refund.amountKobo
                    }
                    txn.update(walletRef, walletUpdates)

                    if (orderSnap.exists() && orderSnap.getString("status") != "REFUNDED") {
                        txn.update(
                            orderRef,
                            mapOf(
                                "status" to "REFUNDED",
                                "statusMessage" to "Refunded to ${if (refund.demoRefund) "DEMO" else "NGN"} wallet",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    val refCode = MlaFormatters.generateReference("RFD")
                    txn.set(
                        txRef,
                        mapOf(
                            "userId" to refund.userId,
                            "reference" to refCode,
                            "idempotencyKey" to MlaFormatters.generateIdempotencyKey(),
                            "type" to "REFUND",
                            "channel" to if (refund.demoRefund) "DEMO_SANDBOX" else "ADMIN_ADJUSTMENT",
                            "amountKobo" to refund.amountKobo,
                            "balanceBeforeKobo" to before,
                            "balanceAfterKobo" to after,
                            "status" to "REFUNDED",
                            "demoTransaction" to refund.demoRefund,
                            "description" to "Refund for order ${refund.orderReference}",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                txn.update(
                    refundRef,
                    mapOf(
                        "status" to newStatus,
                        "reviewedBy" to actorUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            logAction(actorRole, if (approve) "APPROVE_REFUND" else "REJECT_REFUND", "REFUND", refund.id, "${refund.orderReference}: ${MlaFormatters.formatNaira(refund.amountKobo)}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveDataPlan(
        existingId: String?,
        networkCode: String,
        planCode: String,
        name: String,
        dataVolume: String,
        validity: String,
        planType: String,
        providerCostNaira: Long,
        sellingPriceNaira: Long,
        active: Boolean,
        actorRole: StaffRole
    ): Result<Unit> {
        if (name.trim().length < 2 || planCode.trim().isEmpty()) {
            return Result.failure(IllegalArgumentException("Plan name and code are required."))
        }
        if (sellingPriceNaira <= 0L || providerCostNaira < 0L) {
            return Result.failure(IllegalArgumentException("Enter valid provider cost and selling price in Naira."))
        }
        val docRef = if (existingId.isNullOrBlank()) {
            db.collection("data_plans").document()
        } else {
            db.collection("data_plans").document(existingId)
        }
        return try {
            if (existingId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "networkCode" to networkCode,
                        "planCode" to planCode.trim().take(60),
                        "name" to name.trim().take(100),
                        "dataVolume" to dataVolume.trim().take(40),
                        "validity" to validity.trim().take(40),
                        "planType" to planType,
                        "providerCostKobo" to providerCostNaira * 100L,
                        "sellingPriceKobo" to sellingPriceNaira * 100L,
                        "active" to active,
                        "catalogPublic" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                logAction(actorRole, "CREATE_DATA_PLAN", "DATA_PLAN", docRef.id, "$networkCode $name @ ₦$sellingPriceNaira")
            } else {
                docRef.update(
                    mapOf(
                        "networkCode" to networkCode,
                        "planCode" to planCode.trim().take(60),
                        "name" to name.trim().take(100),
                        "dataVolume" to dataVolume.trim().take(40),
                        "validity" to validity.trim().take(40),
                        "planType" to planType,
                        "providerCostKobo" to providerCostNaira * 100L,
                        "sellingPriceKobo" to sellingPriceNaira * 100L,
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                logAction(actorRole, "UPDATE_DATA_PLAN", "DATA_PLAN", existingId, "$networkCode $name @ ₦$sellingPriceNaira (active=$active)")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateNetwork(
        network: NetworkDoc,
        active: Boolean,
        dataEnabled: Boolean,
        airtimeEnabled: Boolean,
        actorRole: StaffRole
    ): Result<Unit> {
        val path = "networks/${network.code}"
        return try {
            db.collection("networks").document(network.code).update(
                mapOf(
                    "active" to active,
                    "dataEnabled" to dataEnabled,
                    "airtimeEnabled" to airtimeEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAction(actorRole, "UPDATE_NETWORK", "NETWORK", network.code, "active=$active data=$dataEnabled airtime=$airtimeEnabled")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProviderMetadata(
        provider: VtuProviderDoc,
        baseUrl: String,
        environment: String,
        notes: String,
        actorRole: StaffRole
    ): Result<Unit> {
        val path = "vtu_providers/${provider.id}"
        return try {
            db.collection("vtu_providers").document(provider.id).update(
                mapOf(
                    "baseUrl" to baseUrl.trim().take(200),
                    "environment" to environment,
                    "notes" to notes.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAction(actorRole, "UPDATE_PROVIDER_META", "PROVIDER", provider.id, "${provider.name} env=$environment")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /** Super Admin only: assigns or updates a staff role document in /admins/{uid}. */
    suspend fun assignStaffRole(
        targetUid: String,
        email: String,
        fullName: String,
        role: StaffRole,
        active: Boolean
    ): Result<Unit> {
        val cleanUid = targetUid.trim()
        if (cleanUid.isEmpty() || !cleanUid.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid Firebase Auth UID (alphanumeric, _ or -)."))
        }
        val path = "admins/$cleanUid"
        return try {
            val (actorUid, _) = requireActor()
            val ref = db.collection("admins").document(cleanUid)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "fullName" to fullName.trim().take(100),
                        "role" to role.name,
                        "active" to active,
                        "assignedBy" to actorUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "uid" to cleanUid,
                        "email" to email.trim().take(160),
                        "fullName" to fullName.trim().take(100),
                        "role" to role.name,
                        "active" to active,
                        "assignedBy" to actorUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAction(StaffRole.SUPER_ADMIN, "ASSIGN_STAFF_ROLE", "ADMIN", cleanUid, "$email -> ${role.name} (active=$active)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun logAction(
        actorRole: StaffRole,
        action: String,
        targetType: String,
        targetId: String,
        details: String
    ) {
        val path = "admin_logs"
        try {
            val (uid, email) = requireActor()
            db.collection("admin_logs").document().set(
                mapOf(
                    "actorUid" to uid,
                    "actorEmail" to email.take(160),
                    "actorRole" to actorRole.name,
                    "action" to action.take(80),
                    "targetType" to targetType.take(40),
                    "targetId" to targetId.take(128),
                    "details" to details.take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
        }
    }

    fun buildOrdersCsv(orders: List<OrderDoc>): String {
        val sb = StringBuilder()
        sb.appendLine("Reference,Category,Network,Plan,Phone,SellingPriceNGN,ProviderCostNGN,ProfitNGN,Status,Mode,Provider,TimestampWAT")
        for (o in orders) {
            fun esc(s: String): String {
                val safe = if (s.isNotEmpty() && s[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
                    "'$s"
                } else {
                    s
                }
                return "\"${safe.replace("\"", "\"\"")}\""
            }
            sb.appendLine(
                listOf(
                    esc(o.reference),
                    esc(o.serviceCategory),
                    esc(o.networkCode),
                    esc(o.planName),
                    esc(o.phoneNumber),
                    String.format(java.util.Locale.US, "%.2f", o.sellingPriceKobo / 100.0),
                    String.format(java.util.Locale.US, "%.2f", o.providerCostKobo / 100.0),
                    String.format(java.util.Locale.US, "%.2f", o.profitKobo / 100.0),
                    esc(o.status),
                    if (o.demoOrder) "DEMO" else "LIVE",
                    esc(o.providerName),
                    esc(MlaFormatters.formatLagosTime(o.createdAt))
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun <T> observeCollection(
        collection: String,
        mapper: (com.google.firebase.firestore.QuerySnapshot) -> List<T>
    ): Flow<List<T>> = flow {
        val (uid, _) = requireActor()
        emitAll(
            db.collection(collection).snapshots()
                .map(mapper)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collection)
                    }
                    throw error
                }
        )
    }
}
