package com.bharti.pro.ui.components

import com.bharti.pro.data.tr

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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.shadow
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

/** Dabane par halka sa chhota hona + haptic */
@Composable
fun Modifier.press(onClick: (() -> Unit)?): Modifier {
    if (onClick == null) return this
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "press")
    val haptic = LocalHapticFeedback.current
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .clickable(interactionSource = src, indication = null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick()
        }
}

/** Safed card, patli kinaari aur halki parchhai */
@Composable
fun Glass(
    modifier: Modifier = Modifier,
    radius: Dp = 14.dp,
    padding: PaddingValues = PaddingValues(12.dp),
    onClick: (() -> Unit)? = null,
    highlight: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .press(onClick)
            .shadow(if (highlight) 6.dp else 1.5.dp, shape, ambientColor = Color(0x22000000), spotColor = Color(0x22000000))
            .clip(shape)
            .background(C.Card)
            .border(1.dp, if (highlight) C.GoldLight else C.Stroke, shape)
            .padding(padding),
        content = content,
    )
}

@Composable
fun ScreenBg(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(C.Bg), content = content)
}

/** Aapki website jaisa kaala header, sunehre naam ke saath */
@Composable
fun BrandHeader(actions: @Composable RowScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(C.Ink)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "BHARTI JEWELLERS", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineSmall.copy(brush = C.goldBrush, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                maxLines = 1,
            )
            actions()
        }
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(C.goldBrush))
    }
}

/** Andar ke page ka header: kaala, peeche ka teer aur naam */
@Composable
fun TopBar(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(C.Ink)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(54.dp).padding(start = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                Box(Modifier.size(42.dp).clip(CircleShape).press(onBack), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Peeche", tint = C.GoldLight, modifier = Modifier.size(21.dp))
                }
            } else Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tr(title), style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(tr(subtitle), style = MaterialTheme.typography.bodySmall, color = C.GoldLight.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            actions()
        }
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(C.goldBrush))
    }
}

/** Header ke andar chhota button (kaale par) */
@Composable
fun HeaderBtn(icon: ImageVector? = null, label: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.height(32.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF1F1A10))
            .border(1.dp, C.Gold.copy(alpha = 0.6f), RoundedCornerShape(9.dp)).press(onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, label, tint = C.Gold, modifier = Modifier.size(17.dp))
        if (icon != null && label != null) Spacer(Modifier.width(5.dp))
        if (label != null) Text(tr(label), color = C.Gold, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun GoldText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, style = style.copy(brush = C.goldBrush), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp))
            .background(C.Card).border(1.dp, C.Stroke, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = C.Text3, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(tr(hint), color = C.Text3, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = C.Text),
                cursorBrush = SolidColor(C.Gold), modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) Icon(Icons.Rounded.Close, "Saaf", tint = C.Text2, modifier = Modifier.size(18.dp).clip(CircleShape).clickable { onChange("") })
    }
}

/** Website jaisa segmented tab: grey patti me safed chuna hua */
@Composable
fun Seg(options: List<String>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier, scroll: Boolean = false) {
    val inner: @Composable RowScope.() -> Unit = {
        options.forEach { o ->
            val on = o == selected
            val bg by animateColorAsState(if (on) C.Card else Color.Transparent, tween(180), label = "seg")
            Box(
                (if (scroll) Modifier else Modifier.weight(1f)).height(34.dp)
                    .then(if (on) Modifier.shadow(2.dp, RoundedCornerShape(10.dp)) else Modifier)
                    .clip(RoundedCornerShape(10.dp)).background(bg).press { onSelect(o) }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(tr(o), color = if (on) C.GoldDeep else C.Text2, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Color(0xFFE9EBF0)).padding(3.dp)
            .then(if (scroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        content = inner,
    )
}

/** Chhote chips (filter) */
@Composable
fun FilterChips(options: List<String>, selected: String, onSelect: (String) -> Unit, counts: Map<String, Int> = emptyMap()) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { o ->
            val on = o == selected
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(if (on) C.Ink else C.Card)
                    .border(1.dp, if (on) C.Ink else C.Stroke, RoundedCornerShape(50))
                    .press { onSelect(o) }.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr(o), color = if (on) C.Gold else C.Text2, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                counts[o]?.let {
                    Spacer(Modifier.width(5.dp))
                    Text("$it", color = if (on) C.GoldLight.copy(alpha = 0.8f) else C.Text3, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun Avatar(name: String, size: Dp = 38.dp, tint: Color = C.GoldDeep) {
    val ini = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    Box(
        Modifier.size(size).clip(CircleShape).background(C.GoldSoft).border(1.dp, C.GoldLight, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(ini, color = tint, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.36f).sp, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color, size: Dp = 36.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(tint.copy(alpha = 0.11f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.52f)) }
}

@Composable
fun Pill(text: String, color: Color) {
    Text(
        tr(text), color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.22f), RoundedCornerShape(50)).padding(horizontal = 7.dp, vertical = 1.dp),
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr(text), color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** Card ke andar ka shirshak (Mahine ka Kharcha, Pending Udhari...) */
@Composable
fun CardTitle(text: String, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr(text), color = C.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
    Divider()
    Spacer(Modifier.height(6.dp))
}

@Composable
fun KV(k: String, v: String, vColor: Color = C.Text, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr(k), color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(v, color = vColor, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
fun Empty(icon: ImageVector, title: String, sub: String? = null) {
    Column(Modifier.fillMaxWidth().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconBadge(icon, C.GoldDeep, 52.dp)
        Spacer(Modifier.height(10.dp))
        Text(tr(title), color = C.Text, style = MaterialTheme.typography.titleSmall)
        if (sub != null) { Spacer(Modifier.height(2.dp)); Text(sub, color = C.Text3, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
fun Shimmer(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "sh")
    val a by t.animateFloat(0.05f, 0.11f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = a)))
}

@Composable
fun ShimmerList(rows: Int = 7) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(rows) { Shimmer(Modifier.fillMaxWidth().height(58.dp)) }
    }
}

@Composable
fun OfflineBanner(show: Boolean, error: String? = null) {
    if (!show && error == null) return
    val col = if (error != null) C.Red else C.Amber
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(col.copy(alpha = 0.09f)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.CloudOff, null, tint = col, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(error ?: "Phone me rakha data. Net aate hi taaza hoga.", color = col, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun Divider() { Box(Modifier.fillMaxWidth().height(1.dp).background(C.StrokeSoft)) }
