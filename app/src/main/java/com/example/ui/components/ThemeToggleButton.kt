package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun DayNightToggleButton(
    isDark: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    onDarkSurface: Boolean = false,
) {
    val containerColor = when {
        onDarkSurface -> Color.White.copy(alpha = 0.18f)
        isDark -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    val tintColor = when {
        onDarkSurface -> if (isDark) Color(0xFFFDE68A) else Color.White
        isDark -> Color(0xFFF3BA4F)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val textColor = when {
        onDarkSurface -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = onToggle,
        color = containerColor,
        shape = if (showLabel) RoundedCornerShape(999.dp) else CircleShape,
        shadowElevation = if (onDarkSurface || isDark) 0.dp else 1.dp,
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("theme_toggle_button"),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (showLabel) 14.dp else 12.dp,
                vertical = 10.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                contentDescription = if (isDark) "Aktifkan Mode Siang" else "Aktifkan Mode Malam",
                tint = tintColor,
                modifier = Modifier.size(20.dp),
            )
            if (showLabel) {
                Text(
                    text = if (isDark) "Siang" else "Malam",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                )
            }
        }
    }
}

@Composable
fun TsamacoLogoMark(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color.White,
        shape = CircleShape,
        shadowElevation = 2.dp,
        modifier = modifier.size(size),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.logo_mts_amtsilati),
                contentDescription = "Logo MTs Amtsilati Bangsri Jepara",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
