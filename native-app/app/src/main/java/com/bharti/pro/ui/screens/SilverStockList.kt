package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.SilverBox
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import java.util.Locale

/** v109: Stock → Chaandi me product ki list; side me "📦 N box" dabao to uske box, box dabao to us box ka maal */
@Composable
fun SilverProductList(prods: List<SilverBox.ProdRow>, onBox: (String) -> Unit, onHisaab: () -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val g3 = { v: Double -> String.format(Locale.US, "%.3f g", v) }
    Column {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Product se", color = C.Text2, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text("📊 Hisaab", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF475569)).press(onHisaab).padding(horizontal = 12.dp, vertical = 6.dp))
        }
        if (prods.isEmpty()) Text("Abhi kisi box ko product se nahi joda. Upar \"📦 Product / Box\" → \"Purane box jodo\" se jodo.",
            color = C.Text3, style = MaterialTheme.typography.bodySmall)
        prods.forEach { p ->
            val name = p.product.ifBlank { "Bina product" }
            Glass(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(name, color = if (p.product.isBlank()) C.Red else C.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(g3(p.net) + (if (p.withBox > p.net + 0.0005) " • box ke saath ${g3(p.withBox)}" else ""), color = C.Silver,
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                    Text("📦 ${p.boxes.size} box", color = C.Blue, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(C.Field).press { open = if (open == name) null else name }.padding(horizontal = 10.dp, vertical = 6.dp))
                }
                if (open == name) {
                    Spacer(Modifier.height(6.dp))
                    p.boxes.forEach { (c, w) ->
                        Row(Modifier.fillMaxWidth().press { onBox(c) }.padding(vertical = 5.dp)) {
                            Text(c, color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(g3(w), color = C.Text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
