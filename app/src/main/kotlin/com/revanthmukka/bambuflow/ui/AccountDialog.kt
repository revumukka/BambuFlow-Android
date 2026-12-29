package com.revanthmukka.bambuflow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** Bambu Lab account: sign in with password or an emailed code (works for Google/Apple sign-ups), or sign out. */
@Composable
fun AccountDialog(state: AppState, vm: AppViewModel) {
    val busy = state.busy != null
    val step = state.codeStep
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") } // never in saved state
    var code by rememberSaveable { mutableStateOf("") }
    var region by rememberSaveable { mutableStateOf("global") }
    val close = { vm.showAccount(false) }

    when {
        state.account != null -> AlertDialog(
            onDismissRequest = close,
            title = { Text("Bambu Lab account") },
            text = {
                Text("Signed in as ${state.account}. Printer status, AMS, print history and MakerWorld come straight from your account; the Mac is only needed to open, slice and print models.")
            },
            confirmButton = { TextButton(onClick = close) { Text("Done") } },
            dismissButton = { TextButton(onClick = vm::signOut) { Text("Sign out", color = MaterialTheme.colorScheme.error) } },
        )

        step != null -> AlertDialog(
            onDismissRequest = close,
            title = { Text(if (step.tfaKey != null) "Two-step verification" else "Check your email") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(step.message, style = MaterialTheme.typography.bodyMedium)
                    Status(state)
                    OutlinedTextField(
                        code, { code = it.filter(Char::isDigit).take(6) },
                        label = { Text("6-digit code") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.SmsOtpCode },
                    )
                }
            },
            confirmButton = { TextButton(onClick = { vm.verifyCode(code) }, enabled = code.length == 6 && !busy) { Text("Verify") } },
            dismissButton = { TextButton(onClick = { code = ""; vm.cancelCode() }) { Text("Back") } },
        )

        else -> AlertDialog(
            onDismissRequest = close,
            title = { Text("Sign in to Bambu Lab") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("See your printer, AMS and prints anywhere, without the Mac. Use the account from Bambu Handy or MakerWorld.",
                        style = MaterialTheme.typography.bodyMedium)
                    Status(state)
                    OutlinedTextField(
                        email, { email = it.trim() }, label = { Text("Email") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.EmailAddress },
                    )
                    OutlinedTextField(
                        password, { password = it }, label = { Text("Password") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Password },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = region == "global", onClick = { region = "global" }, label = { Text("Global") })
                        FilterChip(selected = region == "cn", onClick = { region = "cn" }, label = { Text("China") })
                    }
                    TextButton(onClick = { vm.sendCode(email, region) }, enabled = email.contains('@') && !busy) {
                        Text("Signed up with Google or Apple? Email me a code")
                    }
                    Text("Your password goes only to Bambu Lab. BambuFlow keeps just the sign-in token, encrypted on this phone.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.signIn(email, password, region) }, enabled = email.contains('@') && password.isNotEmpty() && !busy) { Text("Sign in") }
            },
            dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
        )
    }
}

/** Progress and the last error, shown inside the dialog since the screen's snackbar sits behind it. */
@Composable
private fun Status(state: AppState) {
    if (state.busy != null) LinearProgressIndicator(Modifier.fillMaxWidth())
    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
}
