package com.mohamedsameer.recordlab.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mohamedsameer.recordlab.RecordLabApp
import com.mohamedsameer.recordlab.services.AppModel
import com.mohamedsameer.recordlab.services.SubscriptionStore
import com.mohamedsameer.recordlab.services.SubscriptionStore.Plan
import kotlinx.coroutines.launch
import java.text.DateFormat

private const val TERMS = "https://record-lab.vercel.app/terms"
private const val PRIVACY = "https://record-lab.vercel.app/privacy"
private fun price(p: Plan) = "₹${p.rupees}"
private val dateFmt get() = DateFormat.getDateInstance(DateFormat.MEDIUM)

/** Why the paywall opened when a save hits the limit, or null if there's room. */
fun planGate(store: SubscriptionStore, count: Int): String? {
    if (store.canCreate(count)) return null
    val limit = store.plan.limit ?: return null
    return if (store.plan == Plan.FREE) "You've used all $limit free records. Pick a plan to save more."
    else "Your ${store.plan.label} plan holds $limit records. Move to Pro for unlimited."
}

/**
 * The paywall, in the app's own look: graph paper, serif headings, two plan cards drawn as stacks of record
 * sheets. Pays with Razorpay (UPI, cards, netbanking) for 30 days, the same as the web.
 */
@Composable
fun PlansSheet(model: AppModel, reason: String? = null, onDismiss: () -> Unit) {
    val store = RecordLabApp.instance.plans
    val activity = LocalActivity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choice by remember { mutableStateOf(if (store.plan == Plan.BASIC) Plan.BASIC else Plan.PRO) }
    var buying by remember { mutableStateOf(false) }
    val used = model.documents?.size ?: 0
    val signedIn = model.user?.isDemo == false

    LaunchedEffect(Unit) { store.refresh() }

    fun buy() {
        val a = activity ?: return
        buying = true
        scope.launch {
            try {
                store.checkout(a, choice)?.let { end ->
                    model.show("You're on ${store.plan.label} until ${dateFmt.format(end)}. Thanks!")
                    onDismiss()
                }
            } catch (e: Exception) { model.show(e.message ?: "The payment didn't go through. You weren't charged.") }
            buying = false
        }
    }

    // Paying for the plan you're on adds 30 days after its end, as on the web.
    val buyLabel = when {
        !signedIn -> "Sign in to choose a plan"
        store.loaded && !store.enabled -> "Plans aren't open right now"
        store.plan == choice -> "Add 30 days for ${price(choice)}"
        else -> "Pay ${price(choice)} for 30 days"
    }

    Sheet(onDismiss = { if (!buying) onDismiss() }) {
        Column(Modifier.heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp - 300).dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            // Header
            Column(Modifier.padding(horizontal = 4.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                reason?.let {
                    T(it, Typeface.text(13f, FontWeight.SemiBold), Palette.accentInk,
                        Modifier.padding(bottom = 6.dp).clip(RoundedCornerShape(10.dp)).background(Palette.accentSoft).padding(horizontal = 12.dp, vertical = 8.dp))
                }
                T("More room for\nyour records", Typeface.display(34f, tracking = -0.6f))
                val limit = store.plan.limit
                if (limit != null) {
                    T("${store.plan.label} holds $limit. You've saved $used.", Typeface.text(14f), Palette.inkSoft)
                    RoomMeter(used, limit, Modifier.padding(top = 6.dp))
                } else T("You're on Pro, with no limit.", Typeface.text(14f), Palette.inkSoft)
            }
            Column(Modifier.padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PlanCard(Plan.BASIC, "Up to ${Plan.BASIC.limit} records", 2, price(Plan.BASIC), true, store.plan == Plan.BASIC, choice == Plan.BASIC) { choice = Plan.BASIC }
                PlanCard(Plan.PRO, "Unlimited records", 4, price(Plan.PRO), true, store.plan == Plan.PRO, choice == Plan.PRO) { choice = Plan.PRO }
            }
            T("Every plan keeps PDF, print, share links and the AI assistant. A plan only changes how many records you can save. Records you already have are never removed.",
                Typeface.text(13f), Palette.inkSoft, Modifier.padding(top = 16.dp, start = 4.dp, end = 4.dp))
        }

        // Footer
        Column(
            Modifier.fillMaxWidth().background(Palette.paper).border(1.dp, Palette.line, RoundedCornerShape(0.dp)).padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val canBuy = !buying && signedIn && store.enabled
            PrimaryButton(::buy, Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = canBuy) {
                if (buying) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                else Text(buyLabel, style = Typeface.text(16f, FontWeight.SemiBold))
            }
            T("One payment through Razorpay (UPI, cards, netbanking) for 30 days. It doesn't renew on its own; pay again any time to add 30 more days.",
                Typeface.text(11f), Palette.inkSoft.copy(alpha = 0.8f), Modifier.fillMaxWidth().padding(horizontal = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                val link = Typeface.text(12.5f, FontWeight.SemiBold)
                T("Terms", link, Palette.accent, Modifier.clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TERMS))) }.padding(vertical = 6.dp))
                T("Privacy", link, Palette.accent, Modifier.clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY))) }.padding(vertical = 6.dp))
            }
        }
    }
}

