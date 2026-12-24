package com.codr.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codr.app.data.Backup
import com.codr.app.data.BackupException
import com.codr.app.ui.theme.extra
import java.time.LocalDate

@Composable
fun BackupSection(state: AppState) {
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    var restoring by remember { mutableStateOf<Uri?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        message = runCatching {
            val text = Backup.create(state.progress, state.projects)
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
            "Backup saved."
        }.getOrElse { "Couldn't save the backup: ${it.message}" }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoring = it }

    Text(
        "A backup file holds your progress and 3D projects. API keys aren't included.",
        style = MaterialTheme.typography.bodyMedium,
        color = extra.muted,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = { save.launch("codr-backup-${LocalDate.now()}.json") }) { Text("Save backup") }
        OutlinedButton(onClick = { open.launch(arrayOf("*/*")) }) { Text("Restore") }
    }
    message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

    restoring?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoring = null },
            title = { Text("Restore this backup?") },
            text = { Text("Your progress on this phone is replaced by the one in the file. Projects from the file are added; a project that's already here goes back to the backed-up version.") },
            confirmButton = {
                TextButton(onClick = {
                    restoring = null
                    message = try {
                        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                        val n = Backup.restore(text, state.progress, state.projects)
                        state.forgetOpenProjects()
                        "Restored your progress and $n project${if (n == 1) "" else "s"}."
                    } catch (e: BackupException) {
                        e.message
                    } catch (e: java.io.IOException) {
                        "Couldn't read that file: ${e.message}"
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { restoring = null }) { Text("Cancel") } },
        )
    }
}
