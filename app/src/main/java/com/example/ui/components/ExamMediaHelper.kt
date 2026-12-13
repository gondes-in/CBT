package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.IbmPlexMonoFamily
import java.io.ByteArrayOutputStream

fun decodeBase64DataUri(dataUri: String): ImageBitmap? {
    return try {
        val base64Part = dataUri.substringAfter("base64,", dataUri)
        val bytes = Base64.decode(base64Part, Base64.DEFAULT)
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        bmp?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

fun encodeImageUriToDataUri(context: Context, uri: Uri): String? {
    return try {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        val original = input.use { BitmapFactory.decodeStream(it) } ?: return null
        val maxDim = 1200
        val scale = minOf(1f, maxDim.toFloat() / maxOf(original.width, original.height).toFloat())
        val resized = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                original,
                (original.width * scale).toInt().coerceAtLeast(1),
                (original.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            original
        }
        val out = ByteArrayOutputStream()
        var quality = 80
        resized.compress(Bitmap.CompressFormat.JPEG, quality, out)
        while (out.size() > 600_000 && quality > 30) {
            out.reset()
            quality -= 15
            resized.compress(Bitmap.CompressFormat.JPEG, quality, out)
        }
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        "data:image/jpeg;base64,$b64"
    } catch (_: Exception) {
        null
    }
}

private sealed interface ContentBlock {
    data class TextBlock(val text: String) : ContentBlock
    data class ImageBlock(val id: String) : ContentBlock
    data class TableBlock(val rows: List<List<String>>) : ContentBlock
    data class DisplayMathBlock(val latex: String) : ContentBlock
}

private fun parseExamContentBlocks(rawText: String): List<ContentBlock> {
    val blockRegex = Regex(
        "\\[tabel\\]([\\s\\S]*?)\\[/tabel\\]|\\[gambar:([^\\]]+)\\]|\\$\\$([\\s\\S]*?)\\$\\$",
        RegexOption.IGNORE_CASE,
    )
    val blocks = mutableListOf<ContentBlock>()
    var lastIdx = 0
    for (match in blockRegex.findAll(rawText)) {
        if (match.range.first > lastIdx) {
            val slice = rawText.substring(lastIdx, match.range.first).trim()
            if (slice.isNotEmpty()) blocks.add(ContentBlock.TextBlock(slice))
        }
        when {
            match.groups[1] != null -> {
                val rawTable = match.groupValues[1].trim()
                val rows = rawTable.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { line -> line.split("|").map { it.trim() } }
                if (rows.isNotEmpty()) blocks.add(ContentBlock.TableBlock(rows))
            }
            match.groups[2] != null -> {
                blocks.add(ContentBlock.ImageBlock(match.groupValues[2].trim()))
            }
            match.groups[3] != null -> {
                blocks.add(ContentBlock.DisplayMathBlock(match.groupValues[3].trim()))
            }
        }
        lastIdx = match.range.last + 1
    }
    if (lastIdx < rawText.length) {
        val tail = rawText.substring(lastIdx).trim()
        if (tail.isNotEmpty()) blocks.add(ContentBlock.TextBlock(tail))
    }
    if (blocks.isEmpty() && rawText.isNotBlank()) {
        blocks.add(ContentBlock.TextBlock(rawText))
    }
    return blocks
}

private fun formatInlineLatex(raw: String): AnnotatedString {
    val escapedPlaceholder = "\u0000DOLLAR\u0000"
    val prepared = raw.replace("\\$", escapedPlaceholder)
    val inlineRegex = Regex("\\$([^$\\n]+)\\$")
    return buildAnnotatedString {
        var last = 0
        for (m in inlineRegex.findAll(prepared)) {
            if (m.range.first > last) {
                append(prepared.substring(last, m.range.first).replace(escapedPlaceholder, "$"))
            }
            val rendered = latexToReadableUnicode(m.groupValues[1])
            pushStyle(
                SpanStyle(
                    fontFamily = IbmPlexMonoFamily,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Medium,
                )
            )
            append(rendered)
            pop()
            last = m.range.last + 1
        }
        if (last < prepared.length) {
            append(prepared.substring(last).replace(escapedPlaceholder, "$"))
        }
    }
}

private fun latexToReadableUnicode(latex: String): String {
    var out = latex.trim()
    val fracRegex = Regex("\\\\frac\\{([^}]*)}\\{([^}]*)}")
    out = fracRegex.replace(out) { "(${it.groupValues[1]})/(${it.groupValues[2]})" }
    val sqrtRegex = Regex("\\\\sqrt\\{([^}]*)}")
    out = sqrtRegex.replace(out) { "√(${it.groupValues[1]})" }
    val replacements = mapOf(
        "\\times" to "×",
        "\\cdot" to "·",
        "\\div" to "÷",
        "\\pm" to "±",
        "\\leq" to "≤",
        "\\geq" to "≥",
        "\\neq" to "≠",
        "\\approx" to "≈",
        "\\sum" to "∑",
        "\\int" to "∫",
        "\\infty" to "∞",
        "\\pi" to "π",
        "\\alpha" to "α",
        "\\beta" to "β",
        "\\theta" to "θ",
        "\\lambda" to "λ",
        "\\degree" to "°",
        "\\rightarrow" to "→",
        "\\Rightarrow" to "⇒",
    )
    replacements.forEach { (k, v) -> out = out.replace(k, v) }
    val supMap = mapOf('0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴', '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹', '+' to '⁺', '-' to '⁻', 'n' to 'ⁿ')
    val subMap = mapOf('0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄', '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉')
    out = Regex("\\^\\{([^}]+)}|\\^([0-9n+-])").replace(out) { m ->
        val txt = m.groupValues[1].ifEmpty { m.groupValues[2] }
        txt.map { supMap[it] ?: it }.joinToString("")
    }
    out = Regex("_\\{([^}]+)}|_([0-9])").replace(out) { m ->
        val txt = m.groupValues[1].ifEmpty { m.groupValues[2] }
        txt.map { subMap[it] ?: it }.joinToString("")
    }
    return out.replace("{", "").replace("}", "")
}

@Composable
fun RichExamContent(
    rawText: String,
    gambarMap: Map<String, String> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    val blocks = remember(rawText) { parseExamContentBlocks(rawText) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (block in blocks) {
            when (block) {
                is ContentBlock.TextBlock -> {
                    val annotated = remember(block.text) { formatInlineLatex(block.text) }
                    Text(
                        text = annotated,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                is ContentBlock.DisplayMathBlock -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = remember(block.latex) { latexToReadableUnicode(block.latex) },
                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }

                is ContentBlock.TableBlock -> {
                    ExamTableView(rows = block.rows)
                }

                is ContentBlock.ImageBlock -> {
                    val dataUri = gambarMap[block.id]
                    val bitmap = remember(dataUri) { dataUri?.let { decodeBase64DataUri(it) } }
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = "Gambar soal ${block.id}",
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Text(
                            text = "[Gambar ${block.id}]",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamTableView(rows: List<List<String>>) {
    val maxCols = remember(rows) { rows.maxOfOrNull { it.size } ?: 1 }
    val outlineColor = MaterialTheme.colorScheme.outline
    val headerBg = MaterialTheme.colorScheme.surfaceVariant
    val bodyBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, outlineColor, RoundedCornerShape(6.dp))
            .horizontalScroll(rememberScrollState()),
    ) {
        Column {
            rows.forEachIndexed { rIdx, row ->
                val isHeader = rIdx == 0
                Row(
                    modifier = Modifier
                        .height(IntrinsicSize.Min)
                        .background(if (isHeader) headerBg else bodyBg)
                        .border(0.5.dp, outlineColor),
                ) {
                    for (cIdx in 0 until maxCols) {
                        val cellText = row.getOrNull(cIdx).orEmpty()
                        val colWidth = when {
                            cIdx == 0 && cellText.length <= 4 -> 52.dp
                            maxCols <= 2 -> 176.dp
                            else -> 136.dp
                        }
                        Box(
                            modifier = Modifier
                                .width(colWidth)
                                .fillMaxHeight()
                                .border(0.5.dp, outlineColor)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = remember(cellText) { formatInlineLatex(cellText) },
                                style = if (isHeader) {
                                    MaterialTheme.typography.labelLarge
                                } else {
                                    MaterialTheme.typography.bodySmall
                                },
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}
