package com.bharti.pro.offline

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.components.press
import com.bharti.pro.ui.screens.FButton
import com.bharti.pro.ui.screens.FField
import com.bharti.pro.ui.theme.C
import com.bharti.pro.web.DriveBackup
import com.bharti.pro.web.DriveBackupService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Offline app: roz ka apne aap backup, phone ke Downloads me (Drive ke liye neeche DriveCard) */
@Composable
fun LocalBackupCard() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); tick++ } }
    val at = remember(tick) { DriveBackup.localAt(ctx) }; val n = remember(tick) { DriveBackup.localN(ctx) }
    val run = remember(tick) { DriveBackupService.running }; val drive = remember(tick) { DriveBackup.enabled(ctx) }
    // v149: backup par password
    val scope = rememberCoroutineScope()
    var lock by remember { mutableStateOf(BackupLock.on) }; var ask by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }
    var p1 by remember { mutableStateOf("") }; var p2 by remember { mutableStateOf("") }; var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tick) { lock = BackupLock.on }
    if (ask) AlertDialog(onDismissRequest = { if (!busy) ask = false }, containerColor = C.Card,
        title = { Text(if (lock) "Backup ka naya password" else "Backup par password") },
        text = { Column {
            FField(p1, { p1 = it }, "Password (kam se kam 8 akshar)", password = true); Spacer(Modifier.height(8.dp)); FField(p2, { p2 = it }, "Wahi password dobara", password = true)
            Text("⚠️ Ye password likh kar sambhal kar rakho. Bhool gaye aur phone bhi kho gaya, to backup koi nahi khol sakta, app wale bhi nahi.", color = C.Amber, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            if (lock) Text("Purani file apne purane password se hi khulegi.", color = C.Text3, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            err?.let { Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
        } },
        confirmButton = { TextButton({
            if (busy) return@TextButton
            err = if (p1.length < 8) "Password kam se kam 8 akshar ka rakho" else if (p1 != p2) "Dono password alag hain" else null
            if (err == null) { busy = true; scope.launch {
                try { withContext(Dispatchers.IO) { BackupLock.set(p1) }; lock = true; ask = false; p1 = ""; p2 = ""
                    android.widget.Toast.makeText(ctx, "Password lag gaya. Naya backup ban raha hai.", android.widget.Toast.LENGTH_LONG).show(); DriveBackup.start(ctx, true); tick++ }
                catch (e: Exception) { err = e.message } finally { busy = false }
            } }
        }) { Text(if (busy) "Lag raha hai..." else "Password lagao", color = C.Ink) } },
        dismissButton = { TextButton({ if (!busy) ask = false }) { Text("Nahi", color = C.Text2) } })
    Glass(Modifier.fillMaxWidth()) {
        Text("📱 Roz ka backup (raat 2 baje)", color = C.Text, style = MaterialTheme.typography.titleSmall)
        Text("Apne aap phone ke Downloads > ${OfflineBackup.FOLDER} me jata hai. App hatane par bhi file rehti hai. Aakhri 7 rakhe jaate hain.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
        Text(if (run) "Backup abhi chal raha hai..." else if (at > 0) "✅ Aakhri backup: " + SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH).format(Date(at)) + " ($n record)" else "Abhi tak koi backup nahi hua",
            color = if (run) C.Blue else if (at > 0) C.Green else C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        if (!drive) Text("⚠️ Phone kho gaya ya kharab hua to ye file bhi jayegi. Neeche Google Drive zaroor jodo.", color = C.Amber, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (lock) "🔒 Backup par password laga hai" else "🔓 Backup par password nahi hai. File jiske haath lage woh sab padh sakta hai.", color = if (lock) C.Green else C.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(if (lock) "Password badlo" else "Password set karo", color = C.Blue, style = MaterialTheme.typography.labelLarge, modifier = Modifier.press { p1 = ""; p2 = ""; err = null; ask = true }.padding(start = 10.dp, top = 6.dp, bottom = 6.dp))
        }
        Spacer(Modifier.height(8.dp))
        FButton("Abhi phone me backup lo", busy = run) { DriveBackup.start(ctx, true); tick++ }
    }
}
