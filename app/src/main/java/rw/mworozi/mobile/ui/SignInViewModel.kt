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
import rw.mworozi.mobile.data.AuthRepository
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
    /** Which part of the screen shows: signing in, asking for a reset code, or choosing a new password. */
    val mode: SignInMode = SignInMode.SIGN_IN,
    val resetCode: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
)

enum class SignInMode { SIGN_IN, FORGOT, RESET, DONE }

class SignInViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(SignInUiState())
    val state: StateFlow<SignInUiState> = _state.asStateFlow()

    fun onIdentifier(value: String) = _state.update { it.copy(identifier = value) }
    fun onPassword(value: String) = _state.update { it.copy(password = value) }
    fun onCode(value: String) = _state.update { it.copy(code = value.filter { c -> c.isLetterOrDigit() || c == '-' || c == ' ' }) }

    fun onResetCode(value: String) = _state.update { it.copy(resetCode = value.filter { c -> c.isDigit() }.take(6)) }
    fun onNewPassword(value: String) = _state.update { it.copy(newPassword = value) }
    fun onConfirmPassword(value: String) = _state.update { it.copy(confirmPassword = value) }

    fun openForgot() = _state.update { it.copy(mode = SignInMode.FORGOT, message = null) }

    /** Back to signing in from the reset screens. The email typed so far is kept. */
    fun openSignIn() = _state.update { it.copy(mode = SignInMode.SIGN_IN, message = null, password = "", newPassword = "", confirmPassword = "", resetCode = "") }

    fun submit() {
        val current = _state.value
        if (current.busy) return
        when {
            current.mode == SignInMode.FORGOT -> sendResetCode(current.identifier)
            current.mode == SignInMode.RESET -> resetPassword(current)
            current.token == null -> signIn(current.identifier, current.password)
            else -> verify(current.token, current.code)
        }
    }

    private fun sendResetCode(identifier: String) {
        if (identifier.isBlank()) {
            _state.update { it.copy(message = t("Enter the email on your account.")) }
            return
        }
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            when (val result = container.auth.requestPasswordReset(identifier)) {
                AuthRepository.ResetResult.Done -> _state.update {
                    it.copy(
                        busy = false,
                        mode = SignInMode.RESET,
                        resetCode = "",
                        message = t("If an account uses this email, a 6-digit code has been sent to it."),
                    )
                }
                is AuthRepository.ResetResult.Failed -> _state.update { it.copy(busy = false, message = result.message) }
            }
        }
    }

    private fun resetPassword(current: SignInUiState) {
        when {
            current.resetCode.length != 6 -> {
                _state.update { it.copy(message = t("Enter the 6-digit code from the email.")) }
                return
            }
            current.newPassword.length < 12 -> {
                _state.update { it.copy(message = t("The new password needs at least 12 characters.")) }
                return
            }
            current.newPassword != current.confirmPassword -> {
                _state.update { it.copy(message = t("The two passwords are not the same.")) }
                return
            }
        }
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            when (val result = container.auth.resetPassword(current.identifier, current.resetCode, current.newPassword)) {
                AuthRepository.ResetResult.Done -> _state.update {
                    it.copy(
                        busy = false,
                        mode = SignInMode.DONE,
                        password = "",
                        newPassword = "",
                        confirmPassword = "",
                        resetCode = "",
                        message = null,
                    )
                }
                is AuthRepository.ResetResult.Failed -> _state.update { it.copy(busy = false, message = result.message) }
            }
        }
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
