package com.bharti.pro.offline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.screens.FButton
import com.bharti.pro.ui.screens.FField
import com.bharti.pro.ui.screens.FLabel
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Offline app ka login: pehli baar malik apna ID / password banata hai (isi phone me), baad me usi se khulta hai */
@Composable
fun OfflineLogin() {
    var first by remember { mutableStateOf(!SqlStore.hasOwner()) }
    var who by remember { mutableStateOf("Malik") }
    var id by remember { mutableStateOf("") }
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun go() {
        if (busy) return
        val sm = !first && who == "Salesman"; val e = if (sm) Repo.salesmanEmail(id) else id.trim().lowercase()
        err = when {
            id.isBlank() -> if (sm) "Mobile number daalo" else "Login ID daalo"
            !sm && e.endsWith("@bhartisales.in") -> "Ye salesman ka login hai. Upar Salesman chuno."
            p1.isBlank() -> "Password daalo"
            first && p1.length < 6 -> "Password kam se kam 6 akshar ka rakho"
            first && p1 != p2 -> "Dono password alag hain"
            else -> null
        }
        if (err != null) return
        busy = true
        scope.launch {
            try { if (first) Repo.auth.createUserWithEmailAndPassword(e, p1).await() else Repo.login(e, p1) }
            catch (x: Exception) { err = if (x is IllegalStateException) x.message else if (first) "Login nahi bana: ${x.message}" else "ID ya password galat hai" }
            finally { busy = false; first = !SqlStore.hasOwner() }
        }
    }
    Column(Modifier.fillMaxSize().background(C.Bg).statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.Center) {
        Glass(Modifier.fillMaxWidth(), highlight = true) {
            Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("OFFLINE APP", color = C.Text, style = MaterialTheme.typography.headlineMedium)
                Text(if (first) "Pehli baar: apna login banao" else "Data sirf isi phone me hai", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(10.dp))
            if (!first) { Seg(listOf("Malik", "Salesman"), who, { who = it; id = ""; err = null }); Spacer(Modifier.height(10.dp)) }
            FLabel(if (!first && who == "Salesman") "Mobile number" else "Login ID"); FField(id, { id = it }, if (first) "Naam ya mobile" else "")
            Spacer(Modifier.height(8.dp))
            FLabel("Password"); FField(p1, { p1 = it }, if (first) "Kam se kam 6 akshar" else "", password = true)
            if (first) { Spacer(Modifier.height(8.dp)); FLabel("Password dobara"); FField(p2, { p2 = it }, "", password = true)
                Text("Ye ID aur password likh kar rakho. Bhoolne par abhi wapas banane ka tareeka nahi hai.", color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton(if (first) "Login banao" else "Login karo", busy = busy) { go() }
        }
    }
}
