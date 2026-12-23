package com.bharti.pro.offline

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bharti.pro.ui.components.Glass
import com.bharti.pro.ui.screens.FButton
import com.bharti.pro.ui.theme.C
import com.bharti.pro.web.DriveBackup
import com.bharti.pro.web.DriveBackupService
import kotlinx.coroutines.delay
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
    Glass(Modifier.fillMaxWidth()) {
        Text("📱 Roz ka backup (raat 2 baje)", color = C.Text, style = MaterialTheme.typography.titleSmall)
        Text("Apne aap phone ke Downloads > ${OfflineBackup.FOLDER} me jata hai. App hatane par bhi file rehti hai. Aakhri 7 rakhe jaate hain.", color = C.Text3, style = MaterialTheme.typography.bodySmall)
        Text(if (run) "Backup abhi chal raha hai..." else if (at > 0) "✅ Aakhri backup: " + SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH).format(Date(at)) + " ($n record)" else "Abhi tak koi backup nahi hua",
            color = if (run) C.Blue else if (at > 0) C.Green else C.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        if (!drive) Text("⚠️ Phone kho gaya ya kharab hua to ye file bhi jayegi. Neeche Google Drive zaroor jodo.", color = C.Amber, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(8.dp))
        FButton("Abhi phone me backup lo", busy = run) { DriveBackup.start(ctx, true); tick++ }
    }
}
