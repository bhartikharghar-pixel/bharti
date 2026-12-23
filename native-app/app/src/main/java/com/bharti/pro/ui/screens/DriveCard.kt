package com.bharti.pro.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bharti.pro.ui.components.CardTitle
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.theme.C
import com.bharti.pro.web.DriveBackup
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Google Drive auto backup (roz raat 2 baje) — purane Bharti Jewellers app jaisa, ab Pro app me */
@Composable
fun DriveCard() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(2000); tick++ } }
    val st = remember(tick) { try { JSONObject(DriveBackup.statusJson(ctx)) } catch (_: Exception) { JSONObject() } }
    val signIn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        try {
            val acc = GoogleSignIn.getSignedInAccountFromIntent(res.data).getResult(ApiException::class.java)
            val mail = acc?.email ?: ""
            if (mail.isBlank()) throw Exception("email nahi mila")
            DriveBackup.setAccount(ctx, mail); DriveBackup.schedule(ctx)
            Toast.makeText(ctx, "Google jud gaya: $mail. Pehla backup abhi ho raha hai.", Toast.LENGTH_LONG).show()
            DriveBackup.start(ctx, true)
        } catch (e: ApiException) {
            val m = if (e.statusCode == 10) "Google login nahi hua (code 10): is naye app ke liye Google Cloud me Android OAuth client banana baaki hai."
                    else "Google login nahi hua (code ${e.statusCode})"
            Toast.makeText(ctx, m, Toast.LENGTH_LONG).show()
        } catch (e: Exception) { Toast.makeText(ctx, "Google login nahi hua: ${e.message}", Toast.LENGTH_LONG).show() }
        tick++
    }
    fun connect() {
        val opts = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).requestEmail().requestScopes(Scope(DriveBackup.SCOPE)).build()
        val client = GoogleSignIn.getClient(ctx, opts)
        client.signOut().addOnCompleteListener { signIn.launch(client.signInIntent) }
    }
    val connected = st.optBoolean("connected"); val enabled = st.optBoolean("enabled"); val running = st.optBoolean("running")
    val lastOk = st.optLong("lastOkAt"); val msg = st.optString("msg")
    val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH)

    Glass(Modifier.fillMaxWidth()) {
        CardTitle("Google Drive backup (raat 2 baje)")
        if (!connected) {
            Text("Roz raat 2 baje poora data Drive ke \"${DriveBackup.FOLDER_NAME}\" folder me jayega. Aakhri 30 backup rakhe jaate hain.", color = C.Text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            FButton("Google se jodo") { connect() }
        } else {
            Text("Juda: ${st.optString("email")}", color = C.Text, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Roz raat 2 baje backup", color = C.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(enabled, { DriveBackup.setEnabled(ctx, it); tick++ }, colors = SwitchDefaults.colors(checkedTrackColor = C.Ink, checkedThumbColor = C.Gold))
            }
            Text(if (running) "Backup abhi chal raha hai..." else if (lastOk > 0) "Aakhri safal backup: " + fmt.format(Date(lastOk)) else "Abhi tak koi backup nahi hua",
                color = if (running) C.Blue else C.Text2, style = MaterialTheme.typography.bodySmall)
            if (msg.isNotBlank()) Text(msg, color = if (st.optBoolean("lastOk")) C.Green else C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FButton(if (running) "Chal raha hai..." else "Abhi backup lo", Modifier.weight(1f), busy = running) { if (!running) { DriveBackup.start(ctx, true); tick++ } }
                Text("Hatao", color = C.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { DriveBackup.disconnect(ctx); tick++ }.padding(10.dp))
            }
        }
    }
}
