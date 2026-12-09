package com.mohamedsameer.recordlab.services

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.mohamedsameer.recordlab.BuildConfig
import com.mohamedsameer.recordlab.model.J
import com.razorpay.Checkout
import com.razorpay.PaymentData
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.Date

/**
 * Paid plans, the same as the web: a one-time Razorpay payment of ₹50 (Basic, 100 records) or ₹100 (Pro, unlimited)
 * buys 30 days; paying again adds 30 days to the end. The server (`/api/billing/order`, `/verify`, `/plan`) prices
 * the order, checks Razorpay's signature and grants the plan as a RevenueCat entitlement on the Firebase uid, so a
 * plan bought here, on the web or on an iPhone follows the account everywhere. Without a plan an account keeps
 * [Plan.FREE] limit records. Existing records are never removed or locked; a full account just can't save new ones.
 */
class SubscriptionStore(private val context: Context) {
    enum class Plan(val id: String, val limit: Int?, val label: String, val rupees: Int) {
        FREE("free", 15, "Free", 0),
        BASIC("basic", 100, "Basic", 50),
        PRO("pro", null, "Pro", 100),
    }

    class CheckoutError(message: String) : Exception(message)

    /** Plans are on: Firebase is bundled and the server's "Charge for plans" switch is on. */
    var enabled by mutableStateOf(false); private set
    var plan by mutableStateOf(Plan.FREE); private set
    /** When the current plan ends. */
    var expires by mutableStateOf<Date?>(null); private set
    /** Where the plan came from: "web" (Razorpay, here or in a browser), "app_store", "promo"… */
    var store by mutableStateOf<String?>(null); private set
    var loaded by mutableStateOf(false); private set
    /** The server couldn't read the plan: never block a save on a guess. */
    private var unknown = false

    init {
        if (BuildConfig.HAS_FIREBASE) runCatching { Checkout.preload(context.applicationContext) }
    }

    private fun user() = if (!BuildConfig.HAS_FIREBASE || FirebaseApp.getApps(context).isEmpty()) null else FirebaseAuth.getInstance().currentUser

    private suspend fun call(path: String, body: J? = null): Pair<Int, J> {
        val token = user()?.getIdToken(false)?.await()?.token ?: throw CheckoutError("Sign in to choose a plan.")
        return withContext(Dispatchers.IO) {
            val c = URL("${Site.URL}$path").openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.stringify().toByteArray()) }
            }
            val s = c.responseCode
            val text = ((if (s in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: "{}")
            s to runCatching { J.parse(text) }.getOrDefault(J.Obj(emptyMap()))
        }
    }

    /** Reads the signed-in person's plan from the server (which asks RevenueCat). Signed out: Free, plans off. */
    suspend fun refresh() {
        if (user() == null) { reset(); return }
        runCatching {
            val (status, json) = call("/api/billing/plan")
            android.util.Log.i("RecordLab", "billing/plan $status enabled=${json["enabled"]?.bool} unknown=${json["unknown"]?.bool} error=${json["error"]?.string}")
            if (status != 200) return@runCatching
            enabled = json["enabled"]?.bool ?: false
            unknown = json["unknown"]?.bool ?: false
            val p = json["plan"]?.obj
            plan = Plan.entries.firstOrNull { it.id == p?.get("plan")?.string } ?: Plan.FREE
            expires = p?.get("expiresAt")?.string?.let { runCatching { Date.from(Instant.parse(it)) }.getOrNull() }
            store = p?.get("store")?.string
        }.onFailure { android.util.Log.w("RecordLab", "billing/plan failed: ${it.javaClass.simpleName}: ${it.message}") }
        loaded = true
    }

    fun reset() { enabled = false; plan = Plan.FREE; expires = null; store = null; unknown = false; loaded = true }

    /** Room for one more record when the account has [count] already. */
    fun canCreate(count: Int): Boolean {
        val limit = plan.limit ?: return true
        return !enabled || unknown || count < limit
    }

    /**
     * Pays for [target] with Razorpay Checkout, then confirms the payment on the server. Returns the plan's new end
     * date, or null if the person closed the payment window. Throws [CheckoutError] with a message to show.
     */
    suspend fun checkout(activity: Activity, target: Plan): Date? {
        val u = user() ?: throw CheckoutError("Sign in to choose a plan.")
        val (status, order) = call("/api/billing/order", J.of("plan" to J.Str(target.id)))
        val orderId = order["orderId"]?.string
        if (status !in 200..299 || orderId == null) throw CheckoutError(message(order["error"]?.string))

        val result = RazorpayBridge.start()
        val options = JSONObject().apply {
            put("name", "Record Lab")
            put("description", "${target.label}, 30 days")
            put("order_id", orderId)
            put("amount", order["amount"]?.number?.toLong() ?: (target.rupees * 100L))
            put("currency", order["currency"]?.string ?: "INR")
            put("theme", JSONObject().put("color", "#C2410C"))
            put("prefill", JSONObject().put("email", u.email ?: "").put("name", u.displayName ?: ""))
        }
        Checkout().apply { setKeyID(order["keyId"]?.string ?: "") }.open(activity, options)
        val paid = result.await() ?: return null

        val (vs, v) = call("/api/billing/verify", J.of("orderId" to J.Str(paid.orderId ?: orderId), "paymentId" to J.Str(paid.paymentId ?: ""), "signature" to J.Str(paid.signature ?: "")))
        val error = v["error"]?.string
        val end = v["expiresAt"]?.string?.let { runCatching { Date.from(Instant.parse(it)) }.getOrNull() }
        refresh()
        if (error == "processing") return expires ?: Date()
        if (vs !in 200..299 || end == null) throw CheckoutError(message(if (error == "not_paid") "not_paid" else "verify_failed"))
        return end
    }

    /** The web's CHECKOUT_MESSAGES. */
    private fun message(code: String?) = when (code) {
        "sign_in" -> "Sign in to choose a plan."
        "plans_off" -> "Paid plans aren't open right now."
        "not_configured" -> "Payments aren't set up on the server yet."
        "not_paid" -> "Razorpay hasn't confirmed this payment yet. If money left your account it will show up here within a few minutes."
        "verify_failed" -> "Your payment went through but we couldn't confirm it yet. Don't pay again: your plan switches on within a few minutes."
        else -> "Razorpay didn't answer. Try again in a moment."
    }
}

/** Carries Razorpay's activity callbacks (MainActivity implements the listener) back to the waiting checkout. */
object RazorpayBridge {
    data class Paid(val orderId: String?, val paymentId: String?, val signature: String?)

    private var pending: CompletableDeferred<Paid?>? = null

    fun start(): CompletableDeferred<Paid?> {
        pending?.complete(null)
        return CompletableDeferred<Paid?>().also { pending = it }
    }

    fun success(paymentId: String?, data: PaymentData?) {
        pending?.complete(Paid(data?.orderId, data?.paymentId ?: paymentId, data?.signature)); pending = null
    }

    /** Code 0 (Checkout.PAYMENT_CANCELED) is the person closing the window: not an error. */
    fun error(code: Int, response: String?) {
        val p = pending ?: return
        pending = null
        if (code == Checkout.PAYMENT_CANCELED) p.complete(null)
        else p.completeExceptionally(SubscriptionStore.CheckoutError(
            if (code == Checkout.NETWORK_ERROR) "No connection. Check your internet and try again." else "The payment didn't go through. You weren't charged.",
        ))
    }
}
