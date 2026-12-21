package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.ui.components.press

/**
 * v93: Naya Bill aur Sales History ke upar website jaisa hissa.
 * - "Bill | History · Baaki" do tab (ek tap se purane bill aur wapas)
 * - header me "↓ Jama" aur "Naame ↑" (Home wale Paisa aaya / gaya)
 */
@Composable
fun RowScope.JamaNaameBtns(onPick: (Boolean) -> Unit) {
    Pill2("↓ Jama", Color(0xFF1E8E3E)) { onPick(true) }
    Spacer(Modifier.width(6.dp))
    Pill2("Naame ↑", Color(0xFFD32F2F)) { onPick(false) }
}

@Composable
private fun Pill2(label: String, bg: Color, onClick: () -> Unit) {
    Row(
        Modifier.height(40.dp).shadow(6.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(bg).press(onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
}

/** v94: website jaisa neeche ki patti ke theek upar tairte Jama (baayein, hara) aur Naame (daayein, laal) */
@Composable
fun BoxScope.JamaNaameFloat(nav: Nav, above: androidx.compose.ui.unit.Dp) {
    val pick = rememberMoneyPick(nav)
    Row(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = above),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Pill2("↓ Jama", Color(0xFF1E8E3E)) { pick(true) }
        Spacer(Modifier.weight(1f))
        Pill2("Naame ↑", Color(0xFFD32F2F)) { pick(false) }
    }
}

/** Jama / Naame sheet ki jagah; header ke button isko set karte hain */
@Composable
fun rememberMoneyPick(nav: Nav): (Boolean) -> Unit {
    var money by remember { mutableStateOf<Boolean?>(null) }
    money?.let { d -> MoneySheet(d, nav) { money = null } }
    return { money = it }
}

/** Bill / History tab badalna (neeche ki patti jaisa, peeche ka dher nahi badhta) */
@Composable
fun billTabGo(nav: Nav): (String) -> Unit {
    val ctx = LocalContext.current
    return { r ->
        if (r == "sales" && SwipeTabs.block)
            android.widget.Toast.makeText(ctx, "Bill me maal bhara hai. Pehle bill save karo ya maal hatao.", android.widget.Toast.LENGTH_SHORT).show()
        else nav.tab(r)
    }
}
