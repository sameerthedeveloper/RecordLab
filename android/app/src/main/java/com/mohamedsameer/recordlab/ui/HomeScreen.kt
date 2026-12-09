package com.mohamedsameer.recordlab.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mohamedsameer.recordlab.model.CloudDocument
import com.mohamedsameer.recordlab.model.relativeTime
import com.mohamedsameer.recordlab.services.AppModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Phone home (MobileHome.tsx): pick up the last record, start a new one, jump to a subject or a
 * recent file, and see the week at a glance.
 */
@Composable
fun HomeScreen(model: AppModel, router: Router, bottomInset: androidx.compose.ui.unit.Dp) {
    val sorted = model.documents.orEmpty().sortedByDescending { it.touched }
    Box(Modifier.fillMaxSize()) {
        AppCanvas()
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 32.dp + bottomInset),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Header(model, router)
            Lead(model, router, sorted)
            Actions(model, router)
            val docs = model.documents
            if (!docs.isNullOrEmpty() && model.user != null) WeekStrip(docs)
            Subjects(model, router)
            Recent(model, router, sorted)
        }
    }
}

@Composable
private fun Header(model: AppModel, router: Router) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T(SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date()), Typeface.text(12f, FontWeight.Medium), Palette.inkSoft, Modifier.weight(1f), 1)
            EditorPill { router.newRecord(model) }
            AccountChip(model) { router.signingIn = true }
        }
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greeting = if (h < 12) "Good morning" else if (h < 18) "Good afternoon" else "Good evening"
        T(greeting + (model.user?.firstName?.let { ", $it" } ?: ""), Typeface.display(30f, tracking = -0.4f))
    }
}

@Composable
private fun Message(title: String, body: String) {
    Column(Modifier.fillMaxWidth().panel().padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        T(title, Typeface.display(19f))
        T(body, Typeface.text(14f), Palette.inkSoft)
    }
}

@Composable
private fun Lead(model: AppModel, router: Router, sorted: List<CloudDocument>) {
    val latest = sorted.firstOrNull()
    when {
        model.user == null -> Message("Your records live here", "Sign in to see saved records, pick up where you left off and open them on any device.")
        model.documents == null -> {
            val a by rememberInfiniteTransition(label = "load").animateFloat(0.5f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
            Box(Modifier.fillMaxWidth().height(176.dp).alpha(a).clip(RoundedCornerShape(28.dp)).background(Palette.ink.copy(alpha = 0.05f)))
        }
        latest != null -> Row(Modifier.fillMaxWidth().panel().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FileThumb(
                latest,
                Modifier.width(112.dp).height(148.dp).clip(RoundedCornerShape(12.dp)).background(Palette.paper)
                    .border(1.dp, Palette.line, RoundedCornerShape(12.dp)),
            )
            Column(Modifier.weight(1f).height(148.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                T("Pick up where you left off", Typeface.text(12f, FontWeight.SemiBold), Palette.accent)
                T(latest.title, Typeface.display(19f), maxLines = 2)
                T(latest.data.thumbText.ifEmpty { "Edited ${relativeTime(latest.updatedAt)}" }, Typeface.text(12f), Palette.inkSoft, maxLines = 2)
                Spacer(Modifier.weight(1f))
                PrimaryButton({ router.open(latest) }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Edit, null, Modifier.size(16.dp))
                    Text("Continue", style = Typeface.text(14f, FontWeight.SemiBold))
                }
            }
        }
        else -> Message("Nothing saved yet", "Write a record in the editor, then Save to cloud to find it here.")
    }
}

@Composable
private fun Actions(model: AppModel, router: Router) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryButton({ router.newRecord(model) }, Modifier.weight(1f).heightIn(min = 64.dp), radius = 28.dp, padding = PaddingValues(horizontal = 16.dp)) {
                Icon(Icons.Outlined.Add, null, Modifier.size(22.dp))
                Text("New record", style = Typeface.text(14f, FontWeight.SemiBold), modifier = Modifier.weight(1f))
            }
            Row(
                Modifier.weight(1f).heightIn(min = 64.dp).pressable { router.filesFolder = null; router.tab = Router.Tab.FILES }.panel()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.FileCopy, null, tint = Palette.accent, modifier = Modifier.size(20.dp))
                T("All files" + (model.documents?.let { " (${it.size})" } ?: ""), Typeface.text(14f, FontWeight.SemiBold))
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).pressable { router.pasteLink = true }.panel().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.Link, null, tint = Palette.accent, modifier = Modifier.size(18.dp))
            T("Open a shared link", Typeface.text(13.5f, FontWeight.SemiBold), modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Palette.inkSoft.copy(alpha = 0.4f))
        }
    }
}

