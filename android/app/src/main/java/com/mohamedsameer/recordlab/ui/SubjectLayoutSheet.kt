package com.mohamedsameer.recordlab.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mohamedsameer.recordlab.model.Folder
import com.mohamedsameer.recordlab.model.LayoutMode
import com.mohamedsameer.recordlab.model.SectionDef
import com.mohamedsameer.recordlab.model.SectionPreset
import com.mohamedsameer.recordlab.model.SectionTemplate
import com.mohamedsameer.recordlab.model.defaultLayout
import com.mohamedsameer.recordlab.model.layoutMode
import com.mohamedsameer.recordlab.model.template
import com.mohamedsameer.recordlab.services.AppModel
import kotlinx.coroutines.launch

/** SectionTemplateEditor.tsx: pick a department preset, then rename, reorder, add or remove sections. `null` = programming lab. */
@Composable
fun SectionTemplateEditor(model: AppModel, value: SectionTemplate?, onChange: (SectionTemplate?) -> Unit) {
    var chosen by remember { mutableStateOf<String?>(null) }
    val active = if (value == null) "programming" else chosen
    val suggested = SectionPreset.suggestedForDepartment(model.settings.department)

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            T("Start from your department", Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft)
            SectionPreset.all.forEach { p ->
                val on = p.id == active
                ChoiceCard(on, onClick = { chosen = p.id; onChange(p.build?.invoke()) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(if (on) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null, tint = if (on) Palette.accent else Palette.inkSoft.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                T(p.name, Typeface.text(13.5f, FontWeight.SemiBold))
                                if (p.id == suggested) Chip("Suggested")
                            }
                            T(p.note, Typeface.text(11.5f), Palette.inkSoft.copy(alpha = 0.75f))
                        }
                    }
                }
            }
            if (value != null) Note("Picking a preset replaces the list below. Edit it freely afterwards.")
        }

        if (value != null) SectionList(value, onChange)
        else {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Palette.paper.copy(alpha = 0.6f))
                    .border(1.dp, Palette.line, RoundedCornerShape(12.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                T("This layout prints", Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft)
                T("Aim · Algorithm · Source code · Output · Review questions · Result", Typeface.text(12.5f), Palette.inkSoft)
                Note("Pick another preset above to build and edit your own sections.")
            }
        }
    }
}

@Composable
private fun SectionList(t: SectionTemplate, onChange: (SectionTemplate?) -> Unit) {
    fun edit(change: (MutableList<SectionTemplate.Section>) -> Unit) {
        val list = t.sections.toMutableList(); change(list); onChange(t.copy(sections = list))
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T("Sections, in print order (${t.sections.size}/${SectionTemplate.MAX_SECTIONS})", Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft)
        t.sections.forEachIndexed { i, s ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).border(1.dp, Palette.line, RoundedCornerShape(12.dp)).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    T("%02d".format(i + 1), Typeface.mono(10.5f, FontWeight.SemiBold), Palette.accent, Modifier.width(22.dp))
                    InputField(s.title, { v -> edit { it[i] = s.copy(title = v.take(60)) } }, "Section title", Modifier.weight(1f), style = Typeface.text(15f))
                    SmallIcon(Icons.Outlined.ArrowUpward, "Move up", i > 0) { edit { java.util.Collections.swap(it, i, i - 1) } }
                    SmallIcon(Icons.Outlined.ArrowDownward, "Move down", i < t.sections.size - 1) { edit { java.util.Collections.swap(it, i, i + 1) } }
                    SmallIcon(Icons.Outlined.Delete, "Remove ${s.title}", true, Palette.danger) { edit { it.removeAt(i) } }
                }
                Row(Modifier.padding(start = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MenuPicker(SectionTemplate.kindLabel, s.kind) { k ->
                        edit { it[i] = s.copy(kind = k, lines = if (k == SectionDef.Kind.LINES) (s.lines ?: 20) else null) }
                    }
                    if (s.kind == SectionDef.Kind.LINES) {
                        Stepper("${s.lines ?: 20} lines", s.lines ?: 20, 1..SectionTemplate.MAX_LINES, modifier = Modifier.weight(1f)) { v -> edit { it[i] = s.copy(lines = v) } }
                    }
                }
            }
        }
        val canAdd = t.sections.size < SectionTemplate.MAX_SECTIONS
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp)
                .drawBehind {
                    drawRoundRect(Palette.accent.copy(alpha = 0.5f), cornerRadius = CornerRadius(12.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
                }
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = canAdd) { edit { it += SectionTemplate.Section(SectionTemplate.newId(), "New section", SectionDef.Kind.TEXT) } },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Outlined.Add, null, tint = Palette.accent.copy(alpha = if (canAdd) 1f else 0.4f), modifier = Modifier.size(16.dp))
            T(" Add a section", Typeface.text(13f, FontWeight.SemiBold), Palette.accent.copy(alpha = if (canAdd) 1f else 0.4f))
        }
        Labeled("Closing section is called", Modifier.padding(top = 6.dp)) {
            InputField(t.resultTitle, { v -> onChange(t.copy(resultTitle = v.take(40))) }, "Result", Modifier.fillMaxWidth())
        }
        Note("Always printed last, e.g. Result or Conclusion.")
    }
}

