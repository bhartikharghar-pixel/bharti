package com.bharti.pro.offline

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.Seg
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.screens.FButton
import com.bharti.pro.ui.screens.FField
import com.bharti.pro.ui.screens.FLabel
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun day(ms: Long) = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
private fun askSeller(ctx: Context) {
    val x = License.s; val t = "Namaste, mujhe ${Brand.NAME} app ka plan badhwana hai.\nAccount: ${x?.user ?: ""}\nDukaan: ${x?.shop ?: ""}"
    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${License.contact.let { if (it.length == 10) "91$it" else it }}?text=" + Uri.encode(t))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
}

/** Account banao / login / email ka link / jaanch: License.gate() OK na ho tab app ki jagah yahi dikhta hai */
@Composable
fun AccountGate() {
    val g = License.gate(); val p = License.pending; val old = License.s
    Column(Modifier.fillMaxSize().background(C.Bg).statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.Center) {
        BrandHead()
        Glass(Modifier.fillMaxWidth(), highlight = true) {
            Column(Modifier.fillMaxWidth().padding(6.dp)) {
                when {
                    p != null -> VerifyForm(p)
                    g == License.Gate.NET || g == License.Gate.CLOCK -> CheckForm(g)
                    else -> SignForm(g, old?.user ?: "")
                }
            }
        }
    }
}

@Composable private fun Head(t: String, sub: String) {
    Text(t, color = C.Text, style = MaterialTheme.typography.headlineSmall)
    Text(sub, color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
}
@Composable private fun Field(l: String, v: String, set: (String) -> Unit, hint: String = "", digits: Boolean = false, pass: Boolean = false) {
    FLabel(l); FField(v, set, hint, digitsOnly = digits, password = pass); Spacer(Modifier.height(8.dp))
}
@Composable private fun Note(err: String?, msg: String?) {
    err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 6.dp)) }
    msg?.let { Text(it, color = C.Green, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 6.dp)) }
}
@Composable private fun LinkText(t: String, f: () -> Unit) = Text(t, color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { f() }.padding(vertical = 10.dp))
private fun bad(name: String, shop: String, phone: String, city: String) = when {
    name.isBlank() -> "Apna naam likho"
    shop.isBlank() -> "Dukaan ka naam likho"
    phone.length != 10 -> "Mobile number 10 ank ka daalo"
    city.isBlank() -> "Shehar likho"
    else -> null
}

