package com.mohamedsameer.recordlab.ui

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohamedsameer.recordlab.model.AppUser
import com.mohamedsameer.recordlab.model.CloudDocument
import com.mohamedsameer.recordlab.print.RecordExports
import com.mohamedsameer.recordlab.services.AppModel

/** A miniature of the record's first page, so a file is recognisable at a glance (CloudFileViews FileThumb). */
@Composable
fun FileThumb(document: CloudDocument, modifier: Modifier = Modifier) {
    val p = document.data
    Box(modifier.padding(10.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .aspectRatio(210f / 297f)
                .softShadow(RoundedCornerShape(0.dp), 7.dp, 6.dp, 0.18f)
                .background(Color.White)
                .border(1.dp, Palette.line)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                T("Ex. ${p["exercise_number"].ifBlank { "—" }}", Typeface.display(7.5f))
                Spacer(Modifier.weight(1f))
                T(p.printedDate, Typeface.mono(5f), Palette.inkSoft)
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(Palette.ink.copy(alpha = 0.7f)))
            T(p["title"].ifBlank { document.title }, Typeface.display(8.5f), maxLines = 2)
            val aim = p.thumbText.take(140)
            if (aim.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(Palette.line))
                Box(Modifier.fillMaxWidth(0.8f).height(2.dp).background(Palette.line))
            } else {
                T(aim, Typeface.text(5.5f).copy(lineHeight = 7.sp), Palette.inkSoft, maxLines = 4)
            }
            val code = p.thumbCode
            if (code.any { it.isNotBlank() }) {
                T(
                    code.joinToString("\n"), Typeface.mono(4.5f).copy(lineHeight = 6.sp), Palette.inkSoft, maxLines = 5,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(2.dp)).background(Palette.paper).padding(3.dp),
                )
            }
        }
    }
}

@Composable
fun ToastHost(message: String?, modifier: Modifier = Modifier) {
    AnimatedVisibility(message != null, modifier, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
        var last by remember { mutableStateOf("") }
        if (message != null) last = message
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
            Text(
                last, style = Typeface.text(14f, FontWeight.SemiBold), color = Color.White,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .softShadow(CircleShape, 16.dp, 8.dp, 0.3f)
                    .clip(RoundedCornerShape(50))
                    .background(Palette.ink.copy(alpha = 0.92f))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
fun Avatar(user: AppUser, size: Int = 28) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Palette.accentSoft),
        contentAlignment = Alignment.Center,
    ) {
        Text(user.initial, color = Palette.accentInk, fontSize = (size * 0.42f).sp, fontWeight = FontWeight.Bold, fontFamily = Typeface.sans)
    }
}

/** Avatar chip that opens the account menu; a Sign in pill when signed out (AccountMenu.tsx). */
@Composable
fun AccountChip(model: AppModel, onSignIn: () -> Unit) {
    val user = model.user
    if (user == null) {
        PrimaryButton(onSignIn, Modifier.height(40.dp), padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)) {
            Icon(Icons.Outlined.AccountCircle, null, Modifier.size(18.dp))
            Text("Sign in", style = Typeface.text(13f, FontWeight.SemiBold))
        }
        return
    }
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .softShadow(CircleShape, 6.dp, 2.dp, 0.18f)
                .clip(CircleShape).background(Color.White).border(1.dp, Color.Black.copy(alpha = 0.06f), CircleShape)
                .pressable { open = true }.padding(3.dp),
        ) { Avatar(user, 30) }
        DropdownMenu(open, { open = false }, containerColor = Color.White) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 260.dp)) {
                T(user.displayName ?: user.email ?: "", Typeface.text(14f, FontWeight.SemiBold))
                if (user.displayName != null && user.email != null) T(user.email, Typeface.text(12f), Palette.inkSoft)
            }
            HorizontalDivider(color = Palette.line)
            DropdownMenuItem(
                text = { Text("Sign out", color = Palette.danger, style = Typeface.text(14f, FontWeight.Medium)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = Palette.danger) },
                onClick = { open = false; model.signOut() },
            )
        }
    }
}

/** Small serif section heading used across Home and Files. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = T(text, Typeface.display(17f), modifier = modifier.padding(horizontal = 4.dp))

/** Opens the record editor; sits in the header (the editor is where you work, not a tab). */
@Composable
fun EditorPill(onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(Palette.accentSoft).pressable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.Edit, "Open the editor", tint = Palette.accentInk, modifier = Modifier.size(18.dp)) }
}

/** Exports a record to PDF and opens the share sheet. */
suspend fun sharePdf(activity: Activity, document: CloudDocument, model: AppModel) {
    try {
        val f = RecordExports.pdf(activity, document.data, model.settings.font)
        RecordExports.share(activity, f, "application/pdf")
    } catch (_: Exception) {
        model.show("Unable to create the PDF.")
    }
}

@Composable
fun Rule(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Palette.line))

/** Dashed hairline between settings rows. */
@Composable
fun DashedRule(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            Palette.line, androidx.compose.ui.geometry.Offset(0f, 0.5f), androidx.compose.ui.geometry.Offset(size.width, 0.5f), 1.dp.toPx(),
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
        )
    }
}
