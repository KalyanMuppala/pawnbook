package app.pawnbook

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import app.pawnbook.ai.AskViewModel
import app.pawnbook.data.ThemeMode
import app.pawnbook.reminders.Reminders
import app.pawnbook.ui.AppRoot
import app.pawnbook.ui.AppViewModel
import app.pawnbook.ui.screens.OnboardingScreen
import app.pawnbook.ui.theme.AppTheme
import app.pawnbook.ui.theme.PawnBookTheme

class MainActivity : FragmentActivity() {
    private val vm: AppViewModel by viewModels()
    private val ask: AskViewModel by viewModels()
    private val updates: app.pawnbook.update.UpdateViewModel by viewModels()
    private var unlocked by mutableStateOf(false)
    private var openLoanId by mutableStateOf<Long?>(null)
    /** True while the unlock prompt (or the PIN screen it opens) is up, so leaving for the PIN screen doesn't re-lock. */
    private var authInFlight = false
    /** The prompt opens by itself once per lock; after that the Unlock button opens it. */
    private var autoPrompted = false
    private lateinit var prompt: BiometricPrompt

    private val authenticators = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    private fun canAuthenticate() =
        BiometricManager.from(this).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Hold the splash until settings are loaded, so the first frame is the real screen.
        splash.setKeepOnScreenCondition { !vm.ready.value || vm.settings.value == null }
        enableEdgeToEdge()
        // Created once here, as androidx requires, so its result still arrives after a rotation or the PIN screen.
        prompt = BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { authInFlight = false; unlocked = true }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { authInFlight = false }
            },
        )
        handleIntent(intent)
        setContent {
            val settings by vm.settings.collectAsState()
            val s = settings
            PawnBookTheme(s?.theme ?: ThemeMode.SYSTEM) {
                val dark = AppTheme.extra.dark
                LaunchedEffect(dark) {
                    val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }
                // Hide content in the recents screen and block screenshots while the lock is on.
                LaunchedEffect(s?.lockEnabled) {
                    if (s?.lockEnabled == true) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                LaunchedEffect(s?.lockEnabled, unlocked) {
                    if (s?.lockEnabled == true && !unlocked) autoPrompt()
                }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when {
                        s == null -> Unit
                        s.lockEnabled && !unlocked -> LockScreen { authenticate() }
                        !s.onboarded -> OnboardingScreen(vm, s)
                        else -> {
                            AppRoot(vm, ask, updates, s, canAuthenticate(), openLoanId) { openLoanId = null }
                            LaunchedEffect(Unit) { updates.autoCheck() }
                        }
                    }
                    val update by updates.state.collectAsState()
                    app.pawnbook.update.UpdateDialog(update, updates)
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

    override fun onResume() {
        super.onResume()
        if (vm.settings.value?.lockEnabled == true && !unlocked) autoPrompt()
    }

    override fun onStop() {
        super.onStop()
        // Re-lock whenever the app leaves the foreground, but not when it's our own PIN screen covering it.
        if (vm.settings.value?.lockEnabled == true && !authInFlight) {
            unlocked = false
            autoPrompted = false
        }
    }

    private fun autoPrompt() {
        // Android silently ignores a prompt requested while the app is in the background, which used to leave
        // the Unlock button dead until the app was reset. Only ask while it's actually on screen.
        if (autoPrompted || !canShowPrompt()) return
        autoPrompted = true
        authenticate()
    }

    /** The prompt can only be shown between onStart and onStop; outside that Android drops it without telling us. */
    private fun canShowPrompt() =
        lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) && !supportFragmentManager.isStateSaved

    /** Opens the unlock prompt. Safe to call again: the Unlock button always works. */
    private fun authenticate() {
        if (!canAuthenticate()) { unlocked = true; return } // never lock the owner out if the screen lock was removed
        if (!canShowPrompt()) return
        authInFlight = true
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock PawnBook")
                .setSubtitle("Your lending records are private")
                .setAllowedAuthenticators(authenticators)
                .build(),
        )
    }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Lock, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.height(18.dp))
        Text("PawnBook is locked", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text("Unlock to see your loans", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Button(onUnlock, shape = RoundedCornerShape(50)) { Text("Unlock") }
    }
}
