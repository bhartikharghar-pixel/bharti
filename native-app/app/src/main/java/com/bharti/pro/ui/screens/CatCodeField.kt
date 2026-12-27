package com.bharti.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.CatCode
import com.bharti.pro.data.Doc
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C

/** v174: "Tag ke akshar" — naam se khud bharta hai (own = false), pehle se kisi ke ho to laal me kaaran + khaali akshar ka sujhaav */
@Composable
fun CatCodeField(name: String, code: String, cats: List<String>, codes: Map<*, *>?, inv: List<Doc>, onCode: (String) -> Unit) {
    if (name.isBlank()) return
    val why = androidx.compose.runtime.remember(name, code, cats, codes, inv) { CatCode.why(code, name, cats, codes, inv) }
    val sug = androidx.compose.runtime.remember(name, why, cats, codes, inv) { if (why == null) "" else CatCode.suggest(name, cats, codes, inv) }
    Column {
        FLabel("Tag ke akshar")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FField(code, { onCode(CatCode.clean(it)) }, "ABC", Modifier.width(96.dp))
            if (why == null) Text("Tag aise banenge: ${code}001", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            else if (sug.isNotEmpty() && sug != code) Text("$sug rakho", color = C.Blue, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.press { onCode(sug) }.padding(8.dp))
        }
        if (why != null) Text(why, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(12.dp))
    }
}