@Composable
private fun SignForm(g: License.Gate, known: String) {
    var new by rememberSaveable { mutableStateOf(g == License.Gate.SIGNIN) }
    var name by rememberSaveable { mutableStateOf("") }; var shop by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }; var city by rememberSaveable { mutableStateOf("") }
    var mail by rememberSaveable { mutableStateOf(known) }; var p1 by remember { mutableStateOf("") }; var p2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf<String?>(null) }; var msg by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf(false) }
    var gTok by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    fun run(f: suspend () -> Unit) { if (busy) return; busy = true; err = null; msg = null; scope.launch { try { f() } catch (_: GoogleLogin.Cancel) {} catch (e: Exception) { err = e.message ?: "Nahi hua" } finally { busy = false } } }
    /** v157: Google se. move = doosre phone se yahan laao (wahi token dobara) */
    fun google(move: Boolean = false) = run { val t = gTok.takeIf { move } ?: GoogleLogin.pick(ctx); gTok = t; if (!License.google(t, move)) ask = true }
    fun go(move: Boolean = false) {
        gTok = null
        err = if (new) bad(name, shop, phone, city) ?: when {
            !Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}").matches(mail.trim()) -> "Email sahi nahi hai"
            p1.length < 6 -> "Password kam se kam 6 akshar ka rakho"
            p1 != p2 -> "Dono password alag hain"
            else -> null
        } else if (mail.isBlank()) "Email ya ID daalo" else if (p1.isBlank()) "Password daalo" else null
        if (err != null) return
        run { if (new) License.signUp(name.trim(), shop.trim(), phone, city.trim(), mail, p1) else if (!License.login(mail, p1, move)) ask = true }
    }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, containerColor = C.Card, title = { Text("Doosre phone par chalu hai", style = MaterialTheme.typography.titleMedium) },
        text = { Text("Ek account ek hi phone par chalta hai. Yahan chalu karoge to purane phone par band ho jayega. Purana data yahan apne aap nahi aata: purane phone se backup le lo, phir yahan Restore karo.\n\nAgar yahi phone hai aur app hata kar dobara daala hai, tab bhi neeche wala button dabao.") },
        confirmButton = { TextButton({ ask = false; if (gTok != null) google(true) else go(true) }) { Text("Is phone par chalu karo", color = C.Blue) } }, dismissButton = { TextButton({ ask = false }) { Text("Ruko", color = C.Text2) } })

    when (g) {
        License.Gate.MOVED -> Head("Dobara login karo", "Ye account doosre phone par chalu ho gaya hai. Isi phone par chalana ho to login karo. Is phone ka data yahin hai.")
        License.Gate.RELOGIN -> Head("Dobara login karo", "Password badla gaya hai ya login purana ho gaya. Naye password se login karo. Aapka data yahin hai.")
        else -> { Head(if (new) "Naya account banao" else "Login karo", if (new) "${License.trialDays} din free. Internet chahiye." else "Internet chahiye."); Seg(listOf("Naya account", "Login"), if (new) "Naya account" else "Login", { new = it == "Naya account"; err = null; msg = null }); Spacer(Modifier.height(12.dp)) }
    }
    GoogleButton(if (new) "Google se account banao" else "Google se login", busy = busy) { google() }
    if (new) Text("Email ka link aur password nahi chahiye", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
    OrLine()
    if (new) {
        Field("Aapka naam", name, { name = it.take(60) }); Field("Dukaan ka naam (English me)", shop, { shop = it.take(60) })
        Field("Mobile number", phone, { phone = it.take(10) }, digits = true); Field("Shehar", city, { city = it.take(40) })
        Field("Email", mail, { mail = it.trim().take(80) }, "Isi par link aayega")
    } else Field("Email ya ID", mail, { mail = it.trim().take(80) })
    Field("Password", p1, { p1 = it }, if (new) "Kam se kam 6 akshar" else "", pass = true)
    if (new) Field("Password dobara", p2, { p2 = it }, pass = true)
    Note(err, msg); Spacer(Modifier.height(4.dp))
    FButton(if (new) "Account banao" else "Login karo", busy = busy) { go() }
    if (!new) LinkText("Password bhool gaye?") { if (mail.isBlank()) err = "Upar apna email likho" else run { License.forgot(mail); msg = "Naya password banane ka link $mail par bheja hai. Spam bhi dekho." } }
    if (new) Text("Account banane par aapka naam, dukaan, mobile, shehar, email aur plan ki jaankari app banane wale ke paas jayegi. Bikri, girvi aur grahak ka hisaab isi phone me rehta hai.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun VerifyForm(p: License.P) {
    var name by rememberSaveable(p.uid) { mutableStateOf(p.name) }; var shop by rememberSaveable(p.uid) { mutableStateOf(p.shop) }
    var phone by rememberSaveable(p.uid) { mutableStateOf(p.phone) }; var city by rememberSaveable(p.uid) { mutableStateOf(p.city) }
    val need = remember(p.uid) { p.shop.isBlank() }
    var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf(License.mailErr) }; var msg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun run(f: suspend () -> Unit) { if (busy) return; busy = true; err = null; msg = null; scope.launch { try { f() } catch (e: Exception) { err = e.message ?: "Nahi hua" } finally { busy = false } } }
    if (p.google) Head("Dukaan ki jaankari bharo", "${p.email} Google se pakka ho gaya. Bas ye jaankari bhar kar account chalu karo.")
    else Head("Email pakka karo", "${p.email} par ek link bheja hai. Use kholo, phir yahan wapas aakar neeche dabao. Mail na dikhe to Spam me dekho.")
    if (need || p.google) {
        Field("Aapka naam", name, { name = it.take(60) }); Field("Dukaan ka naam (English me)", shop, { shop = it.take(60) })
        Field("Mobile number", phone, { phone = it.take(10) }, digits = true); Field("Shehar", city, { city = it.take(40) })
    }
    Note(err, msg); Spacer(Modifier.height(4.dp))
    FButton(if (p.google) "Account chalu karo" else "Maine link khol diya", busy = busy) { val b = bad(name, shop, phone, city); if (b != null) err = b else run { License.confirm(name, shop, phone, city) } }
    if (!p.google) LinkText("Link dobara bhejo") { run { License.resend(); msg = "Link dobara bheja" } }
    LinkText("Doosra email ya login") { License.dropPending() }
    if (p.google) Text("Account chalu karne par aapka naam, dukaan, mobile, shehar, email aur plan ki jaankari app banane wale ke paas jayegi. Bikri, girvi aur grahak ka hisaab isi phone me rehta hai.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun CheckForm(g: License.Gate) {
    var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf<String?>(null) }; val scope = rememberCoroutineScope()
    fun go() { if (busy) return; busy = true; err = null; scope.launch { try { License.check() } catch (e: Exception) { err = e.message } finally { busy = false } } }
    LaunchedEffect(Unit) { go() }
    if (g == License.Gate.CLOCK) Head("Phone ki tareekh dekho", "Phone ki tareekh ya samay peeche hai. Use sahi karo aur internet chalu karke jaanch karo.")
    else Head("Internet chalu karo", "Plan ki jaanch ${License.CHECK_DAYS + License.GRACE_DAYS} din se nahi hui. Ek baar internet chalu karke jaanch karo. Aapka data yahin surakshit hai.")
    Note(err, null); FButton("Jaanch karo", busy = busy) { go() }
}

