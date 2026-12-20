package com.bharti.pro.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.GoldText
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

@Composable
fun LoginScreen() {
    var salesman by remember { mutableStateOf(false) }
    var id by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    fun go() {
        if (busy) return
        err = null
        val email = if (salesman) Repo.salesmanEmail(id) else id.trim()
        if (id.isBlank() || pass.isBlank()) { err = if (salesman) "Mobile number aur password daaliye" else "Email aur password daaliye"; return }
        if (!salesman && email.lowercase().endsWith("@bhartisales.in")) { err = "Ye salesman ka login hai. Upar 'Salesman' chuniye."; return }
        focus.clearFocus(); busy = true
        scope.launch {
            try { Repo.login(email, pass) } catch (e: Exception) { err = Repo.loginError(e) } finally { busy = false }
        }
    }

    // Peeche dheere ghoomti sunehri roshni
    val t = rememberInfiniteTransition(label = "glow")
    val ang by t.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "g")

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0x66A01E44), Color.Transparent), center = Offset(size.width * (0.2f + 0.6f * ang), size.height * 0.18f), radius = size.width * 0.9f),
                radius = size.width * 0.9f, center = Offset(size.width * (0.2f + 0.6f * ang), size.height * 0.18f),
            )
            drawCircle(
                Brush.radialGradient(listOf(Color(0x33E2B961), Color.Transparent), center = Offset(size.width * (0.9f - 0.5f * ang), size.height * 0.75f), radius = size.width * 0.7f),
                radius = size.width * 0.7f, center = Offset(size.width * (0.9f - 0.5f * ang), size.height * 0.75f),
            )
        }
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(70.dp))
            Box(
                Modifier.size(92.dp).clip(RoundedCornerShape(30.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF8E1B3A), Color(0xFF3B0A17))))
                    .border(1.5.dp, C.goldBrush, RoundedCornerShape(30.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Diamond, null, tint = C.GoldLight, modifier = Modifier.size(46.dp)) }
            Spacer(Modifier.height(22.dp))
            GoldText("BHARTI JEWELLERS", MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing * 4))
            Spacer(Modifier.height(6.dp))
            Text("Dukaan ka poora hisaab, ek jagah", color = C.Text2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(40.dp))

            // Malik / Salesman
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x14FFFFFF))
                    .border(1.dp, C.StrokeSoft, RoundedCornerShape(18.dp)).padding(5.dp),
            ) {
                listOf(false to "Malik", true to "Salesman").forEach { (v, label) ->
                    val on = salesman == v
                    Box(
                        Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (on) C.goldBrush else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                            .press { salesman = v; id = ""; err = null },
                        contentAlignment = Alignment.Center,
                    ) { Text(label, color = if (on) Color(0xFF2A1A00) else C.Text2, style = MaterialTheme.typography.titleSmall) }
                }
            }
            Spacer(Modifier.height(18.dp))

            AnimatedContent(salesman, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "id") { sm ->
                Field(
                    value = id, onChange = { id = it },
                    label = if (sm) "Mobile number" else "Email",
                    icon = if (sm) Icons.Rounded.PhoneAndroid else Icons.Rounded.Email,
                    keyboard = if (sm) KeyboardType.Phone else KeyboardType.Email,
                    ime = ImeAction.Next,
                )
            }
            Spacer(Modifier.height(12.dp))
            Field(
                value = pass, onChange = { pass = it }, label = "Password", icon = Icons.Rounded.Lock,
                keyboard = KeyboardType.Password, ime = ImeAction.Done, onDone = { go() },
                secret = !show,
                trailing = {
                    Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Dikhao",
                        tint = C.Text2, modifier = Modifier.clip(CircleShape).press { show = !show }.padding(8.dp))
                },
            )

            AnimatedVisibility(err != null) {
                Text(err ?: "", color = C.Red, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(12.dp))
                        .background(C.Red.copy(alpha = 0.12f)).padding(12.dp))
            }
            Spacer(Modifier.height(24.dp))

            Box(
                Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(18.dp)).background(C.goldBrush).press { go() },
                contentAlignment = Alignment.Center,
            ) {
                if (busy) CircularProgressIndicator(color = Color(0xFF2A1A00), strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
                else Text("Login karein", color = Color(0xFF2A1A00), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(18.dp))
            Text("Wahi login jo website par chalta hai", color = C.Text3, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun Field(
    value: String, onChange: (String) -> Unit, label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    keyboard: KeyboardType, ime: ImeAction, onDone: (() -> Unit)? = null,
    secret: Boolean = false, trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true,
        label = { Text(label) },
        leadingIcon = { Icon(icon, null, tint = C.Gold) },
        trailingIcon = trailing,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ime),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = C.Gold, unfocusedBorderColor = C.StrokeSoft,
            focusedLabelColor = C.Gold, unfocusedLabelColor = C.Text3,
            focusedContainerColor = Color(0x10FFFFFF), unfocusedContainerColor = Color(0x0AFFFFFF),
            cursorColor = C.Gold, focusedTextColor = C.Text, unfocusedTextColor = C.Text,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
