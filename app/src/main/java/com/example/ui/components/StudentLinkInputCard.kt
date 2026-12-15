package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.DAFTAR_MAPEL
import com.example.data.extractFirstUrlFromRawText
import com.example.data.validateAndCleanExamLink

private fun readClipboardTextSafe(context: Context): String {
    return runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return@runCatching ""
        val clip = clipboard.primaryClip ?: return@runCatching ""
        if (clip.itemCount <= 0) return@runCatching ""
        clip.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()
            ?.replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
            ?.trim()
            .orEmpty()
    }.getOrDefault("")
}

private fun hasClipboardContentSafe(context: Context): Boolean {
    return runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return@runCatching false
        clipboard.hasPrimaryClip()
    }.getOrDefault(false)
}

@Composable
fun StudentLinkInputCard(
    linkValue: String,
    errorMessage: String?,
    enabled: Boolean,
    title: String,
    description: String,
    showPrimaryAction: Boolean,
    primaryActionLabel: String = "Buka Soal Link",
    onLinkChange: (String) -> Unit,
    onPasteFeedback: (String) -> Unit,
    onPrimaryAction: () -> Unit = {},
    mapelValue: String = "",
    mapelError: String? = null,
    onMapelChange: (String) -> Unit = {},
    showMapelField: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var clipboardMayHaveContent by remember { mutableStateOf(hasClipboardContentSafe(context)) }
    var showMapelDropdown by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                clipboardMayHaveContent = hasClipboardContentSafe(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val validation = remember(linkValue) {
        if (linkValue.isBlank()) null else validateAndCleanExamLink(linkValue)
    }

    val handlePasteFromClipboard = {
        val rawClip = readClipboardTextSafe(context)
        if (rawClip.isBlank()) {
            clipboardMayHaveContent = false
            onPasteFeedback("Clipboard kosong. Salin tautan soal dari Pengawas terlebih dahulu.")
        } else {
            val extracted = extractFirstUrlFromRawText(rawClip)
            val result = validateAndCleanExamLink(extracted.ifBlank { rawClip })
            if (result.isValid) {
                onLinkChange(result.normalizedUrl)
                val trimmedNote = if (extracted.isNotBlank() && extracted != rawClip) {
                    "Tautan ${result.sourceLabel} berhasil diambil & ditempel."
                } else {
                    "Tautan ${result.sourceLabel} berhasil ditempel."
                }
                onPasteFeedback(trimmedNote)
            } else {
                onLinkChange(rawClip)
                onPasteFeedback("Teks dari clipboard ditempel, tetapi periksa kembali format link soalnya.")
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.5.dp,
            color = if (errorMessage != null) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.primary
            },
        ),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("student_link_input_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = linkValue,
                onValueChange = { incoming ->
                    val cleaned = incoming.replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
                    // Auto-extract URL immediately when user pastes a full WhatsApp message directly into the field
                    val normalizedInput = if (
                        cleaned.length > linkValue.length + 12 &&
                        (cleaned.contains("http://", ignoreCase = true) || cleaned.contains("https://", ignoreCase = true)) &&
                        (cleaned.contains(" ") || cleaned.contains("\n"))
                    ) {
                        extractFirstUrlFromRawText(cleaned).ifBlank { cleaned }
                    } else {
                        cleaned
                    }
                    onLinkChange(normalizedInput)
                },
                enabled = enabled,
                label = { Text("Link Soal (Form / Sheets / Docs)") },
                placeholder = { Text("https://docs.google.com/forms/...") },
                trailingIcon = {
                    if (linkValue.isNotEmpty() && enabled) {
                        IconButton(
                            onClick = { onLinkChange("") },
                            modifier = Modifier.testTag("student_clear_link_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Hapus link",
                            )
                        }
                    }
                },
                isError = errorMessage != null,
                supportingText = errorMessage?.let { err ->
                    { Text(err, color = MaterialTheme.colorScheme.error) }
                },
                singleLine = false,
                minLines = 1,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (showPrimaryAction && linkValue.isNotBlank() && enabled) {
                            onPrimaryAction()
                        }
                    },
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("student_paste_link_input"),
            )

            AnimatedVisibility(visible = validation?.isValid == true && errorMessage == null) {
                if (validation != null && validation.isValid) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Tautan siap: ${validation.sourceLabel} (${validation.host})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (showMapelField) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = mapelValue,
                        onValueChange = onMapelChange,
                        enabled = enabled,
                        label = { Text("Mata Pelajaran Soal Link") },
                        placeholder = { Text("Pilih atau ketik mapel (misal: Matematika)") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { if (enabled) showMapelDropdown = !showMapelDropdown },
                                enabled = enabled,
                                modifier = Modifier.testTag("student_link_mapel_dropdown_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Pilih mata pelajaran",
                                )
                            }
                        },
                        isError = mapelError != null,
                        supportingText = mapelError?.let { err ->
                            { Text(err, color = MaterialTheme.colorScheme.error) }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("student_link_mapel_input"),
                    )
                    DropdownMenu(
                        expanded = showMapelDropdown,
                        onDismissRequest = { showMapelDropdown = false },
                    ) {
                        DAFTAR_MAPEL.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.nama) },
                                onClick = {
                                    onMapelChange(opt.nama)
                                    showMapelDropdown = false
                                },
                            )
                        }
                    }
                }
            }

            if (showPrimaryAction) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackButtons = maxWidth < 330.dp
                    if (stackButtons) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PasteLinkButton(
                                emphasize = clipboardMayHaveContent && linkValue.isBlank(),
                                label = "Tempel Link dari Clipboard",
                                enabled = enabled,
                                onClick = handlePasteFromClipboard,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = onPrimaryAction,
                                enabled = linkValue.isNotBlank() && enabled,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("student_open_pasted_link_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Link,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.size(6.dp))
                                Text(primaryActionLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PasteLinkButton(
                                emphasize = clipboardMayHaveContent && linkValue.isBlank(),
                                label = "Tempel",
                                enabled = enabled,
                                onClick = handlePasteFromClipboard,
                                modifier = Modifier.weight(0.95f),
                            )
                            Button(
                                onClick = onPrimaryAction,
                                enabled = linkValue.isNotBlank() && enabled,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .heightIn(min = 48.dp)
                                    .testTag("student_open_pasted_link_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Link,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.size(6.dp))
                                Text(primaryActionLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            } else {
                PasteLinkButton(
                    emphasize = clipboardMayHaveContent && linkValue.isBlank(),
                    label = if (linkValue.isBlank()) "Tempel Link dari Clipboard" else "Tempel Ulang dari Clipboard",
                    enabled = enabled,
                    onClick = handlePasteFromClipboard,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun PasteLinkButton(
    emphasize: Boolean,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (emphasize) {
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(8.dp),
            modifier = modifier
                .heightIn(min = 48.dp)
                .testTag("student_clipboard_paste_button"),
        ) {
            Icon(
                imageVector = Icons.Default.ContentPaste,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.size(6.dp))
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(8.dp),
            modifier = modifier
                .heightIn(min = 48.dp)
                .testTag("student_clipboard_paste_button"),
        ) {
            Icon(
                imageVector = Icons.Default.ContentPaste,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.size(6.dp))
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
