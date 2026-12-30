package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bharti.pro.ui.components.CardTitle
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.theme.C

/** 📷 Parchi se Naya Bill bhara: kya dekhna hai (photo-slip.js banner jaisa) */
@Composable
fun SaleSlipBanner(warns: List<String>, voice: Boolean = false) {
    Glass(Modifier.fillMaxWidth()) {
        CardTitle(if (voice) "🎧 Bol kar bhara" else "📷 Parchi se bhara")
        if (warns.isEmpty()) Text("Sab mil gaya. Hisaab dekh kar Save dabao.", color = C.Green, style = MaterialTheme.typography.bodyMedium)
        warns.forEach { Text("• $it", color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 3.dp)) }
        Text((if (voice) "Boli hui raqam GST samet maani hai, making usi hisaab se." else "Making itni rakhi hai ki har item ki raqam parchi jaisi aaye.") + " Bill apne-aap save nahi hota.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
    }
}
