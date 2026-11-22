package rw.mworozi.mobile.ui
import rw.mworozi.mobile.i18n.t

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import rw.mworozi.mobile.data.AuthRepository.SignInResult
import rw.mworozi.mobile.di.AppContainer

data class SignInUiState(
    val identifier: String = "",
    val password: String = "",
    /** The code from the email or the authenticator app, once the second step is asked for. */
    val code: String = "",
    /** Set after a 202: the second step is pending. */
    val token: String? = null,
    val method: String = "",
    val busy: Boolean = false,
    val message: String? = null,
    val signedIn: Boolean = false,
)

class SignInViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(SignInUiState())
    val state: StateFlow<SignInUiState> = _state.asStateFlow()

    /** Called once the screen has acted on a successful sign-in, so a later visit does not act on it again. */
    fun consumeSignedIn() = _state.update { it.copy(signedIn = false) }

    fun onIdentifier(value: String) = _state.update { it.copy(identifier = value) }
    fun onPassword(value: String) = _state.update { it.copy(password = value) }
    fun onCode(value: String) = _state.update { it.copy(code = value.filter { c -> c.isLetterOrDigit() || c == '-' || c == ' ' }) }

    fun submit() {
        val current = _state.value
        if (current.busy) return
        if (current.token == null) signIn(current.identifier, current.password) else verify(current.token, current.code)
    }

    private fun signIn(identifier: String, password: String) {
        if (identifier.isBlank() || password.isEmpty()) {
            _state.update { it.copy(message = t("Enter your email and password.")) }
            return
        }
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            when (val result = container.auth.signIn(identifier, password)) {
                SignInResult.SignedIn -> finish()
                is SignInResult.NeedsCode -> _state.update {
                    it.copy(
                        busy = false,
                        token = result.token,
                        method = result.method,
                        code = "",
                        message = if (result.method == "AUTHENTICATOR") {
                            t("Enter the 6-digit code from your authenticator app.")
                        } else {
                            t("We emailed you a 6-digit code. Enter it below.")
                        },
                    )
                }
                is SignInResult.Failed -> _state.update { it.copy(busy = false, message = result.message) }
            }
        }
    }

    private fun verify(token: String, code: String) {
        if (code.isBlank()) {
            _state.update { it.copy(message = t("Enter the code.")) }
            return
        }
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            when (val result = container.auth.verify(token, code)) {
                SignInResult.SignedIn -> finish()
                is SignInResult.Failed -> _state.update { it.copy(busy = false, message = result.message) }
                is SignInResult.NeedsCode -> _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun finish() {
        // Records kept while signed out are sent now, not at the next connection.
        container.farms.requestSync()
        _state.update { it.copy(busy = false, signedIn = true, password = "") }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { SignInViewModel(container) }
        }
    }
}
