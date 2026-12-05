package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import rw.mworozi.mobile.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import rw.mworozi.mobile.net.ForgotPasswordDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.ResetPasswordDto
import rw.mworozi.mobile.net.SignInDto
import rw.mworozi.mobile.net.TwoStepDto
import rw.mworozi.mobile.net.VerifySignInDto
import rw.mworozi.mobile.platform.decodeImageBitmap
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

private val Ink = Color(0xFF09090B)
private val Muted = Color(0xFF71717A)
private val Line = Color(0xFFE4E4E7)
private val Blue = Color(0xFF0789CF)
private val LinkBlue = Color(0xFF05729F)

private enum class SignInStep { SIGN_IN, CODE, FORGOT, RESET, CHANGED }

/**
 * The sign-in page, as the design (mworozi-mobile-registration, Login) and the Android app show it: the logo and the
 * language at the top, "Welcome back", email and password with Forgot?, Sign in, then Register for new farmers.
 * The second step (a code) and the password reset (code from the email, then a new password) are on the same page.
 */
@OptIn(ExperimentalEncodingApi::class)
@Composable
internal fun SharedSignInPage(
    api: MworoziHttpApi,
    json: Json,
    onSignedIn: () -> Unit,
    onRegister: () -> Unit,
    onContinueDraft: () -> Unit,
    /** Why the person is back on this page (for example the session ended), shown under the title. */
    message: String? = null,
) {
    val scope = rememberCoroutineScope()
    val logo = remember { decodeImageBitmap(Base64.decode(MWOROZI_LOGO_PNG_BASE64)) }
    var step by remember { mutableStateOf(SignInStep.SIGN_IN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var twoStep by remember { mutableStateOf<TwoStepDto?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun run(action: suspend () -> Unit) {
        scope.launch {
            busy = true
            error = null
            try {
                action()
            } catch (e: ResponseException) {
                error = when (e.response.status.value) {
                    401 -> "The email or password is not right."
                    429 -> "Too many tries. Wait a minute, then try again."
                    503 -> "Codes cannot be sent right now. Try again later."
                    else -> "That did not work. Check the details and try again."
                }
            } catch (e: IOException) {
                error = "No connection to mworozi.rw. Connect to the internet to sign in."
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Anything else is shown as it is, so it can be reported instead of failing silently.
                error = "Sign-in did not work: " + (e.message ?: e::class.simpleName ?: "unknown error")
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Image(bitmap = logo, contentDescription = "Republic of Rwanda · Mworozi Farmer Association", modifier = Modifier.height(28.dp))
            // The language, as the design: the flag, the name and a menu. Every shared screen follows the choice.
            LanguageMenu(rw.mworozi.mobile.i18n.Lang.code) { rw.mworozi.mobile.i18n.Lang.select(it) }
        }

        Column(
            Modifier.weight(1f).fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(Modifier.widthIn(max = 360.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                if (step != SignInStep.SIGN_IN) {
                    TextButton(
                        onClick = { step = SignInStep.SIGN_IN; error = null; twoStep = null; code = "" },
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) { Text("← Back to sign in", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Blue) }
                }

                val (title, subtitle) = when (step) {
                    SignInStep.SIGN_IN -> "Welcome back" to "Sign in to mworozi Farmer Associations."
                    SignInStep.CODE -> "Enter the code" to "We sent a code by ${twoStep?.method?.lowercase() ?: "email"}. Enter it to finish signing in."
                    SignInStep.FORGOT -> "Reset your password" to "Enter your email. We send you a code to choose a new password."
                    SignInStep.RESET -> "Choose a new password" to "Enter the code from the email and your new password."
                    SignInStep.CHANGED -> "Password changed" to "Sign in with your new password."
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(subtitle, fontSize = 15.sp, color = Muted)
                }
                notice?.let { Text(it, fontSize = 14.sp, color = Color(0xFF15803D)) }
                if (step == SignInStep.SIGN_IN && notice == null) {
                    message?.let { Text(it, fontSize = 14.sp, color = Color(0xFFB45309)) }
                }

                when (step) {
                    SignInStep.SIGN_IN -> {
                        LabelledField("Email", email, { email = it }, "name@example.com", KeyboardType.Email)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Password", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ink)
                                Text(
                                    "Forgot?",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Blue,
                                    modifier = Modifier.padding(4.dp).clickableNoRipple { step = SignInStep.FORGOT; error = null; notice = null },
                                )
                            }
                            PasswordTextField(value = password, onValueChange = { password = it }, label = null)
                        }
                        PrimaryAction("Sign in", busy, enabled = email.isNotBlank() && password.isNotBlank()) {
                            run {
                                val result = api.signIn(SignInDto(email.trim(), password))
                                if (result.statusCode == 202) {
                                    twoStep = json.decodeFromString(TwoStepDto.serializer(), result.body)
                                    step = SignInStep.CODE
                                } else {
                                    password = ""
                                    onSignedIn()
                                }
                            }
                        }
                        error?.let { Text(it, fontSize = 14.sp, color = MaterialTheme.colorScheme.error) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider(Modifier.weight(1f), color = Line)
                            Text("New to mworozi?", fontSize = 14.sp, color = Muted)
                            HorizontalDivider(Modifier.weight(1f), color = Line)
                        }
                        OutlinedButton(
                            onClick = onRegister,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Line),
                        ) { Text("Register", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Ink) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Text("Saved a registration to finish later? ", fontSize = 13.sp, color = Muted)
                            Text("Continue it", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = LinkBlue, modifier = Modifier.clickableNoRipple(onContinueDraft))
                        }
                        Text("Server: ${api.serverName}", fontSize = 12.sp, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                    SignInStep.CODE -> {
                        LabelledField("Code", code, { code = it }, "123456", KeyboardType.Number)
                        PrimaryAction("Verify code", busy, enabled = code.isNotBlank()) {
                            run {
                                val pending = twoStep ?: return@run
                                api.verifySignIn(VerifySignInDto(pending.token, code.trim()))
                                twoStep = null
                                code = ""
                                password = ""
                                onSignedIn()
                            }
                        }
                        error?.let { Text(it, fontSize = 14.sp, color = MaterialTheme.colorScheme.error) }
                    }
                    SignInStep.FORGOT -> {
                        LabelledField("Email", email, { email = it }, "name@example.com", KeyboardType.Email)
                        PrimaryAction("Send the code", busy, enabled = email.isNotBlank()) {
                            run {
                                api.forgotPassword(ForgotPasswordDto(email.trim()))
                                step = SignInStep.RESET
                            }
                        }
                        error?.let { Text(it, fontSize = 14.sp, color = MaterialTheme.colorScheme.error) }
                    }
                    SignInStep.RESET -> {
                        LabelledField("Code from the email", code, { code = it }, "123456", KeyboardType.Number)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("New password (12+ characters, letters and a number)", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ink)
                            PasswordTextField(value = newPassword, onValueChange = { newPassword = it }, label = null)
                        }
                        PrimaryAction("Change password", busy, enabled = code.isNotBlank() && newPassword.length >= 12) {
                            run {
                                api.resetPassword(ResetPasswordDto(email.trim(), code.trim(), newPassword))
                                code = ""
                                newPassword = ""
                                password = ""
                                step = SignInStep.CHANGED
                            }
                        }
                        error?.let { Text(it, fontSize = 14.sp, color = MaterialTheme.colorScheme.error) }
                    }
                    SignInStep.CHANGED -> {
                        PrimaryAction("Sign in", busy = false, enabled = true) { step = SignInStep.SIGN_IN }
                    }
                }
                Spacer(Modifier.size(8.dp))
            }
        }
    }
}

@Composable
private fun LabelledField(label: String, value: String, onChange: (String) -> Unit, placeholder: String, keyboard: KeyboardType) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ink)
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            placeholder = { Text(placeholder, color = Color(0xFFA1A1AA)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Line, focusedBorderColor = Blue),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PrimaryAction(text: String, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Blue, contentColor = Color.White),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        else Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.then(Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onClick))
