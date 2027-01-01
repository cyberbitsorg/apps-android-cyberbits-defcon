package com.cyberbits.defcon.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberbits.defcon.ui.theme.adaptiveSurface
import com.cyberbits.defcon.ui.theme.textTertiary

/**
 * The shared dashboard card: rounded surface with a titled header, optional empty-state
 * text and an optional severity [tint] (16dp corners + border, as on the gauge card).
 */
@Composable
fun WidgetCard(
    title: String,
    modifier: Modifier = Modifier,
    headerTracking: Float = 1f,
    headerSpacing: Dp = 8.dp,
    tint: Color? = null,
    emptyText: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(if (tint != null) 16.dp else 12.dp)
    val card = modifier
        .fillMaxWidth()
        .clip(shape)
        .let { if (tint != null) it.background(tint.copy(alpha = 0.08f)).border(1.dp, tint.copy(alpha = 0.25f), shape) else it.background(adaptiveSurface()) }
        .padding(16.dp)
    Column(card) {
        SectionHeader(title, tracking = headerTracking)
        Spacer(Modifier.height(headerSpacing))
        if (emptyText != null) {
            Text(emptyText, color = textTertiary(), style = TextStyle(fontSize = 11.sp))
        } else {
            content()
        }
    }
}
