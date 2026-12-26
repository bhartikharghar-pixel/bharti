package com.bharti.pro.ui.screens

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.bharti.pro.data.Fmt
import com.bharti.pro.ui.theme.C

/**
 * v163 (26 Dec 2026, malik ki haan): repair bill (RepBillSheet) save se pehle ki jaanch.
 * Wajah: ORD-INVR004 me Kul bill ₹0 raha aur ₹700 bina pooche "Refunded excess advance" ban kar Cash me Naame ho gaya.
 * - Kul bill ₹0 aur paisa liya / advance ho to bill nahi banega (majdoori ya bhav bharo).
 * - Kul bill ₹0 aur koi paisa nahi = "muft repair?" poochho.
 * - Grahak ko wapas banta ho to tarika chunna zaroori (Cash / UPI / Khaate me jama), phir hisaab dikha kar poochho.
 * Website repairs.html confirmFinalBill me bhi yahi (main 95a1d1c).
 */
object RepairBillCheck {
    /** null = theek; warna error ka text */
    fun error(total: Double, got: Double, refund: Double, refMode: String): String? {
        if (total <= 0 && got > 0) return "Kul bill ₹0 hai. Majduri ya bhav bhariye."
        if (refund > 0 && refMode.isEmpty()) return "Grahak ko ${Fmt.rs(refund)} wapas banta hai. \"Wapas kaise diya\" chuniye."
        return null
    }
    /** poochhne ka text; null = poochhna nahi */
    fun ask(total: Double, got: Double, refund: Double, refMode: String): String? {
        if (total <= 0 && got <= 0) return "Kul bill ₹0 hai aur koi paisa nahi liya.\n\nKya ye muft repair hai?"
        if (refund <= 0) return null
        val how = when (refMode) { "ADV" -> "grahak ke khaate me jama (advance) rahega"; "UPI" -> "UPI / GPay se wapas diya (cashbook Naame)"; else -> "Cash (galla) se wapas diya (cashbook Naame)" }
        return "Kul bill: ${Fmt.rs(total)}\nAdvance + abhi liya: ${Fmt.rs(got)}\n\nGrahak ko ${Fmt.rs(refund)} zyada mila hai: $how.\n\nSahi hai?"
    }
}

@Composable
fun RepBillAsk(text: String?, onNo: () -> Unit, onYes: () -> Unit) {
    if (text == null) return
    AlertDialog(onDismissRequest = onNo,
        confirmButton = { TextButton(onYes) { Text("Haan, bill banao", color = C.Ink) } },
        dismissButton = { TextButton(onNo) { Text("Nahi", color = C.Red) } },
        title = { Text("Bill se pehle dekh lo") }, text = { Text(text) }, containerColor = C.Card)
}
