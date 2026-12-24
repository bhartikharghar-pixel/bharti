package com.bharti.pro.offline

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.bharti.pro.BuildConfig
import com.bharti.pro.ui.screens.FButton
import com.bharti.pro.ui.theme.C
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.io.File

/** v157: "Google se login" (offline app ka account). Google account chuno -> ID token -> License.google(). */
object GoogleLogin {
    /** Client ne Google ka chunna khud band kiya: koi galti mat dikhao */
    class Cancel : Exception("")

    /** Emulator jaanch (account_ui.py): sirf jab account server emulator ho (http://), files/test_google me nakli token */
    private fun testToken(ctx: Context): String? =
        if (!BuildConfig.LIC_AUTH.startsWith("http://")) null else File(ctx.filesDir, "test_google").takeIf { it.exists() }?.readText()?.trim()?.ifEmpty { null }

    /** ctx = Activity. Lautata hai Google ka ID token. */
    suspend fun pick(ctx: Context): String {
        testToken(ctx)?.let { return it }
        val client = License.googleClient()
        val req = GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(client).build()).build()
        val c = try { CredentialManager.create(ctx).getCredential(ctx, req).credential }
        catch (e: GetCredentialCancellationException) { throw Cancel() }
        catch (e: NoCredentialException) { throw LicError("GOOGLE", "Phone me Google account nahi mila. Phone ki Settings > Accounts me Google account jodo, ya email aur password se karo.") }
        catch (e: GetCredentialException) {
            val m = e.message.orEmpty()
            throw LicError("GOOGLE", if ("28444" in m || "10:" in m || "DEVELOPER" in m.uppercase()) "Google se login abhi chalu nahi hua (app ki pehchaan Firebase me baaki). App wale se baat karo, tab tak email aur password se karo."
                else "Google se login nahi hua. Net dekho aur dobara dabao. ($m)")
        }
        if (c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) return GoogleIdTokenCredential.createFrom(c.data).idToken
        throw LicError("GOOGLE", "Google se login nahi hua. Dobara dabao.")
    }
}

/** Safed "Google se login" button */
@Composable
fun GoogleButton(text: String = "Google se login", busy: Boolean, onClick: () -> Unit) =
    FButton(text, Modifier.border(1.dp, C.Text3, RoundedCornerShape(14.dp)), brush = SolidColor(Color.White), textColor = Color(0xFF1F1F1F), busy = busy, onClick = onClick)

/** "ya" wali patti */
@Composable
fun OrLine() = Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    HorizontalDivider(Modifier.weight(1f), color = C.Text3.copy(alpha = .4f))
    Text("ya", color = C.Text3, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, fontSize = 12.sp)
    HorizontalDivider(Modifier.weight(1f), color = C.Text3.copy(alpha = .4f))
}

