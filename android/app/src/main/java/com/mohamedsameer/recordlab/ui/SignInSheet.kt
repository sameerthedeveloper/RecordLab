package com.mohamedsameer.recordlab.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.mohamedsameer.recordlab.services.AppModel
import kotlinx.coroutines.launch

/** Bottom sheet chrome shared by every sheet: paper background, drag handle, title row with Close. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(
    onDismiss: () -> Unit,
    title: String? = null,
    fullHeight: Boolean = true,
    background: @Composable () -> Unit = { GraphPaper() },
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = fullHeight)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = Palette.paper,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = null,
    ) {
        Box {
            Box(Modifier.matchParentSize()) { background() }
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
                Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(36.dp, 5.dp).clip(CircleShape).background(Palette.ink.copy(alpha = 0.2f)))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onDismiss) { Text("Close", style = Typeface.text(15f, FontWeight.Medium), color = Palette.accent) }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (title != null) T(title, Typeface.text(15f, FontWeight.SemiBold), maxLines = 1)
                    }
                    Box(Modifier.heightIn(min = 48.dp).padding(end = 4.dp), contentAlignment = Alignment.Center) { trailing?.invoke() ?: Spacer(Modifier.size(64.dp, 1.dp)) }
                }
                Column(
                    Modifier.fillMaxWidth().then(if (fullHeight) Modifier.weight(1f, fill = false) else Modifier).verticalScroll(rememberScrollState()),
                    content = content,
                )
            }
        }
    }
}

/** Sign in (AuthModal): Google first, then email and password, with create-account and reset. */
@Composable
fun SignInSheet(model: AppModel, onDismiss: () -> Unit) {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("signIn") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(model.user) { if (model.user != null) onDismiss() }

    fun message(e: Exception): String {
        val t = e.message ?: "Something went wrong."
        return when {
            "password is invalid" in t || "credential" in t.lowercase() -> "Email or password is wrong. Check both and try again."
            "no user record" in t -> "No account uses that email. Create one instead."
            "already in use" in t -> "That email already has an account. Sign in instead."
            "network" in t.lowercase() -> "Can't reach the server. Check your connection."
            else -> t
        }
    }

    fun run(work: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            try { work() } catch (_: GetCredentialCancellationException) { } catch (e: Exception) { error = message(e) }
            busy = false
        }
    }

    Sheet(onDismiss, background = { AppCanvas() }) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                T(when (mode) { "create" -> "Create your account"; "reset" -> "Reset your password"; else -> "Sign in" }, Typeface.display(28f))
                T(
                    when (mode) {
                        "create" -> "Save records to the cloud and open them anywhere."
                        "reset" -> "We'll email you a link to choose a new password."
                        else -> "Your records follow you to every device you sign in from."
                    },
                    Typeface.text(14f), Palette.inkSoft,
                )
            }
            if (mode != "reset") {
                Row(
                    Modifier.fillMaxWidth().height(50.dp)
                        .softShadow(CircleShape, 6.dp, 3.dp, 0.08f).clip(CircleShape).background(Color.White).border(1.dp, Palette.line, CircleShape)
                        .pressable(!busy) { run { activity?.let { model.signInWithGoogle(it) } } },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                ) {
                    T("G", Typeface.text(17f, FontWeight.Bold), Palette.accent)
                    T("Continue with Google", Typeface.text(15f, FontWeight.SemiBold))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Rule(Modifier.weight(1f)); T("or with email", Typeface.text(12f), Palette.inkSoft.copy(alpha = 0.7f)); Rule(Modifier.weight(1f))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (mode == "create") InputField(name, { name = it }, "Your name", Modifier.fillMaxWidth())
                InputField(email, { email = it }, "Email", Modifier.fillMaxWidth(), KeyboardType.Email)
                if (mode != "reset") InputField(password, { password = it }, "Password", Modifier.fillMaxWidth(), KeyboardType.Password, password = true)
            }
            error?.let { T(it, Typeface.text(13f, FontWeight.Medium), Palette.danger) }
            PrimaryButton(
                {
                    when (mode) {
                        "signIn" -> run { model.signIn(email, password) }
                        "create" -> run { model.createAccount(name, email, password) }
                        else -> run { model.resetPassword(email); model.show("Reset link sent. Check your email."); mode = "signIn" }
                    }
                },
                Modifier.fillMaxWidth().height(50.dp),
                enabled = !busy && email.isNotBlank() && (mode == "reset" || password.isNotEmpty()),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                else Text(when (mode) { "create" -> "Create account"; "reset" -> "Send reset link"; else -> "Sign in" })
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val link = Typeface.text(14f, FontWeight.SemiBold)
                if (mode == "signIn") {
                    T("Forgot password?", link, Palette.accent, Modifier.pressable { mode = "reset"; error = null })
                    T("New here? Create an account", link, Palette.accent, Modifier.pressable { mode = "create"; error = null })
                } else {
                    T("I have an account. Sign in", link, Palette.accent, Modifier.pressable { mode = "signIn"; error = null })
                }
            }
            if (!model.cloud) {
                Rule()
                T("This build has no Firebase config, so it runs in demo mode with sample records kept on this phone.", Typeface.text(12f), Palette.inkSoft.copy(alpha = 0.8f))
                T("Open demo records", Typeface.text(14f, FontWeight.SemiBold), Palette.accent, Modifier.pressable { model.signInDemo(); onDismiss() })
            }
        }
    }
}
