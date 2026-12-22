package com.optimeas.opticloudsensor.signin

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.optimeas.opticloudsensor.R
import com.optimeas.opticloudsensor.core.api.Binding
import com.optimeas.opticloudsensor.core.api.FreeAccountTerms
import com.optimeas.opticloudsensor.core.api.NewAccount
import com.optimeas.opticloudsensor.core.api.ServerAddress
import kotlinx.coroutines.delay

/** The flow of sign-in and device selection. [phoneName] is proposed as the name of a new device. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignInFlow(state: SignInState, phoneName: String, model: SignInViewModel) {
    val step = state.step
    BackHandler(enabled = !state.busy) { model.back() }
    val title = when (step) {
        Step.Credentials -> R.string.sign_in_title
        Step.Register -> R.string.trial_title
        is Step.Activation -> R.string.activation_title
        is Step.Tenants -> R.string.tenant_title
        is Step.Code -> R.string.code_title
        is Step.Projects -> R.string.project_title
        is Step.Devices -> R.string.devices_title
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(title)) },
                navigationIcon = {
                    IconButton(onClick = model::back, enabled = !state.busy) {
                        Icon(BackArrow, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.padding(top = 4.dp))
            state.message?.let { Message(it) }
            when (step) {
                Step.Credentials -> CredentialsStep(state.form, state.busy, model)
                Step.Register -> RegisterStep(state.form, state.terms, state.busy, model)
                is Step.Activation -> ActivationStep(step, state.busy, model)
                is Step.Tenants -> TenantStep(step, state.busy, model)
                is Step.Code -> CodeStep(step, state.busy, model)
                is Step.Projects -> ProjectStep(step, state.busy, model)
                is Step.Devices -> DeviceStep(step, phoneName, state.busy, model)
            }
        }
    }
    if (state.deviceWithoutDashboard != null) {
        AlertDialog(
            onDismissRequest = model::continueWithoutDashboard,
            title = { Text(stringResource(R.string.dashboard_missing_title)) },
            text = { Text(stringResource(R.string.dashboard_missing_text)) },
            confirmButton = { TextButton(onClick = model::continueWithoutDashboard) { Text(stringResource(R.string.ok)) } },
        )
    }
    state.takeOverCandidate?.let { row ->
        AlertDialog(
            onDismissRequest = model::cancelTakeOver,
            title = { Text(stringResource(R.string.take_over_title)) },
            text = { Text(stringResource(R.string.take_over_text, row.device.name)) },
            confirmButton = {
                TextButton(onClick = { model.choose(row, takeOver = true) }) {
                    Text(stringResource(R.string.take_over_button), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = model::cancelTakeOver) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Message(message: UserMessage) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(message.text), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        message.detail?.let {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CredentialsStep(form: AccountForm, busy: Boolean, model: SignInViewModel) {
    var address by rememberSaveable { mutableStateOf(form.address) }
    var email by rememberSaveable { mutableStateOf(form.email) }
    // The password is not saved across process death.
    var password by androidx.compose.runtime.remember { mutableStateOf("") }
    val language = LocalConfiguration.current.locales[0].language
    val canSubmit = !busy && address.isNotBlank() && email.isNotBlank() && password.isNotEmpty()
    val submit = { if (canSubmit) model.signIn(address, email, password) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(stringResource(R.string.sign_in_address)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text(stringResource(R.string.sign_in_email)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(stringResource(R.string.sign_in_password)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { submit() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = submit, enabled = canSubmit, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sign_in_button))
        }
        if (ServerAddress.parse(address)?.let(Trial::isOffered) == true) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            OutlinedButton(onClick = { model.tryOptiCloud(address, email, language) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.trial_title))
            }
            Hint(R.string.trial_hint)
        }
    }
}

@Composable
private fun Hint(@StringRes text: Int) =
    Text(stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)

/** "Try optiCLOUD": creates an account with a tenant of its own (see `docs/spec/onboarding.md`, Creating an account). */
@Composable
private fun RegisterStep(form: AccountForm, terms: FreeAccountTerms?, busy: Boolean, model: SignInViewModel) {
    val uriHandler = LocalUriHandler.current
    val language = LocalConfiguration.current.locales[0].language
    var email by rememberSaveable { mutableStateOf(form.email) }
    var firstName by rememberSaveable { mutableStateOf(form.firstName) }
    var lastName by rememberSaveable { mutableStateOf(form.lastName) }
    // Another version of the terms needs to be accepted again.
    var accepted by rememberSaveable(terms?.version) { mutableStateOf(false) }
    var showTerms by rememberSaveable { mutableStateOf(false) }
    val canSubmit = !busy && terms != null && accepted && NewAccount.of(email, firstName, lastName) != null
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text(stringResource(R.string.sign_in_email)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = firstName,
            onValueChange = { firstName = it },
            label = { Text(stringResource(R.string.trial_first_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = lastName,
            onValueChange = { lastName = it },
            label = { Text(stringResource(R.string.trial_last_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        Hint(R.string.trial_explanation)
        Row(
            Modifier.fillMaxWidth().toggleable(value = accepted, enabled = terms != null, role = Role.Checkbox, onValueChange = { accepted = it }).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Checkbox(checked = accepted, onCheckedChange = null, enabled = terms != null)
            Text(stringResource(R.string.trial_accept))
        }
        TextButton(onClick = { showTerms = true }, enabled = terms != null) { Text(stringResource(R.string.trial_terms)) }
        TextButton(onClick = { uriHandler.openUri(privacyPolicyUrl(language)) }) { Text(stringResource(R.string.trial_privacy_policy)) }
        Button(
            onClick = { model.register(form.copy(email = email, firstName = firstName, lastName = lastName)) },
            enabled = canSubmit,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.trial_create))
        }
        // A user who registered before and did not get the e-mail asks for it again instead of registering twice.
        TextButton(
            onClick = { model.resendFromForm(form.copy(email = email, firstName = firstName, lastName = lastName)) },
            enabled = !busy && email.isNotBlank(),
        ) {
            Text(stringResource(R.string.trial_resend))
        }
    }
    if (showTerms && terms != null) {
        AlertDialog(
            onDismissRequest = { showTerms = false },
            title = { Text(stringResource(R.string.trial_terms)) },
            text = { Text(AnnotatedString.fromHtml(terms.html), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { showTerms = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

/** The privacy policy of optiMEAS, in German or in English. */
private fun privacyPolicyUrl(language: String) =
    if (language == "de") "https://www.optimeas.ch/datenschutz/" else "https://www.optimeas.ch/en/datenschutz/"

/** After creating an account: the user activates it from the e-mail and comes back to sign in. */
@Composable
private fun ActivationStep(step: Step.Activation, busy: Boolean, model: SignInViewModel) {
    // The seconds until the e-mail can be asked for again, counted down on the screen.
    var secondsLeft by remember(step.resendAt) { mutableLongStateOf(secondsUntil(step.resendAt)) }
    LaunchedEffect(step.resendAt) {
        while (secondsLeft > 0) {
            delay(1_000)
            secondsLeft = secondsUntil(step.resendAt)
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.activation_heading), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.activation_text, step.email))
        Button(onClick = model::signInAfterRegistration, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sign_in_button))
        }
        Hint(R.string.activation_no_email)
        if (step.resent) Text(stringResource(R.string.activation_resent, step.email))
        if (step.resendOffered) {
            OutlinedButton(onClick = model::resendActivation, enabled = !busy && secondsLeft <= 0, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (secondsLeft > 0) stringResource(R.string.activation_resend_wait, secondsLeft.toInt())
                    else stringResource(R.string.activation_resend),
                )
            }
        }
        TextButton(onClick = model::back) { Text(stringResource(R.string.activation_wrong_address)) }
    }
}

/** Whole seconds from now until [time], a time of [SystemClock.elapsedRealtime]; 0 when it has passed. */
private fun secondsUntil(time: Long): Long = ((time - SystemClock.elapsedRealtime() + 999) / 1_000).coerceAtLeast(0)

@Composable
private fun TenantStep(step: Step.Tenants, busy: Boolean, model: SignInViewModel) {
    LazyColumn {
        items(step.roles, key = { it.authorityId }) { role ->
            ListItem(
                headlineContent = { Text(role.tenant?.name.orEmpty()) },
                supportingContent = role.authority?.let { { Text(it) } },
                modifier = Modifier.clickable(enabled = !busy) { model.chooseTenant(role) },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun CodeStep(step: Step.Code, busy: Boolean, model: SignInViewModel) {
    var code by rememberSaveable { mutableStateOf("") }
    val submit = { if (!busy && code.isNotBlank()) model.submitCode(code) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.code_sent, step.email))
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text(stringResource(R.string.code_field)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = submit, enabled = !busy && code.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.code_confirm))
        }
        TextButton(onClick = model::resendCode, enabled = !busy) { Text(stringResource(R.string.code_resend)) }
    }
}

@Composable
private fun ProjectStep(step: Step.Projects, busy: Boolean, model: SignInViewModel) {
    LazyColumn {
        items(step.projects, key = { it.first.id }) { (project, depth) ->
            ListItem(
                headlineContent = { Text(project.name) },
                supportingContent = if (project.id == step.current) {
                    { Text(stringResource(R.string.project_current)) }
                } else {
                    null
                },
                modifier = Modifier
                    .clickable(enabled = !busy) { model.chooseProject(project) }
                    .padding(start = (depth * 24).dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceStep(step: Step.Devices, phoneName: String, busy: Boolean, model: SignInViewModel) {
    var search by rememberSaveable { mutableStateOf(step.search) }
    var withDashboard by rememberSaveable { mutableStateOf(true) }
    var name by rememberSaveable { mutableStateOf(phoneName) }
    PullToRefreshBox(isRefreshing = busy, onRefresh = model::refreshDevices) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text(stringResource(R.string.devices_search)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { model.search(search) }),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
            if (step.rows.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.devices_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            items(step.rows, key = { it.device.id }) { row ->
                val other = row.binding == Binding.OTHER_PHONE
                ListItem(
                    headlineContent = {
                        Text(row.device.name, color = if (other) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified)
                    },
                    supportingContent = {
                        Text(
                            stringResource(
                                when (row.binding) {
                                    Binding.THIS_PHONE -> R.string.binding_this_phone
                                    Binding.OTHER_PHONE -> R.string.binding_other_phone
                                    Binding.NONE -> R.string.binding_none
                                },
                            ),
                        )
                    },
                    modifier = Modifier.clickable(enabled = !busy) { model.choose(row) },
                )
                HorizontalDivider()
            }
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.devices_new), style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(stringResource(R.string.devices_new_name)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { model.createDevice(name, withDashboard) }, enabled = !busy && name.isNotBlank()) {
                            Text(stringResource(R.string.devices_create))
                        }
                    }
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.devices_create_dashboard)) },
                        supportingContent = { Text(stringResource(R.string.devices_create_dashboard_detail)) },
                        trailingContent = { Switch(checked = withDashboard, onCheckedChange = null) },
                        modifier = Modifier.toggleable(value = withDashboard, role = Role.Switch, onValueChange = { withDashboard = it }),
                    )
                }
            }
        }
    }
}

/** An arrow pointing left, for the back button. */
internal val BackArrow: ImageVector = ImageVector.Builder("BackArrow", 24.dp, 24.dp, 24f, 24f).path(
    fill = SolidColor(Color.Black),
) {
    moveTo(20f, 11f)
    horizontalLineTo(7.8f)
    lineTo(13.4f, 5.4f)
    lineTo(12f, 4f)
    lineTo(4f, 12f)
    lineTo(12f, 20f)
    lineTo(13.4f, 18.6f)
    lineTo(7.8f, 13f)
    horizontalLineTo(20f)
    close()
}.build()
