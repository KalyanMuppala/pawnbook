package app.pawnbook

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.pawnbook.reminders.Reminders
import app.pawnbook.ui.AppRoot
import app.pawnbook.ui.AppViewModel
import app.pawnbook.ui.theme.PawnBookTheme

class MainActivity : FragmentActivity() {
    private val vm: AppViewModel by viewModels()
    private var unlocked by mutableStateOf(false)
    private var openLoanId by mutableStateOf<Long?>(null)
    private var authInFlight = false

    private val authenticators = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    private fun canAuthenticate() =
        BiometricManager.from(this).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            PawnBookTheme {
                val settings by vm.settings.collectAsState()
                val s = settings
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when {
                        s == null -> Unit // settings still loading: brief blank frame
                        s.lockEnabled && !unlocked -> LockScreen { authenticate() }
                        else -> AppRoot(vm, s, canAuthenticate(), openLoanId) { openLoanId = null }
                    }
                }
                // Hide content in the recents screen and block screenshots while the lock is on.
                androidx.compose.runtime.LaunchedEffect(s?.lockEnabled) {
                    if (s?.lockEnabled == true) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                androidx.compose.runtime.LaunchedEffect(s?.lockEnabled, unlocked) {
                    if (s?.lockEnabled == true && !unlocked) authenticate()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val id = intent?.getLongExtra(Reminders.EXTRA_LOAN_ID, -1L) ?: -1L
        if (id > 0) openLoanId = id
    }

    override fun onStop() {
        super.onStop()
        // Re-lock whenever the app leaves the foreground.
        if (vm.settings.value?.lockEnabled == true) unlocked = false
    }

    private fun authenticate() {
        if (authInFlight) return
        if (!canAuthenticate()) { unlocked = true; return } // never lock the owner out if the screen lock was removed
        authInFlight = true
        val prompt = BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { authInFlight = false; unlocked = true }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { authInFlight = false }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock PawnBook")
                .setSubtitle("Your lending records are private")
                .setAllowedAuthenticators(authenticators)
                .build(),
        )
    }
}

@androidx.compose.runtime.Composable
private fun LockScreen(onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.Lock, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("PawnBook is locked", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(24.dp))
        Button(onUnlock) { Text("Unlock") }
    }
}
