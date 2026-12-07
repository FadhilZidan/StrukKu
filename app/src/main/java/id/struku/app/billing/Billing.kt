package id.struku.app.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import id.struku.app.BuildConfig
import id.struku.app.CrashLog
import id.struku.app.StruKuApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Premium lewat Google Play Billing (langganan [BuildConfig.PREMIUM_PRODUCT_ID]).
 * Produk harus dibuat dulu di Play Console dan aplikasi diunggah ke jalur testing; sebelum itu
 * [state] berisi pesan "belum tersedia" dan tidak ada yang rusak.
 */
class Billing(private val context: Context) {
    sealed interface State {
        data object Loading : State
        data class Ready(val price: String, val period: String) : State
        data class Unavailable(val reason: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Loading)
    val state: StateFlow<State> = _state.asStateFlow()
    private var details: ProductDetails? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener { result, purchases -> if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases.orEmpty()) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    fun connect() {
        if (client.isReady) { refresh(); return }
        runCatching {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) refresh()
                    else _state.value = State.Unavailable("Google Play Billing tidak tersedia (${result.debugMessage.ifBlank { "kode ${result.responseCode}" }})")
                }
                override fun onBillingServiceDisconnected() {
                    _state.value = State.Unavailable("Koneksi ke Google Play terputus. Coba buka lagi.")
                }
            })
        }.onFailure { _state.value = State.Unavailable("Google Play tidak tersedia di perangkat ini") }
    }

    private fun refresh() {
        // Cek langganan yang sudah dimiliki (misalnya setelah instal ulang).
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases, fromQuery = true)
        }
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(BuildConfig.PREMIUM_PRODUCT_ID)
                    .setProductType(BillingClient.ProductType.SUBS)
                    .build()
            )
        ).build()
        client.queryProductDetailsAsync(params) { result, list ->
            val pd = list.firstOrNull()
            val phase = pd?.subscriptionOfferDetails?.firstOrNull()?.pricingPhases?.pricingPhaseList?.lastOrNull()
            if (result.responseCode == BillingClient.BillingResponseCode.OK && pd != null && phase != null) {
                details = pd
                _state.value = State.Ready(phase.formattedPrice, periodLabel(phase.billingPeriod))
            } else {
                _state.value = State.Unavailable("Produk \"${BuildConfig.PREMIUM_PRODUCT_ID}\" belum dibuat di Play Console")
            }
        }
    }

    fun buy(activity: Activity): Boolean {
        val pd = details ?: return false
        val offer = pd.subscriptionOfferDetails?.firstOrNull() ?: return false
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(
            listOf(
                BillingFlowParams.ProductDetailsParams.newBuilder()
                    .setProductDetails(pd)
                    .setOfferToken(offer.offerToken)
                    .build()
            )
        ).build()
        return client.launchBillingFlow(activity, params).responseCode == BillingClient.BillingResponseCode.OK
    }

    private fun handle(purchases: List<Purchase>, fromQuery: Boolean = false) {
        val active = purchases.filter {
            it.purchaseState == Purchase.PurchaseState.PURCHASED && BuildConfig.PREMIUM_PRODUCT_ID in it.products
        }
        active.filter { !it.isAcknowledged }.forEach { p ->
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { r ->
                if (r.responseCode != BillingClient.BillingResponseCode.OK) CrashLog.note("billing-ack", IllegalStateException(r.debugMessage))
            }
        }
        // Hasil query adalah daftar lengkap: kosong berarti langganan sudah berakhir.
        if (active.isNotEmpty() || fromQuery) scope.launch { StruKuApp.instance.prefs.setPremium(active.isNotEmpty()) }
    }

    fun close() = runCatching { client.endConnection() }

    private fun periodLabel(iso: String) = when (iso) {
        "P1W" -> "minggu"
        "P1M" -> "bulan"
        "P3M" -> "3 bulan"
        "P6M" -> "6 bulan"
        "P1Y" -> "tahun"
        else -> iso
    }
}
