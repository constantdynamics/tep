package nl.constantdynamics.tep.zak.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.ui.TepFonts

/** Asks the phone's owner to show it is them (fingerprint, face or screen lock) before something that matters. */
fun interface UserCheck {
    fun ask(title: String, subtitle: String, onOk: () -> Unit)
}

/**
 * The phone's own lock screen check: Android's biometric prompt with the PIN, pattern or password as fallback
 * (Android 10+), or the confirm-credential screen (Android 8–9). A phone without a screen lock gets a plain question.
 */
@Composable
fun rememberUserCheck(): UserCheck {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var noLock by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val keyguard = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val ok = pending
        pending = null
        if (res.resultCode == Activity.RESULT_OK) ok?.invoke()
    }
    val check = remember(ctx, keyguard) {
        UserCheck { title, subtitle, onOk ->
            val km = ctx.getSystemService(KeyguardManager::class.java)
            when {
                km == null || !km.isDeviceSecure -> noLock = title to onOk
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> biometric(ctx, title, subtitle, onOk) { error = it }
                else -> {
                    @Suppress("DEPRECATION")
                    val intent = km.createConfirmDeviceCredentialIntent(title, subtitle)
                    if (intent == null) {
                        noLock = title to onOk
                    } else {
                        pending = onOk
                        keyguard.launch(intent)
                    }
                }
            }
        }
    }
    noLock?.let { (title, onOk) ->
        Confirm(
            title,
            "Je telefoon heeft geen schermvergrendeling, dus Tep op zak kan niet nagaan dat jij het bent. Toch doorgaan?",
            "Doorgaan",
            { noLock = null; onOk() },
            { noLock = null },
        )
    }
    error?.let { why ->
        AlertDialog(
            onDismissRequest = { error = null },
            containerColor = Zak.CardHi,
            title = { Text("Bevestigen lukte niet", color = Tep.Text, fontFamily = TepFonts.Outfit) },
            text = { Text(why, color = Tep.Dim, fontSize = 15.sp) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK", color = Tep.Text) } },
        )
    }
    return check
}

@RequiresApi(Build.VERSION_CODES.Q)
private fun biometric(ctx: Context, title: String, subtitle: String, onOk: () -> Unit, onError: (String) -> Unit) {
    val b = BiometricPrompt.Builder(ctx).setTitle(title).setSubtitle(subtitle)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
    } else {
        @Suppress("DEPRECATION")
        b.setDeviceCredentialAllowed(true)
    }
    b.build().authenticate(
        CancellationSignal(), ctx.mainExecutor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()

            override fun onAuthenticationError(code: Int, msg: CharSequence) {
                if (code != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && code != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) onError(msg.toString())
            }
        },
    )
}