private var shownDay = 0L
/** Har page ke upar: plan khatam hone ki chetawani (din me ek baar) aur ruki hui entry ka karan */
@Composable
fun PlanNotice() {
    if (!License.ON) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { scope.launch { License.touch() } }
    if (License.gate() != License.Gate.OK) return
    val x = License.s ?: return; val over = License.over(); val left = License.daysLeft(); val net = License.netDays()
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(License.hits) { if (License.hits > 0 && over) open = true }
    LaunchedEffect(License.tick, over) {
        val t = System.currentTimeMillis() / 86_400_000L
        if ((over || left <= License.WARN_DAYS || net != null) && shownDay != t) { shownDay = t; open = true }
        if (!over && left > License.WARN_DAYS && net == null) open = false
    }
    if (open) AlertDialog(onDismissRequest = { open = false }, containerColor = C.Card,
        title = { Text(if (over) (if (x.active) "Plan khatam ho gaya" else "Account band hai") else if (left <= License.WARN_DAYS) "Plan $left din me khatam hoga" else "Internet chalu karo", style = MaterialTheme.typography.titleMedium) },
        text = { Text(if (over) "Purana data dekh sakte ho aur backup le sakte ho. Nayi entry band hai." + (if (x.active) " Plan ${day(x.expiry)} tak tha." else "") + " Chalu karwane ke liye app wale se baat karo."
            else if (left <= License.WARN_DAYS) "Plan ${day(x.expiry)} tak hai. Samay par badhwa lo, taaki kaam na ruke." else "Plan ki jaanch baaki hai. Internet chalu karke app kholo, warna $net din baad app ruk jayega.") },
        confirmButton = { if (License.contact.isNotEmpty() && (over || left <= License.WARN_DAYS)) TextButton({ open = false; askSeller(ctx) }) { Text("WhatsApp karo", color = C.Blue) } },
        dismissButton = { TextButton({ open = false }) { Text("Theek hai", color = C.Text2) } })
}

/** Settings: mera account aur plan */
@Composable
fun AccountCard() {
    if (!License.ON) return
    val x = License.s ?: return; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }; var note by remember { mutableStateOf<String?>(null) }
    Glass(Modifier.fillMaxWidth()) {
        Text("👤 Mera account", color = C.Text, style = MaterialTheme.typography.titleSmall)
        Text(x.user, color = C.Text2, style = MaterialTheme.typography.bodySmall)
        Text(if (License.over()) (if (x.active) "Plan khatam: ${day(x.expiry)}" else "Account band hai") else "Plan ${x.plan}: ${day(x.expiry)} tak (${License.daysLeft()} din baaki)", color = if (License.over()) C.Red else C.Green, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            LinkText(if (busy) "Jaanch ho rahi hai" else "Abhi jaanch karo") { if (!busy) { busy = true; scope.launch { note = try { License.check(); "Jaanch ho gayi" } catch (e: Exception) { e.message } finally { busy = false } } } }
            if (License.contact.isNotEmpty()) LinkText("Plan badhwao") { askSeller(ctx) }
        }
        note?.let { Text(it, color = C.Text3, style = MaterialTheme.typography.bodySmall) }
    }
}
