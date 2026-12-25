package com.focusforge.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import java.time.LocalDate

@Composable
internal fun ArchiveControls(vm: SettingsViewModel) {
    var document by remember { mutableStateOf<Uri?>(null) }
    var restoring by remember { mutableStateOf(false) }
    val busy by vm.transferring.collectAsState()
    val create = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) {
        restoring = false
        document = it
    }
    val open = rememberLauncherForActivityResult(OpenDocument()) {
        restoring = true
        document = it
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Personal backup", style = MaterialTheme.typography.headlineSmall)
        Text("Keep your XP, sessions, journal, daily reviews, rules, routines and settings in an encrypted file. Android permissions and active timers stay on this phone.")
        if (busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Working on this device…")
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button({ create.launch("FocusForge-${LocalDate.now()}.ffvault") }) { Text("Back up") }
                OutlinedButton({ open.launch(arrayOf("*/*")) }) { Text("Restore") }
            }
        }
        Text("To restore on a new phone, choose Just the timer during setup and come here before starting a session.", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
    }
    document?.let { uri ->
        var password by remember(uri) { mutableStateOf("") }
        var repeat by remember(uri) { mutableStateOf("") }
        var visible by remember(uri) { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { document = null },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text(if (restoring) "Restore personal data" else "Protect this backup") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (restoring) "Only restore your own file on an empty installation. It will replace initial preferences. Installations with history are protected."
                    else "Use at least 12 characters. Save the passphrase separately. FocusForge cannot recover it.")
                OutlinedTextField(password, { password = it }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    label = { Text("Passphrase") })
                if (!restoring) OutlinedTextField(repeat, { repeat = it }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    label = { Text("Confirm passphrase") })
                TextButton({ visible = !visible }) { Text(if (visible) "Hide" else "Show passphrase") }
            } },
            confirmButton = { Button({
                vm.transfer(uri, password.toCharArray(), restoring)
                password = ""
                repeat = ""
                document = null
            }, enabled = !busy && password.length >= 12 && (restoring || password == repeat)) {
                Text(if (restoring) "Restore" else "Encrypt")
            } },
            dismissButton = { TextButton({ document = null }) { Text("Cancel") } })
    }
}
