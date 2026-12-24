package com.bharti.pro.offline

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.press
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
    val ctx = LocalContext.current
    var reset by remember { mutableStateOf(false) }
    // Password bhool gaye: phone ka apna lock (PIN / pattern / ungli) khule tabhi naya password
    val lock = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) { reset = true; p1 = ""; p2 = ""; err = null } else err = "Phone ka lock nahi khula"
    }
    fun forgot() {
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!km.isDeviceSecure) { err = "Is phone par lock (PIN / pattern) nahi hai. Phone Settings me lock lagao, phir yahan aao."; return }
        @Suppress("DEPRECATION") val i = km.createConfirmDeviceCredentialIntent("Naya password banao", "Pehle phone ka lock kholo")
        if (i == null) err = "Phone ka lock nahi khula" else lock.launch(i)
    }
    if (reset) { ResetForm(SqlStore.owner() ?: "") { reset = false }; return }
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
            try { if (first) Repo.auth.createUserWithEmailAndPassword(e, p1).await() else try { Repo.login(e, p1) } catch (x: Exception) {
                // email se password badla ho to phone ka purana password nahi chalega: net par account se dekho
                if (sm || !License.ON || e != License.s?.user) throw x
                License.login(e, p1, true)
            } }
            catch (x: Exception) { err = if (x is IllegalStateException) x.message else if (first) "Login nahi bana: ${x.message}" else "ID ya password galat hai" }
            finally { busy = false; first = !SqlStore.hasOwner() }
        }
    }
    Column(Modifier.fillMaxSize().background(C.Bg).statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.Center) {
        BrandHead()
        Glass(Modifier.fillMaxWidth(), highlight = true) {
            Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(com.bharti.pro.data.Shop.p.name.uppercase().ifBlank { "LOGIN" }, color = C.Text, style = MaterialTheme.typography.headlineMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(if (first) "Pehli baar: apna login banao" else "Data sirf isi phone me hai", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(10.dp))
            if (!first) { Seg(listOf("Malik", "Salesman"), who, { who = it; id = ""; err = null }); Spacer(Modifier.height(10.dp)) }
            FLabel(if (!first && who == "Salesman") "Mobile number" else "Login ID"); FField(id, { id = it }, if (first) "Naam ya mobile" else "")
            Spacer(Modifier.height(8.dp))
            FLabel("Password"); FField(p1, { p1 = it }, if (first) "Kam se kam 6 akshar" else "", password = true)
            if (first) { Spacer(Modifier.height(8.dp)); FLabel("Password dobara"); FField(p2, { p2 = it }, "", password = true)
                Text("Ye ID aur password likh kar rakho. Bhool gaye to phone ke apne lock se naya ban jayega, isliye phone par lock zaroor rakho.", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton(if (first) "Login banao" else "Login karo", busy = busy) { go() }
            if (!first && who == "Malik" && License.ON) { OrLine(); GoogleButton(busy = busy) {
                // v157: Google wale account ka phone par password nahi hota: net par Google se andar
                busy = true; err = null
                scope.launch { try { if (!License.google(GoogleLogin.pick(ctx), true)) err = "Nahi hua" } catch (_: GoogleLogin.Cancel) {} catch (x: Exception) { err = x.message ?: "Nahi hua" } finally { busy = false; first = !SqlStore.hasOwner() } }
            } }
            if (!first && who == "Malik") Text("Password bhool gaye?", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp).press { forgot() })
            if (first) Text("Purana data hai? Login banane ke baad Settings > Restore from File se wapas lao.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun ResetForm(owner: String, onClose: () -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(C.Bg).statusBarsPadding().navigationBarsPadding().imePadding().padding(20.dp), verticalArrangement = Arrangement.Center) {
        Glass(Modifier.fillMaxWidth(), highlight = true) {
            Text("Naya password", color = C.Text, style = MaterialTheme.typography.headlineSmall)
            Text("Aapka Login ID: $owner", color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
            FLabel("Naya password"); FField(a, { a = it }, "Kam se kam 6 akshar", password = true)
            Spacer(Modifier.height(8.dp))
            FLabel("Password dobara"); FField(b, { b = it }, "", password = true)
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp)) }
            Spacer(Modifier.height(14.dp))
            FButton("Password badlo", busy = busy) {
                err = if (a.length < 6) "Password kam se kam 6 akshar ka rakho" else if (a != b) "Dono password alag hain" else null
                if (err == null) { busy = true; scope.launch { try { Repo.auth.resetOwner(a).await() } catch (e: Exception) { err = "Password nahi badla: ${e.message}" } finally { busy = false } } }
            }
            Text("Wapas", color = C.Text2, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp).press(onClose))
        }
    }
}
