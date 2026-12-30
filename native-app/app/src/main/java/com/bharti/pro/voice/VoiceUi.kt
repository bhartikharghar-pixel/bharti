package com.bharti.pro.voice

import android.Manifest
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.bharti.pro.data.Fmt
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.screens.FButton
import com.bharti.pro.ui.screens.FField
import com.bharti.pro.ui.theme.C
import android.content.Intent as AIntent

/** v184: upar tairta Voice ka dabba: kya suna, app ne kya poochha, draft ki lines, Save / Cancel, aur likh kar bhi */
@Composable
fun VoiceOverlay(goTab: (String) -> Unit) {
    val ctx = LocalContext.current
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { VoiceBus.uiVisible = true; VoiceBrain.onAppOpen(ctx) } // Voice mode chalu ho to service (app saamne ho tabhi)
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { VoiceBus.uiVisible = false }
    val route = VoiceBus.openRoute
    LaunchedEffect(route) {
        if (route != null) { goTab(route); VoiceBus.openRoute = null; VoiceBrain.service?.clearOpen() }
    }
    AnimatedVisibility(VoiceBus.panel, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxWidth().statusBarsPadding().imePadding().padding(horizontal = 10.dp, vertical = 54.dp)) {
            Column(
                Modifier.fillMaxWidth().shadow(14.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(C.Card)
                    .heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🎧 Voice", color = C.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    val st = when { VoiceBus.listening -> "🔴 Sun raha hoon…"; VoiceBus.speaking -> "🔊 Bol raha hoon…"; VoiceBus.active -> "Draft khula hai"; else -> "" }
                    Text(st, color = if (VoiceBus.listening) C.Red else C.Text2, style = MaterialTheme.typography.labelMedium)
                    Text("  ✕", color = C.Text2, style = MaterialTheme.typography.titleMedium, modifier = Modifier.press { VoiceBus.panel = false })
                }
                val h = VoiceBus.partial.ifBlank { VoiceBus.heard }
                if (h.isNotBlank()) Text("Suna: \"$h\"", color = C.Text2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                if (VoiceBus.active && VoiceBus.ask.isNotBlank()) Text(VoiceBus.ask, color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
                if (VoiceBus.said.isNotBlank() && !(VoiceBus.active && VoiceBus.said == VoiceBus.ask)) Text(VoiceBus.said, color = if (VoiceBus.active) C.Text2 else C.Text, style = if (VoiceBus.active) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                VoiceBus.problem?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                val rows = VoiceBus.rows
                if (VoiceBus.active && rows.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("💸 Kharcha (draft, abhi save nahi)", color = C.GoldDeep, style = MaterialTheme.typography.labelMedium)
                    rows.forEach { r ->
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).background(C.Field).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(r.amount?.let { Fmt.rs(it.toDouble()) } ?: "₹ ?", color = if (r.amount == null) C.Red else C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.8f))
                            Column(Modifier.weight(1.6f)) {
                                Text(r.note.ifBlank { "(naam nahi)" }, color = C.Text, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                Text(r.cat, color = C.Text3, style = MaterialTheme.typography.labelSmall)
                            }
                            Text(when (r.cash) { true -> "Cash"; false -> "UPI"; null -> "Cash/UPI ?" }, color = if (r.cash == null) C.Red else C.Text2, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (rows.size > 1) Text("Kul " + Fmt.rs(VoiceKharcha.total(rows).toDouble()), color = C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (VoiceBus.ready) FButton("✓ Save", Modifier.weight(1f)) { VoiceBrain.input("सेव") }
                        FButton("✕ Cancel", Modifier.weight(1f), brush = androidx.compose.ui.graphics.SolidColor(C.RedSoft), textColor = C.Red) { VoiceBrain.cancelDraft() }
                    }
                }
                val sale = VoiceBus.sale
                if (VoiceBus.active && sale.isNotEmpty()) { // v189
                    Spacer(Modifier.height(8.dp))
                    Text("🧾 Bill (draft, abhi save nahi)", color = C.GoldDeep, style = MaterialTheme.typography.labelMedium)
                    sale.forEach { (a, b) ->
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).background(C.Field).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(a, color = C.Text2, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(b, color = if (b == "₹ ?") C.Red else C.Text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (VoiceBus.active && (sale.isNotEmpty() || VoiceBus.saleReady)) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (VoiceBus.saleReady) FButton("🧾 Bill kholo", Modifier.weight(1f)) { VoiceBrain.input("खोलो") }
                        FButton("✕ Cancel", Modifier.weight(1f), brush = androidx.compose.ui.graphics.SolidColor(C.RedSoft), textColor = C.Red) { VoiceBrain.cancelDraft() }
                    }
                }
                Spacer(Modifier.height(8.dp))
                var typed by remember { mutableStateOf("") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FField(typed, { typed = it }, if (VoiceBus.sale.isNotEmpty()) "Ya likho: 6000 कैश 4000 यूपीआई" else "Ya likho: खर्चा चाय 150 कैश", Modifier.weight(1f))
                    FButton("Aage", Modifier.weight(0.35f)) { VoiceBrain.input(typed); typed = "" }
                }
                Spacer(Modifier.height(6.dp))
                FButton(if (VoiceBus.listening) "⏹ Bas" else "🎤 Bolo", busy = false) { VoiceBrain.tap(ctx) }
                if (!VoiceBus.serviceOn) Text("Voice mode band hai: sirf likh kar chalega. Settings > 🎧 Voice mode chalu karo.", color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

private fun openSettings(ctx: Context, vararg actions: String) {
    for (a in actions) try { ctx.startActivity(AIntent(a).addFlags(AIntent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Exception) {}
}

/** v184 Settings: 🎧 Voice mode (earbud tap se bolo, bina net) */
@Composable
fun VoiceModeCard() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(VoicePrefs.on(ctx)) }
    var hearSt by remember { mutableStateOf("") }
    var speakSt by remember { mutableStateOf("") }
    var canDownload by remember { mutableStateOf(false) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[Manifest.permission.RECORD_AUDIO] == true || VoiceBrain.hasMic(ctx)) { VoicePrefs.set(ctx, true); on = true; VoiceService.start(ctx) }
        else { VoicePrefs.set(ctx, false); on = false; VoiceBus.problem = "Mic ki ijaazat nahi mili" }
    }
    fun check() {
        hearSt = "Jaanch rahe hain…"; speakSt = "Jaanch rahe hain…"
        // Bolna: Hindi awaaz bina net
        var tts: TextToSpeech? = null
        tts = TextToSpeech(ctx.applicationContext) { s ->
            val t = tts
            speakSt = if (s != TextToSpeech.SUCCESS || t == null) "✗ Phone me bolne wala system (TTS) nahi mila"
            else {
                val v = try { t.voices?.filter { it.locale.language == "hi" && !it.isNetworkConnectionRequired && !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) } } catch (_: Exception) { null }
                if (!v.isNullOrEmpty()) "✓ Hindi awaaz bina net taiyaar" else "✗ Hindi awaaz bina net nahi: neeche \"Awaaz settings\" > Speech Services by Google > Hindi install karo"
            }
            try { t?.shutdown() } catch (_: Exception) {}
        }
        // Sunna: on-device Hindi (Android 13+ bata sakta hai)
        if (Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)) {
            try {
                val sr = SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
                sr.checkRecognitionSupport(VoiceEars.intent(ctx), ContextCompat.getMainExecutor(ctx), object : RecognitionSupportCallback {
                    override fun onSupportResult(s: RecognitionSupport) {
                        fun hi(l: List<String>) = l.any { it.lowercase().startsWith("hi") }
                        when {
                            hi(s.installedOnDeviceLanguages) -> { hearSt = "✓ Hindi sunna bina net taiyaar"; canDownload = false }
                            hi(s.pendingOnDeviceLanguages) -> { hearSt = "… Hindi pack download ho raha hai"; canDownload = false }
                            hi(s.supportedOnDeviceLanguages) || hi(s.onlineLanguages) -> { hearSt = "✗ Hindi bina-net pack nahi hai: \"Hindi pack lo\" dabao (ek baar net chahiye)"; canDownload = true }
                            else -> { hearSt = "✗ Is phone ka on-device system Hindi nahi jaanta. Google app ka offline Hindi try karo."; canDownload = false }
                        }
                        try { sr.destroy() } catch (_: Exception) {}
                    }
                    override fun onError(error: Int) { hearSt = "? Pata nahi chala (code $error). Bol kar test karo."; try { sr.destroy() } catch (_: Exception) {} }
                })
            } catch (_: Exception) { hearSt = "? Pata nahi chala. Bol kar test karo." }
        } else hearSt = if (SpeechRecognizer.isRecognitionAvailable(ctx)) "? Ye phone khud nahi batata. Net band karke \"Abhi bolo\" se test karo." else "✗ Phone me bolne-se-likhne wala system nahi mila"
    }
    LaunchedEffect(on) { if (on) check() }

    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("🎧 Voice mode (earbud)", color = C.Text, style = MaterialTheme.typography.titleSmall)
                Text("Earbud par tap karke bolo, bina net. Kharcha: \"खर्चा चाय 150 और पानी 50 कैश\", save sirf \"सेव\" bolne par. Bill: \"बिल रमेश चांदी की पायल 50 ग्राम 6000 कैश\", bhara hua Naya Bill khulega, Save khud dabana.",
                    color = C.Text3, style = MaterialTheme.typography.bodySmall)
            }
            Switch(on, { v ->
                if (v) {
                    val need = buildList { add(Manifest.permission.RECORD_AUDIO); if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS); if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT) }
                    perm.launch(need.toTypedArray())
                } else { VoicePrefs.set(ctx, false); on = false; VoiceService.stop(ctx); VoiceBus.panel = false }
            }, modifier = Modifier.semantics { contentDescription = "Voice mode switch" })
        }
        if (on) {
            Spacer(Modifier.height(8.dp))
            Text("Sunna: $hearSt", color = if (hearSt.startsWith("✓")) C.Green else C.Text2, style = MaterialTheme.typography.bodySmall)
            Text("Bolna: $speakSt", color = if (speakSt.startsWith("✓")) C.Green else C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FButton("🎤 Abhi bolo", Modifier.weight(1f)) { VoiceBrain.tap(ctx) }
                FButton("↻ Jaanch", Modifier.weight(0.7f), brush = C.goldBrush, textColor = C.Ink) { check() }
            }
            if (canDownload && Build.VERSION.SDK_INT >= 33) {
                Spacer(Modifier.height(6.dp))
                FButton("⬇ Hindi pack lo", brush = C.goldBrush, textColor = C.Ink) {
                    if (Build.VERSION.SDK_INT >= 33) try { val sr = SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx); sr.triggerModelDownload(VoiceEars.intent(ctx)); hearSt = "… Download shuru (phone ka notification dekho)"; canDownload = false } catch (_: Exception) { hearSt = "Download shuru nahi hua" }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FButton("Awaaz settings", Modifier.weight(1f), brush = androidx.compose.ui.graphics.SolidColor(C.Field), textColor = C.Text) { openSettings(ctx, "com.android.settings.TTS_SETTINGS", Settings.ACTION_SETTINGS) }
                FButton("Sunna settings", Modifier.weight(1f), brush = androidx.compose.ui.graphics.SolidColor(C.Field), textColor = C.Text) { openSettings(ctx, Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_SETTINGS) }
            }
            Text("Bina net ke liye ek baar net par Hindi pack lena hota hai: Google app > Settings > Voice > Offline speech recognition > Hindi, aur Speech Services by Google > Hindi awaaz. " +
                "Voice mode chalu rahe tab earbud ka Play/Pause tap music ki jagah is app me jaata hai. OnePlus Buds me tap ka kaam HeyMelody / Bluetooth settings me Play/Pause rakhna.",
                color = C.Text3, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
