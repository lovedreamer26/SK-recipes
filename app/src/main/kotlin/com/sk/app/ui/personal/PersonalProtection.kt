package com.sk.app.ui.personal

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import kotlinx.coroutines.delay
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner


object PersonalActivityClock {
    // A NavBackStackEntry can remain STARTED while its activity is stopped.
    // Invalidate every unlocked composition directly at the Activity boundary.
    var generation by mutableStateOf(0L)
        private set
    fun background() { generation++ }
    @Volatile private var last = SystemClock.elapsedRealtime()
    fun touch() {
        // A first touch after an idle timeout must not renew the previous session.
        if (!expired()) last = SystemClock.elapsedRealtime()
    }
    fun reset() { last = SystemClock.elapsedRealtime() }
    fun expired(): Boolean = SystemClock.elapsedRealtime() - last >= 5 * 60 * 1000L
}
private fun Context.findActivity(): Activity = when(this) { is Activity -> this; is ContextWrapper -> baseContext.findActivity(); else -> error("Activity required") }

/** Uses only device authentication, not a custom PIN or stored credentials. */
@Composable
fun rememberPersonalAuthentication(onFailure: (String) -> Unit): ((() -> Unit) -> Unit) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val manager = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    var callback by remember { mutableStateOf<(() -> Unit)?>(null) }
    val failure by rememberUpdatedState(onFailure)
    var disposed by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val done = callback; callback = null
        if(result.resultCode == Activity.RESULT_OK) { PersonalActivityClock.reset(); done?.invoke() } else failure("Подтверждение отменено")
    }
    var signal by remember { mutableStateOf<CancellationSignal?>(null) }
    DisposableEffect(Unit) { onDispose { disposed = true; signal?.cancel(); callback = null } }
    return { success ->
        if(!manager.isDeviceSecure) failure("Сначала настройте блокировку экрана Android")
        else if(Build.VERSION.SDK_INT >= 30) {
            val biometric = context.getSystemService(BiometricManager::class.java)
            val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
            if(biometric.canAuthenticate(allowed) == BiometricManager.BIOMETRIC_SUCCESS) {
                signal?.cancel(); val activeSignal=CancellationSignal();signal=activeSignal
                BiometricPrompt.Builder(activity).setTitle("Личное пространство SK")
                    .setAllowedAuthenticators(allowed).build().authenticate(activeSignal, context.mainExecutor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { if (!disposed && !activeSignal.isCanceled) { PersonalActivityClock.reset(); success() } }
                            override fun onAuthenticationError(code: Int, error: CharSequence?) { if (!disposed && !activeSignal.isCanceled) failure(error?.toString() ?: "Подтверждение отменено") }
                        })
            } else {
                @Suppress("DEPRECATION") val intent = manager.createConfirmDeviceCredentialIntent("Личное пространство SK", "Подтвердите личность")
                if(intent != null) { callback = success; launcher.launch(intent) } else failure("Подтверждение недоступно")
            }
        } else {
            @Suppress("DEPRECATION") val intent = manager.createConfirmDeviceCredentialIntent("Личное пространство SK", "Подтвердите личность")
            if(intent != null) { callback = success; launcher.launch(intent) } else failure("Подтверждение недоступно")
        }
    }
}

@Composable
fun PersonalPrivacyEffect(protected: Boolean, onLock: () -> Unit) {
    val activity = LocalContext.current.findActivity()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lock by rememberUpdatedState(onLock)
    LaunchedEffect(protected) { if(protected) { PersonalActivityClock.reset(); while(true) { delay(500); if(PersonalActivityClock.expired()) lock.invoke() } } }
    DisposableEffect(protected, lifecycle) {
        val alreadySecure = activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
        if(protected) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val observer = LifecycleEventObserver { _, event -> if(protected && (event == Lifecycle.Event.ON_STOP || (event == Lifecycle.Event.ON_RESUME && PersonalActivityClock.expired()))) lock.invoke() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); if(protected && !alreadySecure) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