/** One plan, drawn as a small stack of ruled record sheets: more sheets, more room. */
@Composable
private fun PlanCard(plan: Plan, detail: String, sheets: Int, price: String?, enabled: Boolean, current: Boolean, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val edge by animateColorAsState(if (selected) Palette.accent else Palette.line, label = "edge")
    val width by animateDpAsState(if (selected) 2.dp else 1.dp, label = "width")
    Row(
        Modifier.fillMaxWidth()
            .softShadow(shape, if (selected) 18.dp else 10.dp, if (selected) 12.dp else 6.dp, if (selected) 0.16f else 0.08f)
            .clip(shape).background(Color.White).border(width, edge, shape)
            .pressable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SheetStack(sheets, plan == Plan.PRO, Modifier.size(54.dp, 62.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T(plan.label, Typeface.display(21f))
                if (current) T("Current", Typeface.text(11f, FontWeight.Bold), Palette.accentInk,
                    Modifier.clip(CircleShape).background(Palette.accentSoft).padding(horizontal = 7.dp, vertical = 2.dp))
            }
            T(detail, Typeface.text(13.5f), Palette.inkSoft)
        }
        Column(horizontalAlignment = Alignment.End) {
            when {
                price != null -> {
                    T(price, Typeface.text(17f, FontWeight.Bold))
                    T("30 days", Typeface.text(11.5f), Palette.inkSoft)
                }
                enabled -> CircularProgressIndicator(Modifier.size(18.dp), color = Palette.inkSoft, strokeWidth = 2.dp)
                else -> T(if (plan == Plan.PRO) "₹100" else "₹50", Typeface.text(17f, FontWeight.Bold), Palette.inkSoft)
            }
        }
    }
}

/** Fanned record sheets with a red margin rule and ruled lines, like the app icon's sheet. */
@Composable
private fun SheetStack(count: Int, unlimited: Boolean, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
            val w = 38.dp.toPx(); val h = 50.dp.toPx(); val r = CornerRadius(4.dp.toPx())
            val origin = Offset((size.width - w) / 2, (size.height - h) / 2)
            for (i in 0 until count) {
                val back = count - 1 - i
                translate(back * 2.dp.toPx(), back * -2.dp.toPx()) {
                    rotate(back * 5f - 4f) {
                        val a = 1f - back * 0.12f
                        drawRoundRect(Palette.ink.copy(alpha = 0.08f * a), origin + Offset(0f, 1.dp.toPx()), Size(w, h), r)
                        drawRoundRect(Palette.paper.copy(alpha = a), origin, Size(w, h), r)
                        drawRoundRect(Palette.line.copy(alpha = a), origin, Size(w, h), r, style = Stroke(1.dp.toPx()))
                        val mx = origin.x + 8.dp.toPx()
                        drawLine(Palette.accent.copy(alpha = 0.55f * a), Offset(mx, origin.y), Offset(mx, origin.y + h), 1.dp.toPx())
                        for (n in 0 until 4) {
                            val y = origin.y + 10.dp.toPx() + n * 7.dp.toPx()
                            val lx = origin.x + 12.dp.toPx()
                            drawLine(Palette.ink.copy(alpha = 0.14f * a), Offset(lx, y), Offset(lx + (if (n == 3) 14 else 22).dp.toPx(), y), 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        }
                    }
                }
            }
        }
        if (unlimited) {
            Box(Modifier.align(Alignment.Center).padding(start = 36.dp, top = 40.dp).size(22.dp).clip(CircleShape).background(Palette.accent), contentAlignment = Alignment.Center) {
                T("∞", Typeface.text(14f, FontWeight.Bold), Color.White)
            }
        }
    }
}

