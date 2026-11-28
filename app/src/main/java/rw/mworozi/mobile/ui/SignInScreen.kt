package rw.mworozi.mobile.ui

import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import rw.mworozi.mobile.ui.theme.SuccessContainer
import rw.mworozi.mobile.ui.theme.SuccessText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import rw.mworozi.mobile.R
import rw.mworozi.mobile.i18n.Strings
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.ui.theme.Muted

/**
 * Sign-in, as the design's phone screen: the logo and language on top, then one centred card. The card has three
 * parts: signing in (with "Forgot?"), the code for the second step, and the reset (code from the email, then a new
 * password).
 */
@Composable
fun SignInScreen(
    viewModel: SignInViewModel,
    onSignedIn: () -> Unit,
    onBack: () -> Unit,
    onRegister: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(state.signedIn) {
        if (state.signedIn) onSignedIn()
    }

    val language = Strings.language
    val signingIn = state.mode == SignInMode.SIGN_IN && state.token == null
    val codeStep = state.mode == SignInMode.SIGN_IN && state.token != null

    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Image(
                painter = painterResource(R.drawable.mworozi_logo),
                contentDescription = "Republic of Rwanda · Mworozi Farmer Association",
                modifier = Modifier.height(28.dp),
            )
            // The language as the design shows it: a bordered box with the flag, the name and a chevron.
            OutlinedButton(
                onClick = { Strings.select(context, if (language == "en") "rw" else "en") },
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, Color(0xFFE4E4E7)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                LanguageFlag(language)
                Text(
                    if (language == "en") "English" else "Kinyarwanda",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 6.dp, end = 4.dp),
                )
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = Color(0xFF71717A), modifier = Modifier.size(18.dp))
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(
                Modifier.widthIn(max = 360.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // The sign-in page is the first page after the splash, as in the design: no Back on it. The code and
                // reset steps keep their way back to it.
                if (state.mode != SignInMode.SIGN_IN) TextButton(
                    onClick = { viewModel.openSignIn() },
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        t("Back to sign in"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }

                // After a reset: the design's success state, with a button back to the sign-in form.
                if (state.mode == SignInMode.DONE) {
                    Box(
                        Modifier.size(40.dp).background(SuccessContainer, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("✓", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = SuccessText)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(t("Password changed"), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
                        Text(t("Sign in with your new password. Other devices have been signed out."), fontSize = 13.sp, color = Muted)
                    }
                    PrimaryButton(onClick = viewModel::openSignIn) {
                        Text(t("Sign in"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    return@Column
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        when {
                            signingIn -> t("Welcome back")
                            codeStep -> t("Enter your code")
                            state.mode == SignInMode.FORGOT -> t("Reset your password")
                            else -> t("Choose a new password")
                        },
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        when {
                            signingIn -> t("Sign in to mworozi Farmer Associations.")
                            codeStep -> t("Enter the code from your email or authenticator app.")
                            state.mode == SignInMode.FORGOT -> t("Enter the email on your account. We send you a code.")
                            else -> t("Enter the code we emailed and a new password of at least 12 characters.")
                        },
                        fontSize = 13.sp,
                        color = Muted,
                    )
                }

                when {
                    signingIn -> {
                        FormField(
                            label = t("Email"),
                            value = state.identifier,
                            onChange = viewModel::onIdentifier,
                            keyboard = KeyboardType.Email,
                            placeholder = "name@example.com",
                            enabled = !state.busy,
                        )
                        FormField(
                            label = t("Password"),
                            value = state.password,
                            onChange = viewModel::onPassword,
                            password = true,
                            enabled = !state.busy,
                            labelTrailing = {
                                TextButton(onClick = viewModel::openForgot, contentPadding = PaddingValues(0.dp)) {
                                    Text(t("Forgot?"), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            },
                        )
                    }
                    codeStep -> FormField(
                        label = t("Code"),
                        value = state.code,
                        onChange = viewModel::onCode,
                        keyboard = KeyboardType.Number,
                        enabled = !state.busy,
                    )
                    state.mode == SignInMode.FORGOT -> FormField(
                        label = t("Email"),
                        value = state.identifier,
                        onChange = viewModel::onIdentifier,
                        keyboard = KeyboardType.Email,
                        placeholder = "name@example.com",
                        enabled = !state.busy,
                    )
                    else -> {
                        FormField(
                            label = t("Code"),
                            value = state.resetCode,
                            onChange = viewModel::onResetCode,
                            keyboard = KeyboardType.Number,
                            placeholder = "123456",
                            enabled = !state.busy,
                        )
                        FormField(
                            label = t("New password"),
                            value = state.newPassword,
                            onChange = viewModel::onNewPassword,
                            password = true,
                            supporting = t("At least 12 characters, with letters and a number."),
                            enabled = !state.busy,
                        )
                        FormField(
                            label = t("Confirm new password"),
                            value = state.confirmPassword,
                            onChange = viewModel::onConfirmPassword,
                            password = true,
                            enabled = !state.busy,
                        )
                    }
                }

                state.message?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }

                PrimaryButton(onClick = viewModel::submit, enabled = !state.busy) {
                    if (state.busy) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Text(
                            when {
                                signingIn -> t("Sign in")
                                codeStep -> t("Check the code")
                                state.mode == SignInMode.FORGOT -> t("Send code")
                                else -> t("Save new password")
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                if (signingIn) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outline)
                        Text(t("New to mworozi?"), fontSize = 12.sp, color = Muted)
                        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outline)
                    }
                    SecondaryButton(onClick = onRegister, modifier = Modifier.fillMaxWidth()) {
                        Text(t("Register"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onBackground)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Text(t("Saved a registration to finish later?"), fontSize = 12.sp, color = Muted)
                        TextButton(onClick = onRegister) { Text(t("Continue it"), fontSize = 12.sp, fontWeight = FontWeight.Medium) }
                    }
                }
            }
        }
    }
}
