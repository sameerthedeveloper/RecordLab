package com.mohamedsameer.recordlab.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Text prompt (iOS alert with a text field). */
@Composable
fun PromptDialog(
    title: String,
    initial: String,
    placeholder: String,
    confirm: String,
    message: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text(title, style = Typeface.display(20f)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                message?.let { T(it, Typeface.text(14f), Palette.inkSoft) }
                InputField(text, { text = it }, placeholder, Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton({ onDismiss(); onConfirm(text) }, enabled = text.isNotBlank()) {
                Text(confirm, style = Typeface.text(15f, FontWeight.SemiBold), color = Palette.accent)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", style = Typeface.text(15f), color = Palette.inkSoft) } },
    )
}

/** Destructive confirmation (iOS confirmationDialog). */
@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, destructive: Boolean = true, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text(title, style = Typeface.display(20f)) },
        text = { T(message, Typeface.text(14f), Palette.inkSoft) },
        confirmButton = {
            TextButton({ onDismiss(); onConfirm() }) {
                Text(confirm, style = Typeface.text(15f, FontWeight.SemiBold), color = if (destructive) Palette.danger else Palette.accent)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", style = Typeface.text(15f), color = Palette.inkSoft) } },
    )
}