@Composable
private fun SmallIcon(icon: ImageVector, label: String, enabled: Boolean, tint: Color = Palette.inkSoft, onClick: () -> Unit) {
    Box(Modifier.size(36.dp, 40.dp).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = tint.copy(alpha = if (enabled) 1f else 0.3f), modifier = Modifier.size(17.dp))
    }
}

/** SubjectLayouts.tsx row, as a sheet: which layout records in this subject start with. */
@Composable
fun SubjectLayoutSheet(model: AppModel, folder: Folder, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(folder.layoutMode) }
    var template by remember { mutableStateOf(folder.template) }
    var saving by remember { mutableStateOf(false) }
    val suggested = SectionPreset.suggestedForSubject(folder.name)?.let { id -> SectionPreset.all.firstOrNull { it.id == id } }
    val dirty = mode != folder.layoutMode || (mode == LayoutMode.CUSTOM && template != folder.template)

    fun pick(next: LayoutMode) {
        mode = next
        if (next == LayoutMode.CUSTOM && template == null) template = model.settings.defaultLayout ?: SectionPreset.all[1].build!!()
    }

    Sheet(onDismiss, folder.name, background = { Box(Modifier.fillMaxSize().background(Palette.canvas)) }, trailing = {
        TextButton({
            saving = true
            scope.launch { if (model.setFolderLayout(folder, mode, template)) onDismiss(); saving = false }
        }, enabled = dirty && !saving) {
            Text(if (saving) "Saving…" else "Save", style = Typeface.text(15f, FontWeight.SemiBold), color = if (dirty && !saving) Palette.accent else Palette.inkSoft.copy(alpha = 0.4f))
        }
    }) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (suggested != null && mode == LayoutMode.DEFAULT) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Palette.accentSoft.copy(alpha = 0.4f))
                        .border(1.dp, Palette.accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    T("“${folder.name}” looks like a ${suggested.name} subject.", Typeface.text(13f), Palette.accentInk, Modifier.weight(1f))
                    PrimaryButton({
                        val b = suggested.build
                        if (b != null) { mode = LayoutMode.CUSTOM; template = b() } else mode = LayoutMode.PROGRAMMING
                    }, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)) { Text("Use it", style = Typeface.text(13f, FontWeight.SemiBold)) }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                T("Layout for records in this subject", Typeface.text(12f, FontWeight.SemiBold), Palette.inkSoft)
                Segmented(listOf(LayoutMode.DEFAULT to "Follow default", LayoutMode.PROGRAMMING to "Programming lab", LayoutMode.CUSTOM to "Custom"), mode) { pick(it) }
                Note(
                    when (mode) {
                        LayoutMode.DEFAULT -> "Uses the default layout from Settings, so changing that changes this subject too."
                        LayoutMode.PROGRAMMING -> "Aim, Algorithm, Source code, Output, Review questions and Result."
                        LayoutMode.CUSTOM -> "Pick a department, then rename, reorder or add the sections below."
                    },
                )
            }
            if (mode == LayoutMode.CUSTOM) {
                SectionTemplateEditor(model, template) { t -> if (t == null) mode = LayoutMode.PROGRAMMING else template = t }
            }
            Spacer(Modifier.heightIn(min = 12.dp))
        }
    }
}