@Composable
private fun Subjects(model: AppModel, router: Router) {
    val folders = model.folders
    if (folders.isNullOrEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Subjects")
        Row(
            Modifier.padding(horizontal = 0.dp).horizontalScroll(rememberScrollState()).padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            folders.forEach { f ->
                val n = model.documents?.count { it.folderId == f.id } ?: 0
                Row(
                    Modifier.width(168.dp).height(58.dp).pressable { router.filesFolder = f.id; router.tab = Router.Tab.FILES }
                        .panel(22.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.Folder, null, tint = Palette.accent, modifier = Modifier.size(21.dp))
                    Column {
                        T(f.name, Typeface.text(13f, FontWeight.SemiBold), maxLines = 1)
                        T("$n ${if (n == 1) "file" else "files"}", Typeface.text(11f), Palette.inkSoft.copy(alpha = 0.7f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Recent(model: AppModel, router: Router, sorted: List<CloudDocument>) {
    val items = sorted.drop(1).take(6)
    if (items.isEmpty()) return
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Recent")
        Column(Modifier.fillMaxWidth().panel()) {
            items.forEachIndexed { i, d ->
                if (i > 0) Rule()
                Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).fillMaxHeight().clickable { router.open(d) }.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            T(d.title, Typeface.text(14f, FontWeight.SemiBold), maxLines = 1)
                            T((if (d.exercise.isBlank()) "" else "Ex. ${d.exercise} · ") + relativeTime(d.updatedAt), Typeface.text(12f), Palette.inkSoft.copy(alpha = 0.8f), maxLines = 1)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Palette.inkSoft.copy(alpha = 0.5f))
                    }
                    Box(
                        Modifier.padding(end = 8.dp).size(44.dp).clip(RoundedCornerShape(50)).clickable(enabled = busy != d.id) {
                            busy = d.id
                            scope.launch { activity?.let { sharePdf(it, d, model) }; busy = null }
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (busy == d.id) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Palette.inkSoft)
                        else Icon(Icons.Outlined.FileDownload, "Download PDF of ${d.title}", tint = Palette.inkSoft)
                    }
                }
            }
        }
    }
}

/** Seven-day strip, oldest to today: how many records were touched each day. */
@Composable
private fun WeekStrip(documents: List<CloudDocument>) {
    val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
    val start = cal.timeInMillis
    val letters = listOf("S", "M", "T", "W", "T", "F", "S")
    val days = (0 until 7).map { i ->
        val c = Calendar.getInstance().apply { timeInMillis = start; add(Calendar.DAY_OF_YEAR, i - 6) }
        val day = c.timeInMillis
        val next = Calendar.getInstance().apply { timeInMillis = day; add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
        Triple(letters[c.get(Calendar.DAY_OF_WEEK) - 1], documents.count { it.touched in day until next }, i == 6)
    }
    val total = days.sumOf { it.second }
    val peak = maxOf(1, days.maxOf { it.second })
    Column(Modifier.fillMaxWidth().panel().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            T("This week", Typeface.display(17f), modifier = Modifier.weight(1f))
            T("$total ${if (total == 1) "record" else "records"} edited", Typeface.text(12f), Palette.inkSoft)
        }
        Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            days.forEach { (label, count, today) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val h = if (count == 0) 3.dp else maxOf(7.dp, 48.dp * count / peak)
                    Box(
                        Modifier.widthIn(max = 28.dp).fillMaxWidth().height(h).clip(RoundedCornerShape(6.dp))
                            .background(if (count == 0) Palette.line else if (today) Palette.accent else Palette.accent.copy(alpha = 0.45f)),
                    )
                    T(label, Typeface.text(10f, FontWeight.SemiBold), if (today) Palette.accent else Palette.inkSoft.copy(alpha = 0.7f))
                }
            }
        }
    }
}
