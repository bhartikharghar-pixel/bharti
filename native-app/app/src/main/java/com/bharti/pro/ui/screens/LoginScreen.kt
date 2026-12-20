package com.bharti.pro.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bharti.pro.data.Repo
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import kotlinx.coroutines.launch

/** Aapke login.html jaisa: safed card, sunehri patti, kaala button */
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
        scope.launch { try { Repo.login(email, pass) } catch (e: Exception) { err = Repo.loginError(e) } finally { busy = false } }
    }

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.height(40.dp))
            Column(
                Modifier.fillMaxWidth().shadow(14.dp, RoundedCornerShape(20.dp), ambientColor = C.Ink.copy(alpha = 0.15f), spotColor = C.Ink.copy(alpha = 0.15f))
                    .clip(RoundedCornerShape(20.dp)).background(C.Card),
            ) {
                Box(Modifier.fillMaxWidth().height(4.dp).background(C.goldBrush))
                Column(Modifier.padding(horizontal = 22.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(54.dp).clip(CircleShape).background(C.GoldSoft), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Diamond, null, tint = C.Gold, modifier = Modifier.size(30.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("BHARTI JEWELLERS", color = C.Text, style = MaterialTheme.typography.headlineMedium, letterSpacing = 1.5.sp)
                    Text("Cloud Application Login", color = C.Text2, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(20.dp))

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(false to "Malik", true to "Salesman").forEach { (v, label) ->
                            val on = salesman == v
                            Box(
                                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp))
                                    .background(if (on) C.Ink else C.Field).border(1.dp, if (on) C.Ink else C.Stroke, RoundedCornerShape(10.dp))
                                    .press { salesman = v; id = ""; err = null },
                                contentAlignment = Alignment.Center,
                            ) { Text(label, color = if (on) C.Gold else C.Text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Field(if (salesman) "Mobile Number" else "Email ID", id, { id = it }, if (salesman) Icons.Rounded.PhoneAndroid else Icons.Rounded.Email,
                        if (salesman) "98XXXXXXXX" else "admin@bharti.com", if (salesman) KeyboardType.Phone else KeyboardType.Email, ImeAction.Next)
                    Spacer(Modifier.height(12.dp))
                    Field("Password", pass, { pass = it }, Icons.Rounded.Lock, "••••••••", KeyboardType.Password, ImeAction.Done, secret = !show, onDone = { go() }) {
                        Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Dikhao", tint = C.Text3,
                            modifier = Modifier.size(20.dp).clip(CircleShape).press { show = !show })
                    }
                    AnimatedVisibility(err != null) {
                        Text(err ?: "", color = C.Red, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(10.dp)).background(C.RedSoft).padding(10.dp))
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(
                        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(C.Ink).press { go() },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (busy) CircularProgressIndicator(color = C.Gold, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        else {
                            Icon(Icons.AutoMirrored.Rounded.Login, null, tint = C.Gold, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Login to System", color = C.Gold, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun Field(
    label: String, value: String, onChange: (String) -> Unit, icon: ImageVector, hint: String,
    keyboard: KeyboardType, ime: ImeAction, secret: Boolean = false, onDone: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = C.Text2, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(5.dp))
        Row(
            Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(11.dp)).background(C.Field)
                .border(1.dp, C.Stroke, RoundedCornerShape(11.dp)).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = C.Text3, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(hint, color = C.Text3, style = MaterialTheme.typography.bodyLarge)
                BasicTextField(
                    value, onChange, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = C.Text),
                    cursorBrush = SolidColor(C.Gold),
                    visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ime),
                    keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            trailing?.invoke()
        }
    }
}
