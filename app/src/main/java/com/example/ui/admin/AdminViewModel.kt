package com.example.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminLogDoc
import com.example.data.AdminRepository
import com.example.data.AdminRoleDoc
import com.example.data.DataPlanDoc
import com.example.data.NetworkDoc
import com.example.data.OrderDoc
import com.example.data.RefundDoc
import com.example.data.StaffRole
import com.example.data.TxStatus
import com.example.data.UserProfile
import com.example.data.VtuProviderDoc
import com.example.data.WalletDoc
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FinancialSummary(
    val totalOrders: Int,
    val successfulOrders: Int,
    val pendingOrders: Int,
    val failedOrders: Int,
    val refundedOrders: Int,
    val totalRevenueKobo: Long,
    val totalProviderCostKobo: Long,
    val grossProfitKobo: Long,
    val totalRefundedKobo: Long,
    val dailySalesKobo: Long,
    val weeklySalesKobo: Long,
    val monthlySalesKobo: Long,
    val successRatePercent: Double
)

class AdminViewModel(
    private val repository: AdminRepository,
    val staffRole: StaffRole,
    private val dynamicGateway: com.example.data.DynamicVtuProviderGateway? = null
) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isCheckingServer = MutableStateFlow(false)
    val isCheckingServer: StateFlow<Boolean> = _isCheckingServer.asStateFlow()

    private val _lastHealthResult = MutableStateFlow<com.example.data.ServerHealthResult?>(null)
    val lastHealthResult: StateFlow<com.example.data.ServerHealthResult?> = _lastHealthResult.asStateFlow()

    val users: StateFlow<List<UserProfile>> = repository.observeAllUsers().safeListState()
    val wallets: StateFlow<List<WalletDoc>> = repository.observeAllWallets().safeListState()
    val orders: StateFlow<List<OrderDoc>> = repository.observeAllOrders().safeListState()
    val dataPlans: StateFlow<List<DataPlanDoc>> = repository.observeAllDataPlans().safeListState()
    val networks: StateFlow<List<NetworkDoc>> = repository.observeAllNetworks().safeListState()
    val refunds: StateFlow<List<RefundDoc>> = repository.observeAllRefunds().safeListState()
    val paymentRecords: StateFlow<List<com.example.data.PaymentRecordDoc>> = repository.observeAllPaymentRecords().safeListState()
    val providers: StateFlow<List<VtuProviderDoc>> = repository.observeAllProviders().safeListState()
    val staffList: StateFlow<List<AdminRoleDoc>> = repository.observeAllStaff().safeListState()
    val adminLogs: StateFlow<List<AdminLogDoc>> = repository.observeAdminLogs().safeListState()

    val canManageCatalogAndFinance: Boolean
        get() = staffRole in setOf(StaffRole.SUPER_ADMIN, StaffRole.ADMIN, StaffRole.FINANCE_MANAGER)

    val isSuperAdmin: Boolean
        get() = staffRole == StaffRole.SUPER_ADMIN

    init {
        viewModelScope.launch {
            repository.logAction(
                actorRole = staffRole,
                action = "ADMIN_PORTAL_UNLOCKED",
                targetType = "SYSTEM",
                targetId = "admin_portal",
                details = "Authorized session verified and unlocked (${staffRole.name})"
            )
            if (canManageCatalogAndFinance) {
                repository.seedCatalogIfEmpty(staffRole)
            }
        }
        viewModelScope.launch {
            providers.collect { list ->
                val primary = list.firstOrNull { it.id == "vtu_primary" }
                if (primary != null) {
                    dynamicGateway?.configure(primary.baseUrl, primary.environment)
                }
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    /** Computes actual financial metrics strictly from recorded sellingPriceKobo & providerCostKobo. */
    fun computeSummary(orderList: List<OrderDoc>, includeDemo: Boolean): FinancialSummary {
        val filtered = if (includeDemo) orderList else orderList.filter { !it.demoOrder }
        val nowSec = System.currentTimeMillis() / 1000L
        val dayAgo = nowSec - 86_400L
        val weekAgo = nowSec - 7 * 86_400L
        val monthAgo = nowSec - 30 * 86_400L

        val successful = filtered.filter { it.status == TxStatus.SUCCESSFUL.name }
        val pending = filtered.filter { it.status == TxStatus.PENDING.name || it.status == TxStatus.PROCESSING.name }
        val failed = filtered.filter { it.status == TxStatus.FAILED.name }
        val refunded = filtered.filter { it.status == TxStatus.REFUNDED.name }

        val revenue = successful.sumOf { it.sellingPriceKobo }
        val cost = successful.sumOf { it.providerCostKobo }
        val profit = revenue - cost
        val refundSum = refunded.sumOf { it.sellingPriceKobo }

        val daily = successful.filter { (it.createdAt?.seconds ?: 0L) >= dayAgo }.sumOf { it.sellingPriceKobo }
        val weekly = successful.filter { (it.createdAt?.seconds ?: 0L) >= weekAgo }.sumOf { it.sellingPriceKobo }
        val monthly = successful.filter { (it.createdAt?.seconds ?: 0L) >= monthAgo }.sumOf { it.sellingPriceKobo }

        val rate = if (filtered.isEmpty()) 0.0 else (successful.size * 100.0) / filtered.size

        return FinancialSummary(
            totalOrders = filtered.size,
            successfulOrders = successful.size,
            pendingOrders = pending.size,
            failedOrders = failed.size,
            refundedOrders = refunded.size,
            totalRevenueKobo = revenue,
            totalProviderCostKobo = cost,
            grossProfitKobo = profit,
            totalRefundedKobo = refundSum,
            dailySalesKobo = daily,
            weeklySalesKobo = weekly,
            monthlySalesKobo = monthly,
            successRatePercent = rate
        )
    }

    fun updateOrderStatus(order: OrderDoc, newStatus: TxStatus, providerRef: String?, note: String) {
        if (!canManageCatalogAndFinance) {
            _message.value = "Your role (${staffRole.label}) has read-only access to order status."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateOrderStatus(order, newStatus, providerRef, note, staffRole)
            _isBusy.value = false
            _message.value = res.fold(
                onSuccess = { "Order ${order.reference} updated to ${newStatus.label}." },
                onFailure = { it.message ?: "Failed to update order." }
            )
        }
    }

    fun toggleUserStatus(user: UserProfile) {
        if (!canManageCatalogAndFinance) {
            _message.value = "Insufficient role permission."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.toggleUserAccountStatus(user, staffRole)
            _isBusy.value = false
            _message.value = res.fold(
                onSuccess = { "Account status updated for ${user.fullName}." },
                onFailure = { it.message ?: "Failed to update account status." }
            )
        }
    }

    fun toggleWalletLock(wallet: WalletDoc) {
        if (!canManageCatalogAndFinance) {
            _message.value = "Insufficient role permission."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.toggleWalletLock(wallet, staffRole)
            _isBusy.value = false
            _message.value = res.fold(
                onSuccess = { if (wallet.locked) "Wallet unlocked." else "Wallet locked." },
                onFailure = { it.message ?: "Failed to update wallet lock." }
            )
        }
    }

    fun processRefund(refund: RefundDoc, approve: Boolean) {
        if (!canManageCatalogAndFinance) {
            _message.value = "Insufficient role permission."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.processRefund(refund, approve, staffRole)
            _isBusy.value = false
            _message.value = res.fold(
                onSuccess = { if (approve) "Refund approved & credited atomically." else "Refund rejected." },
                onFailure = { it.message ?: "Failed to process refund." }
            )
        }
    }

    fun verifyPaymentRecord(record: com.example.data.PaymentRecordDoc, approve: Boolean) {
        if (!canManageCatalogAndFinance) {
            _message.value = "Insufficient role permission."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.verifyPaymentRecord(record, approve, "", staffRole)
            _isBusy.value = false
            _message.value = res.fold(
                onSuccess = {
                    if (approve) "Verified ${record.reference} & credited NGN wallet."
                    else "Marked ${record.reference} as failed."
                },
                onFailure = { it.message ?: "Failed to update payment record." }
            )
        }
    }

    fun saveDataPlan(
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
    ) {
        if (!canManageCatalogAndFinance) {
            _message.value = "Insufficient role permission."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveDataPlan(
                existingId, networkCode, planCode, name, dataVolume, validity,
                planType, providerCostNaira, sellingPriceNaira, active, staffRole
            )
            _isBusy.value = false
            _message.value = res.fold(
                onSuccess = { "Data plan saved." },
                onFailure = { it.message ?: "Failed to save data plan." }
            )
        }
    }

    fun updateNetwork(network: NetworkDoc, active: Boolean, dataEnabled: Boolean, airtimeEnabled: Boolean) {
        if (!canManageCatalogAndFinance) return
        viewModelScope.launch {
            val res = repository.updateNetwork(network, active, dataEnabled, airtimeEnabled, staffRole)
            _message.value = res.fold(
                onSuccess = { "${network.name} updated." },
                onFailure = { it.message ?: "Failed to update network." }
            )
        }
    }

    fun updateProvider(provider: VtuProviderDoc, baseUrl: String, environment: String, notes: String) {
        if (!canManageCatalogAndFinance) return
        val cleanUrl = baseUrl.trim()
        if (environment != "DEMO" && cleanUrl.isNotEmpty() && !com.example.data.BackendClientFactory.isValidHttpsUrl(cleanUrl)) {
            _message.value = "Server URL must begin with https:// for SANDBOX or LIVE mode."
            return
        }
        viewModelScope.launch {
            val res = repository.updateProviderMetadata(provider, cleanUrl, environment, notes, staffRole)
            if (res.isSuccess && provider.id == "vtu_primary") {
                dynamicGateway?.configure(cleanUrl, environment)
            }
            _message.value = res.fold(
                onSuccess = {
                    if (provider.id == "vtu_primary" && environment != "DEMO" && com.example.data.BackendClientFactory.isValidHttpsUrl(cleanUrl)) {
                        "Backend server URL saved ($environment). Tap Test Connection to verify /health."
                    } else {
                        "${provider.name} metadata saved."
                    }
                },
                onFailure = { it.message ?: "Failed to update provider." }
            )
        }
    }

    fun testServerConnection(baseUrl: String) {
        viewModelScope.launch {
            _isCheckingServer.value = true
            val result = com.example.data.BackendClientFactory.pingHealth(baseUrl)
            _lastHealthResult.value = result
            _isCheckingServer.value = false
            _message.value = if (result.reachable) {
                "Connected: ${result.detail}"
            } else {
                "Server check failed: ${result.detail}"
            }
        }
    }

    fun assignStaffRole(uid: String, email: String, fullName: String, role: StaffRole, active: Boolean) {
        if (!isSuperAdmin) {
            _message.value = "Only Super Admin can create administrators and assign permissions."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.assignStaffRole(uid, email, fullName, role, active)
            _isBusy.value = false
            _message.value = res.fold(
                onSuccess = { "Assigned ${role.label} to $email." },
                onFailure = { it.message ?: "Failed to assign staff role." }
            )
        }
    }

    fun exportOrdersCsv(): String = repository.buildOrdersCsv(orders.value)

    private fun <T> Flow<List<T>>.safeListState(): StateFlow<List<T>> =
        catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            _message.value = (fsErr ?: error).message ?: "Permission denied or network error."
            emit(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
}
