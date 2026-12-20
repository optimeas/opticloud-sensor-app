package com.optimeas.opticloudsensor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.optimeas.opticloudsensor.core.api.AccountDeletion
import com.optimeas.opticloudsensor.core.api.OptiCloudException
import com.optimeas.opticloudsensor.core.api.ServerAddress
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Deletes the user's account after they confirmed it with the password (see `docs/spec/onboarding.md`, Deleting the
 * account). For an account an administrator set up, it says who can delete it.
 */
@Composable
fun DeleteAccountDialog(address: ServerAddress, actions: SettingsActions, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var deletion by remember { mutableStateOf<AccountDeletion?>(null) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<Int?>(null) }
    // The password is not saved across process death.
    var password by remember { mutableStateOf("") }

    suspend fun run(block: suspend () -> Unit) {
        busy = true
        error = null
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = messageFor(e)
        } finally {
            busy = false
        }
    }
    LaunchedEffect(Unit) { run { deletion = actions.accountDeletion() } }

    val offered = deletion == AccountDeletion.TENANT || deletion == AccountDeletion.USER
    val canDelete = !busy && password.isNotEmpty()
    AlertDialog(
        onDismissRequest = { if (!busy || !offered) close() },
        title = { Text(stringResource(R.string.delete_account_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                when (deletion) {
                    AccountDeletion.TENANT -> Text(stringResource(R.string.delete_account_tenant))
                    AccountDeletion.USER -> Text(stringResource(R.string.delete_account_user))
                    AccountDeletion.NOT_OFFERED -> Text(stringResource(R.string.delete_account_not_offered))
                    null -> Unit
                }
                if (offered) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.sign_in_password)) },
                        singleLine = true,
                        enabled = !busy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = { uriHandler.openUri(address.url("/legal/account-deletion")) }) {
                        Text(stringResource(R.string.delete_account_more))
                    }
                }
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (offered) {
                TextButton(onClick = { scope.launch { run { actions.deleteAccount(password) } } }, enabled = canDelete) {
                    Text(
                        stringResource(R.string.delete_account_button),
                        color = if (canDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = close, enabled = !busy || !offered) { Text(stringResource(if (offered) R.string.cancel else R.string.ok)) }
        },
    )
}

private fun messageFor(e: Exception): Int = when (e) {
    is OptiCloudException.WrongPassword -> R.string.error_wrong_password
    is OptiCloudException.NotSignedIn -> R.string.error_session_expired
    is OptiCloudException.Api -> if (e.status == 401) R.string.error_session_expired else R.string.error_server
    is IOException -> R.string.error_network
    else -> R.string.error_unexpected
}
