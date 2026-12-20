package com.bharti.pro.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bharti.pro.ui.theme.C

/** Dabane par halka sa chhota hona + haptic: mehenga app jaisa ehsaas */
@Composable
fun Modifier.press(onClick: (() -> Unit)?): Modifier {
    if (onClick == null) return this
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.965f else 1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "press")
    val haptic = LocalHapticFeedback.current
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .clickable(interactionSource = src, indication = null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick()
        }
}

@Composable
fun Glass(
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    padding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    highlight: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .press(onClick)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(if (highlight) C.CardHi else Color(0x1AFFFFFF), Color(0x0AFFFFFF))))
            .border(1.dp, Brush.verticalGradient(listOf(C.Stroke, C.StrokeSoft)), shape)
            .padding(padding),
        content = content,
    )
}

@Composable
fun ScreenBg(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(C.Bg).background(C.bgBrush), content = content)
}

@Composable
fun TopBar(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(Modifier.size(44.dp).clip(CircleShape).press(onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Peeche", tint = C.Text)
            }
            Spacer(Modifier.width(4.dp))
        } else Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = C.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = C.Text3, maxLines = 1)
        }
        actions()
    }
}

@Composable
fun GoldText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, style = style.copy(brush = C.goldBrush), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
            .background(Color(0x14FFFFFF)).border(1.dp, C.StrokeSoft, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = C.Gold, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = C.Text3, style = MaterialTheme.typography.bodyLarge)
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = C.Text),
                cursorBrush = SolidColor(C.Gold), modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) Icon(Icons.Rounded.Close, "Saaf", tint = C.Text2, modifier = Modifier.size(20.dp).clip(CircleShape).clickable { onChange("") })
    }
}

@Composable
fun FilterChips(options: List<String>, selected: String, onSelect: (String) -> Unit, counts: Map<String, Int> = emptyMap()) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
        items(options) { o ->
            val on = o == selected
            val bg by animateColorAsState(if (on) C.Gold else Color(0x14FFFFFF), tween(220), label = "chip")
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(bg)
                    .border(1.dp, if (on) Color.Transparent else C.StrokeSoft, RoundedCornerShape(50))
                    .press { onSelect(o) }.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(o, color = if (on) Color(0xFF2A1A00) else C.Text2, style = MaterialTheme.typography.labelLarge)
                counts[o]?.let {
                    Spacer(Modifier.width(6.dp))
                    Text("$it", color = if (on) Color(0xAA2A1A00) else C.Text3, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun Avatar(name: String, size: Dp = 46.dp, tint: Color = C.Gold) {
    val ini = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.35f), tint.copy(alpha = 0.10f))))
            .border(1.dp, tint.copy(alpha = 0.4f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(ini, color = tint, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.36f).sp) }
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color, size: Dp = 44.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.52f)) }
}

@Composable
fun Pill(text: String, color: Color) {
    Text(
        text, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun KV(k: String, v: String, vColor: Color = C.Text, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(k, color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(v, color = vColor, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
fun Empty(icon: ImageVector, title: String, sub: String? = null) {
    Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconBadge(icon, C.Gold, 64.dp)
        Spacer(Modifier.height(14.dp))
        Text(title, color = C.Text, style = MaterialTheme.typography.titleMedium)
        if (sub != null) { Spacer(Modifier.height(4.dp)); Text(sub, color = C.Text3, style = MaterialTheme.typography.bodySmall) }
    }
}

/** Data aate tak chamakti patti */
@Composable
fun Shimmer(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "sh")
    val a by t.animateFloat(0.05f, 0.13f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "a")
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = a)))
}

@Composable
fun ShimmerList(rows: Int = 6) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(rows) { Shimmer(Modifier.fillMaxWidth().height(74.dp)) }
    }
}

@Composable
fun OfflineBanner(show: Boolean, error: String? = null) {
    if (!show && error == null) return
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background((if (error != null) C.Red else C.Amber).copy(alpha = 0.13f)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.CloudOff, null, tint = if (error != null) C.Red else C.Amber, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(error ?: "Phone me rakha data dikh raha hai. Net aate hi taaza ho jayega.", color = if (error != null) C.Red else C.Amber, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun Divider() { Box(Modifier.fillMaxWidth().height(1.dp).background(C.StrokeSoft)) }
