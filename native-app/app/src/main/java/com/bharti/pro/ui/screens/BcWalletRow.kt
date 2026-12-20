package com.bharti.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.BcWallet
import com.bharti.pro.data.Fmt
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/** sales.html bcWalletPanel: "Apply Balance" / "Remove Wallet" */
@Composable
fun BcWalletRow(b: BcWallet.Info, on: Boolean, onToggle: () -> Unit) {
    val purple = Color(0xFF8E24AA)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF3E5F5)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("BC wallet: ${Fmt.rs(b.available)}", color = purple, style = MaterialTheme.typography.titleSmall)
            if (b.maturedTotal > 0) Text("Isme ${Fmt.rs(b.maturedTotal)} poori hui BC ka hai (bill save par redeem hogi)", color = C.Text3, style = MaterialTheme.typography.bodySmall)
        }
        Text(if (on) "Hatao" else "Lagao", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) C.Red else purple).press { onToggle() }.padding(horizontal = 14.dp, vertical = 9.dp))
    }
}
