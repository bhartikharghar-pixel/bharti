package com.bharti.pro.data

import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

/** esalary.html hubahu: saveEmployee (naya / badlo) aur saveTransaction ka bina-cash hissa (Leave Deduction ledger entry) */
object StaffWriter {
    private val db get() = Repo.db
    private fun j(v: Double): Any = if (v % 1.0 == 0.0 && Math.abs(v) < 1e15) v.toLong() else v

    suspend fun save(editId: String?, name: String, phone: String, role: String, joinDate: LocalDate, salary: Double, status: String): String {
        if (name.isBlank()) throw IllegalStateException("Naam aur tareekh zaroori hai")
        val data = linkedMapOf<String, Any?>("name" to name.trim(), "phone" to phone.trim(), "role" to role.trim(), "joinDate" to joinDate.toString(),
            "salary" to j(salary), "status" to status)
        if (editId != null) {
            val ref = db.collection("employees").document(editId)
            val old = ref.get().await().data ?: throw IllegalStateException("Staff nahi mila")
            data["ledgerEntries"] = old["ledgerEntries"] ?: emptyList<Any>()
            ref.set(data, SetOptions.merge()).await()
            return editId
        }
        data["ledgerEntries"] = emptyList<Any>()
        val id = System.currentTimeMillis().toString(); data["id"] = id
        db.collection("employees").document(id).set(data).await()
        return id
    }

    /** Chhutti ki katauti / penalty: NAMA "Leave Deduction" (cash par asar nahi) */
    suspend fun leaveDeduction(empDocId: String, amount: Double, date: LocalDate, note: String) {
        if (amount <= 0) throw IllegalStateException("Sahi rakam likho")
        val ref = db.collection("employees").document(empDocId)
        val emp = ref.get().await().data ?: throw IllegalStateException("Staff nahi mila")
        val list = ((emp["ledgerEntries"] as? List<*>) ?: emptyList<Any>()).toMutableList<Any?>()
        list.add(linkedMapOf("id" to "ledg_" + System.currentTimeMillis(), "date" to date.toString() + "T00:00:00.000Z", "type" to "NAMA",
            "category" to "Leave Deduction", "amount" to j(amount), "note" to note.ifBlank { "Leave Deduction" }))
        ref.set(mapOf("ledgerEntries" to list), SetOptions.merge()).await()
    }
}
