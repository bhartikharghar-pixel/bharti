package com.bharti.pro.data

/** v125: bill save se pehle dekho ki maal abhi bhi stock me hai (naya bill + bill edit ke naye item) */
object StockCheck {
    private fun g3(v: Double) = String.format(java.util.Locale.US, "%.3f", v)
    fun missing(bc: String) = "${bc.ifBlank { "Ek item" }} stock me nahi mila (shayad hata diya gaya). Bill save nahi hua, item cart se hata kar dobara dekho."

    fun check(item: Doc, l: CartLine, lot: Boolean): String? {
        val bc = l.barcode.ifBlank { item.str("barcode") }.ifBlank { "Ek item" }
        when (val st = item.str("status").ifBlank { "stock" }) {
            "stock" -> {}
            "sold" -> return "$bc abhi stock me nahi hai, kisi aur bill me bik chuka hai. Bill save nahi hua."
            "order_reserved" -> return "$bc kisi order ke liye rakha hai. Bill save nahi hua (order ka bill Order page se banao)."
            "removed" -> return "$bc stock se hata diya gaya hai. Bill save nahi hua."
            else -> return "$bc abhi stock me nahi hai ($st). Bill save nahi hua."
        }
        if (lot) {
            val have = item.num("netWt")
            if (l.netWt > have + 0.005) return "$bc me sirf ${g3(Math.max(0.0, have))} g bacha hai, aap ${g3(l.netWt)} g bech rahe ho. Bill save nahi hua."
        }
        return null
    }
}
