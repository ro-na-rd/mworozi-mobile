package rw.mworozi.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import rw.mworozi.mobile.data.AuthRepository
import rw.mworozi.mobile.di.AppContainer
import rw.mworozi.mobile.i18n.t

/** The rules the server checks, so a weak password is refused before it is sent. */
object PasswordRules {
    const val MIN_LENGTH = 12

    /** The problem with a new password, or null when it is acceptable. */
    fun problem(password: String, current: String, confirm: String): String? = when {
        password.length < MIN_LENGTH -> "Use at least $MIN_LENGTH characters."
        !password.any { it.isLetter() } || !password.any { it.isDigit() } -> "Use letters and a number."
        password == current -> "Choose a password that is different from the current one."
        password != confirm -> "The two passwords do not match."
        else -> null
    }
}

data class ChangePasswordState(
    val current: String = "",
    val new: String = "",
    val confirm: String = "",
    val busy: Boolean = false,
    val message: String? = null,
    val done: Boolean = false,
)

class ChangePasswordViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(ChangePasswordState())
    val state: StateFlow<ChangePasswordState> = _state.asStateFlow()

    fun onCurrent(v: String) = _state.update { it.copy(current = v) }
    fun onNew(v: String) = _state.update { it.copy(new = v) }
    fun onConfirm(v: String) = _state.update { it.copy(confirm = v) }

    fun submit() {
        val s = _state.value
        if (s.busy) return
        PasswordRules.problem(s.new, s.current, s.confirm)?.let { problem ->
            _state.update { it.copy(message = problem) }
            return
        }
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            when (val result = container.auth.changePassword(s.current, s.new)) {
                AuthRepository.ChangePasswordResult.Changed ->
                    _state.update { it.copy(busy = false, done = true, current = "", new = "", confirm = "") }
                is AuthRepository.ChangePasswordResult.Failed ->
                    _state.update { it.copy(busy = false, message = result.message) }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { ChangePasswordViewModel(container) }
        }
    }
}

/**
 * Shown after an administrator's first sign-in: they choose their own password before the review screens open.
 * The web does the same on the account page.
 */
@Composable
fun ChangePasswordScreen(viewModel: ChangePasswordViewModel, onDone: () -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (state.done) {
        LaunchedEffect(Unit) { onDone() }
    }
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(t("Choose your password"), style = MaterialTheme.typography.headlineSmall)
            Text(
                t("Your administrator account was given a one-time password. Choose your own to continue. Use at least 12 characters, with letters and a number."),
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = state.current,
                onValueChange = viewModel::onCurrent,
                label = { Text(t("Current password (the one you were given)")) },
                singleLine = true,
                enabled = !state.busy,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.new,
                onValueChange = viewModel::onNew,
                label = { Text(t("New password")) },
                singleLine = true,
                enabled = !state.busy,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.confirm,
                onValueChange = viewModel::onConfirm,
                label = { Text(t("Repeat the new password")) },
                singleLine = true,
                enabled = !state.busy,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = viewModel::submit, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                if (state.busy) CircularProgressIndicator(modifier = Modifier.padding(2.dp)) else Text(t("Save password"))
            }
            TextButton(onClick = onBack) { Text(t("Back")) }
        }
    }
}
