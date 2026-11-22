package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import rw.mworozi.mobile.i18n.t

/**
 * Email and password on the first page, so an administrator, an association or a farmer signs in without
 * leaving home. Uses the same sign-in as the sign-in screen, including the second step when it is turned on.
 */
@Composable
fun HomeSignInCard(viewModel: SignInViewModel, onSignedIn: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.signedIn) {
        if (state.signedIn) {
            viewModel.consumeSignedIn()
            onSignedIn()
        }
    }

    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("Sign in"), style = MaterialTheme.typography.titleMedium)
            Text(
                t("Administrators, associations and farmers sign in here. Once signed in, the app works without a connection."),
                style = MaterialTheme.typography.bodySmall,
            )
            if (state.token == null) {
                OutlinedTextField(
                    value = state.identifier,
                    onValueChange = viewModel::onIdentifier,
                    label = { Text(t("Email")) },
                    singleLine = true,
                    enabled = !state.busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                PasswordTextField(
                    value = state.password,
                    onValueChange = viewModel::onPassword,
                    label = t("Password"),
                    enabled = !state.busy,
                )
            } else {
                OutlinedTextField(
                    value = state.code,
                    onValueChange = viewModel::onCode,
                    label = { Text(t("Code")) },
                    singleLine = true,
                    enabled = !state.busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            Button(onClick = viewModel::submit, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.token == null) t("Sign in") else t("Check the code"))
            }
        }
    }
}
