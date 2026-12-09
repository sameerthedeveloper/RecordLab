package com.mohamedsameer.recordlab

import android.content.Intent
import android.content.IntentSender
import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.mohamedsameer.recordlab.print.ConsentLauncher
import com.mohamedsameer.recordlab.services.RazorpayBridge
import com.mohamedsameer.recordlab.services.WebBridge
import com.razorpay.PaymentData
import com.razorpay.PaymentResultWithDataListener
import com.mohamedsameer.recordlab.ui.RecordLabTheme
import com.mohamedsameer.recordlab.ui.RootScreen
import com.mohamedsameer.recordlab.ui.SharedRef

class MainActivity : ComponentActivity(), PaymentResultWithDataListener {
    private var consentDone: ((Boolean) -> Unit)? = null
    private val consent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        consentDone?.invoke(r.resultCode == RESULT_OK); consentDone = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setBars(dark = true)
        val app = application as RecordLabApp
        ConsentLauncher.launch = { sender: IntentSender, done: (Boolean) -> Unit ->
            consentDone = done
            consent.launch(IntentSenderRequest.Builder(sender).build())
        }
        setContent {
            RecordLabTheme { RootScreen(app.model, app.router) { ready -> setBars(dark = !ready) } }
        }
        WebBridge.attach(this)
        if (savedInstanceState == null) handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    // Razorpay Checkout reports back to the activity that opened it.
    override fun onPaymentSuccess(paymentId: String?, data: PaymentData?) = RazorpayBridge.success(paymentId, data)
    override fun onPaymentError(code: Int, response: String?, data: PaymentData?) = RazorpayBridge.error(code, response)

    /** Light bar icons over the slate splash, dark icons on the app's light pages. */
    private fun setBars(dark: Boolean) {
        val style = if (dark) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
        enableEdgeToEdge(style, style)
    }

    private fun handle(intent: Intent?) {
        val data = intent?.dataString ?: return
        SharedRef.parse(data)?.let { (application as RecordLabApp).router.shared = it }
    }
}