/** How full the account is, filled in orange (red when full). */
@Composable
private fun RoomMeter(used: Int, limit: Int, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Palette.line.copy(alpha = 0.7f)).semantics { contentDescription = "$used of $limit records used" }) {
        val full = minOf(used, limit).toFloat() / maxOf(limit, 1)
        if (used > 0) Box(Modifier.fillMaxHeight().width(maxOf(8.dp, maxWidth * full)).clip(CircleShape).background(if (used >= limit) Palette.danger else Palette.accent))
    }
}

/** Settings › Plan: what the account is on, how much room is left, and ways to change it. */
@Composable
fun PlanSettingsPage(model: AppModel) {
    val store = RecordLabApp.instance.plans
    val scope = rememberCoroutineScope()
    var showPlans by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val used = model.documents?.size ?: 0
    LaunchedEffect(Unit) { store.refresh() }

    if (store.loaded && !store.enabled) Block("Plans aren't open right now", "Nothing is limited until they are.") {}
    Block("Current plan") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            T(store.plan.label, Typeface.display(24f))
            val limit = store.plan.limit
            T(if (limit == null) "$used records, no limit" else "$used of $limit records used", Typeface.text(13f), Palette.inkSoft)
            if (limit != null) RoomMeter(used, limit, Modifier.padding(top = 4.dp))
            val end = store.expires
            if (end != null && store.plan != Plan.FREE) {
                val renews = store.store == "app_store" || store.store == "play_store"
                T("${if (renews) "Renews" else "Ends"} ${dateFmt.format(end)}", Typeface.text(12.5f), Palette.inkSoft)
            }
        }
    }
    val where = when (store.store) {
        "app_store" -> "This plan is an App Store subscription from an iPhone; manage it in your Apple ID settings."
        "promo" -> "This plan came from a promo code."
        else -> "Paid once through Razorpay for 30 days. It doesn't renew on its own; pay again to add 30 days."
    }
    Block("Plans", where) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PlanRow(store, Plan.BASIC, "Up to ${Plan.BASIC.limit} records")
            PlanRow(store, Plan.PRO, "Unlimited records")
            PrimaryButton({ showPlans = true }, Modifier.fillMaxWidth()) { Text(if (store.plan == Plan.FREE) "See plans" else "Extend or change plan") }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                T(if (refreshing) "Checking…" else "Refresh plan", Typeface.text(13f, FontWeight.SemiBold), Palette.accent, Modifier.clickable(enabled = !refreshing) {
                    refreshing = true
                    scope.launch { store.refresh(); refreshing = false; model.show("You're on ${store.plan.label}.") }
                }.padding(vertical = 6.dp))
            }
        }
    }
    if (showPlans) PlansSheet(model) { showPlans = false }
}

@Composable
private fun PlanRow(store: SubscriptionStore, plan: Plan, detail: String) {
    val on = store.plan == plan
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (on) Palette.accentSoft.copy(alpha = 0.4f) else Color.White).border(1.dp, if (on) Palette.accent else Palette.line, shape).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            T(plan.label, Typeface.text(15f, FontWeight.Bold))
            T(detail, Typeface.text(12.5f), Palette.inkSoft)
        }
        T(if (on) "Current" else "${price(plan)} / 30 days",
            Typeface.text(13f, FontWeight.SemiBold), if (on) Palette.accent else Palette.ink, modifier = Modifier.padding(start = 8.dp))
    }
}

/** The Settings index note for the Plan row. */
fun planNote(model: AppModel): String {
    val store = RecordLabApp.instance.plans
    val used = model.documents?.size ?: 0
    return store.plan.limit?.let { "${store.plan.label}, $used of $it records" } ?: "${store.plan.label}, unlimited records"
}
