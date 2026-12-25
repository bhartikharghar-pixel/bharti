package com.bharti.pro.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** v158: card ke andar ka chhota button (halka rang + kinaari). Pehle yahan sirf rangeen likhawat thi jo button nahi lagti thi. */
@Composable
fun TapBtn(text: String, color: Color, modifier: Modifier = Modifier, tight: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier.heightIn(min = 34.dp).clip(shape).background(color.copy(alpha = 0.09f)).border(1.dp, color.copy(alpha = 0.35f), shape)
            .press(onClick).padding(horizontal = if (tight) 4.dp else 11.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, style = MaterialTheme.typography.labelLarge, maxLines = if (tight) 1 else 2) }
}

/** TapBtn ki line: jagah kam ho to agli line me jaate hain (daayein-baayein scroll nahi) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TapRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}
