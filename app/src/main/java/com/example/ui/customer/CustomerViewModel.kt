package com.example.ui.customer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DataPlanDoc
import com.example.data.DefaultCatalog
import com.example.data.MlaRepository
import com.example.data.NetworkDoc
import com.example.data.NotificationDoc
import com.example.data.OrderDoc
import com.example.data.PaymentGateway
import com.example.data.PaymentRecordDoc
import com.example.data.RefundDoc
import com.example.data.ServiceCategory
import com.example.data.StaffRole
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.WalletDoc
import com.example.data.WalletTransactionDoc
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CustomerViewModel(
    private val repository: MlaRepository
) : ViewModel() {

    val staffRole: StateFlow<StaffRole?> = repository.observeStaffRole()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lastCreatedOrder = MutableStateFlow<OrderDoc?>(null)
    val lastCreatedOrder: StateFlow<OrderDoc?> = _lastCreatedOrder.asStateFlow()

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeProfile().asUiState("Failed to load profile")

    val walletState: StateFlow<UiState<WalletDoc?>> =
        repository.observeWallet().asUiState("Failed to load wallet")

    val ordersState: StateFlow<UiState<List<OrderDoc>>> =
        repository.observeOrders().asUiState("Failed to load orders")

    val walletTxState: StateFlow<UiState<List<WalletTransactionDoc>>> =
        repository.observeWalletTransactions().asUiState("Failed to load wallet ledger")

    val paymentRecordsState: StateFlow<UiState<List<PaymentRecordDoc>>> =
        repository.observePaymentRecords().asUiState("Failed to load payment records")

    val refundsState: StateFlow<UiState<List<RefundDoc>>> =
        repository.observeRefunds().asUiState("Failed to load refunds")

    val notificationsState: StateFlow<UiState<List<NotificationDoc>>> =
        repository.observeNotifications().asUiState("Failed to load notifications")

    val networksState: StateFlow<List<NetworkDoc>> =
        repository.observeNetworks()
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(DefaultCatalog.defaultNetworks)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DefaultCatalog.defaultNetworks)

    val dataPlansState: StateFlow<List<DataPlanDoc>> =
        repository.observeDataPlans()
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(DefaultCatalog.defaultDataPlans)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DefaultCatalog.defaultDataPlans)

    init {
        viewModelScope.launch {
            repository.ensureCustomerBootstrap()
        }
    }

    suspend fun verifyAdminReauth(): Result<StaffRole> = repository.verifyActiveStaffOnServer()

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun dismissOrderReceipt() {
        _lastCreatedOrder.value = null
    }

    fun updateProfile(fullName: String, phoneNumber: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateProfile(fullName, phoneNumber)
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "Profile updated successfully." },
                onFailure = { it.message ?: "Failed to update profile." }
            )
        }
    }

    fun fundWallet(gateway: PaymentGateway, amountNaira: Long) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = if (gateway == PaymentGateway.DEMO_SANDBOX) {
                repository.fundDemoSandboxWallet(amountNaira)
            } else {
                repository.initiateRealGatewayFunding(gateway, amountNaira)
            }
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { ref ->
                    if (gateway == PaymentGateway.DEMO_SANDBOX) {
                        "DEMO Sandbox wallet credited with ₦$amountNaira. Ref: $ref"
                    } else {
                        "${gateway.label} payment reference $ref logged as PENDING awaiting server verification."
                    }
                },
                onFailure = { it.message ?: "Wallet funding failed." }
            )
        }
    }

    fun submitDataOrder(plan: DataPlanDoc, phoneNumber: String, idempotencyKey: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.submitVtuOrder(
                serviceCategory = ServiceCategory.DATA,
                networkCode = plan.networkCode,
                planId = plan.id,
                planName = plan.name,
                planCode = plan.planCode,
                phoneNumber = phoneNumber,
                sellingPriceKobo = plan.sellingPriceKobo,
                providerCostKobo = plan.providerCostKobo,
                idempotencyKey = idempotencyKey
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { order ->
                    _lastCreatedOrder.value = order
                },
                onFailure = { err ->
                    _actionMessage.value = err.message ?: "Unable to submit data order."
                }
            )
        }
    }

    fun submitAirtimeOrder(networkCode: String, amountNaira: Long, phoneNumber: String, idempotencyKey: String) {
        if (amountNaira !in 50L..50_000L) {
            _actionMessage.value = "Airtime amount must be between ₦50 and ₦50,000."
            return
        }
        val sellingKobo = amountNaira * 100L
        // Standard 3% wholesale airtime provider discount example (actual cost updated once provider API connects)
        val costKobo = (sellingKobo * 97L) / 100L
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.submitVtuOrder(
                serviceCategory = ServiceCategory.AIRTIME,
                networkCode = networkCode,
                planId = "airtime_${networkCode.lowercase()}",
                planName = "$networkCode Airtime ₦$amountNaira",
                planCode = "${networkCode}-VTU",
                phoneNumber = phoneNumber,
                sellingPriceKobo = sellingKobo,
                providerCostKobo = costKobo,
                idempotencyKey = idempotencyKey
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { order ->
                    _lastCreatedOrder.value = order
                },
                onFailure = { err ->
                    _actionMessage.value = err.message ?: "Unable to submit airtime order."
                }
            )
        }
    }

    fun requestRefund(order: OrderDoc, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.requestRefund(order, reason)
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "Refund request submitted for ${order.reference}." },
                onFailure = { it.message ?: "Failed to submit refund request." }
            )
        }
    }

    fun markNotificationRead(notifId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notifId)
        }
    }

    fun checkOrderStatus(reference: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.checkOrderStatus(reference)
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "${it.status.label}: ${it.message}" },
                onFailure = { it.message ?: "Unable to query order status from server." }
            )
        }
    }

    private fun <T> Flow<T>.asUiState(fallbackMsg: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(UiState.Error(root.message ?: fallbackMsg))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
