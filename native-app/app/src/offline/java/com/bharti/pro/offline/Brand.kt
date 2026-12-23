package com.bharti.pro.offline

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.bharti.pro.R
import com.bharti.pro.ui.theme.C

/** Offline app ka apna naam. Client ke bill / message par uski dukaan ka naam aata hai (data/Shop.kt), ye nahi. */
object Brand { const val NAME = "SunarSaathi"; const val LINE = "Made by a Jeweller, for Jewellers." }

@Composable
fun BrandHead() {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.brand_logo), Brand.NAME + " ka logo", Modifier.size(72.dp))
        Text(Brand.NAME, color = C.Text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
        Text(Brand.LINE, color = C.Text2, style = MaterialTheme.typography.bodySmall)
    }
}
