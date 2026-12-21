package com.bharti.pro.data


/** quick.html Uchina (galle se kisi ko udhaar diya paisa): settings/rokad_uchina_list. addUchinaEntry / applyUchinaReturn hubahu */
object UchinaWriter {
    private val db get() = Repo.db
    private fun j(v: Double): Any = OrderWriter.jsNum(v)
    private fun pf(v: Any?) = QuickDay.pf(v)

    @Suppress("UNCHECKED_CAST")
    private suspend fun load(): MutableList<LinkedHashMap<String, Any?>> =
        ((db.collection("settings").document("rokad_uchina_list").bGet().get("value") as? List<*>) ?: emptyList<Any>())
            .mapNotNull { (it as? Map<String, Any?>)?.let { m -> LinkedHashMap(m) } }.toMutableList()

    private suspend fun save(list: List<Map<String, Any?>>) {
        db.collection("settings").document("rokad_uchina_list").bSet(linkedMapOf("id" to "rokad_uchina_list", "key" to "rokad_uchina_list", "value" to list))
    }

    private suspend fun lockedDay(day: String): Boolean {
        @Suppress("UNCHECKED_CAST")
        val h = (db.collection("settings").document("cash_milan_history").bGet().get("value") as? Map<String, Any?>) ?: emptyMap()
        return QuickDay.isLocked(h, day)
    }

    data class Active(val id: String, val name: String, val amount: Double, val givenDate: String)

    /** getUchinaActiveOnDate (din ke ant me), naam se jode */
    fun activeOn(list: List<Map<String, Any?>>?, day: String): List<Active> {
        val m = LinkedHashMap<String, Active>()
        (list ?: emptyList()).forEach { u ->
            val g = u.str("givenDate").ifEmpty { "2000-01-01" }
            val r = u["returnedDate"]?.toString()?.takeIf { it.isNotEmpty() && it != "null" }
            if (g <= day && (r == null || r > day)) {
                val k = u.str("name").trim().lowercase()
                val cur = m[k]
                m[k] = if (cur == null) Active(u.str("id"), u.str("name").trim(), pf(u["amount"]), u.str("givenDate")) else cur.copy(amount = cur.amount + pf(u["amount"]))
            }
        }
        return m.values.toList()
    }

    suspend fun add(day: String, name: String, amount: Double) = pakka { add0(day, name, amount) } // v116
    private suspend fun add0(day: String, name: String, amount: Double) {
        if (lockedDay(day)) throw IllegalStateException("Ye din lock hai! Uchina jodne ke liye pehle Unlock karein.")
        val n = name.trim(); val a = Math.abs(amount)
        if (n.isEmpty() || a <= 0) throw IllegalStateException("Naam aur rakam dono bharein")
        val list = load()
        val same = list.firstOrNull { it.str("name").trim().lowercase() == n.lowercase() && it.str("givenDate") == day &&
            (it.str("returnedDate").isEmpty() || it.str("returnedDate") > day) }
        if (same != null) same["amount"] = j(pf(same["amount"]) + a)
        else list += linkedMapOf("id" to "uch_${System.currentTimeMillis()}", "name" to n, "amount" to j(a), "givenDate" to day, "returnedDate" to null)
        save(list)
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun checkPin(pin: String) {
        val cur = db.collection("settings").document("security_pin").bGet().get("value") as? Map<String, Any?>
        val hash = cur?.get("hash")?.toString()
        val ok = if (!hash.isNullOrEmpty()) OfficeWriter.pinHash(pin) == hash else pin == "1234"
        if (!ok) throw IllegalStateException("❌ Galat Code! Sahi Security PIN dalein.")
    }

    /** Lautata hai bacha hua (0 = khatam) */
    suspend fun giveBack(day: String, id: String, returnAmt: Double, total: Double): Double = pakka { giveBack0(day, id, returnAmt, total) } // v116
    private suspend fun giveBack0(day: String, id: String, returnAmt: Double, total: Double): Double {
        if (lockedDay(day)) throw IllegalStateException("Ye din lock hai! Pehle Unlock karein.")
        if (returnAmt <= 0 || returnAmt > total) throw IllegalStateException("Sahi rakam daalo (₹${RepairFlow.js(total)} tak)")
        val list = load()
        val t = list.firstOrNull { it.str("id") == id } ?: throw IllegalStateException("Uchina nahi mila")
        val key = t.str("name").trim().lowercase(); val disp = t.str("name").trim()
        val out = list.filter { u ->
            if (u.str("name").trim().lowercase() == key && (u.str("returnedDate").isEmpty() || u.str("returnedDate") > day)) {
                if (u.str("givenDate") >= day) false else { u["returnedDate"] = day; true }
            } else true
        }.toMutableList()
        val left = Math.round((total - returnAmt) * 100) / 100.0
        if (left > 0) out += linkedMapOf("id" to "uch_${System.currentTimeMillis()}", "name" to disp, "amount" to j(left), "givenDate" to day, "returnedDate" to null,
            "note" to "Kuch hissa wapas: ₹${RepairFlow.js(returnAmt)} aaya (pehle ₹${RepairFlow.js(total)})")
        save(out)
        return left
    }
}
