package com.localledger.spending

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.localledger.spending.ui.App
import com.localledger.spending.ui.LocalLedgerTheme
import com.localledger.spending.ui.LockScreen
import com.localledger.spending.work.SyncWorker

class MainActivity : FragmentActivity() {
    private val vm: AppViewModel by viewModels()
    private val locked = mutableStateOf(false)
    private val openReview = mutableStateOf(false)   // set by a new-transaction notification
    private var leftAt = 0L

    companion object { const val OPEN_REVIEW = "openReview" }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(OPEN_REVIEW, false)) openReview.value = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent.getBooleanExtra(OPEN_REVIEW, false)) openReview.value = true
        enableEdgeToEdge()
        SyncWorker.createChannel(this)
        SyncWorker.schedule(this)
        locked.value = vm.prefs.lockEnabled
        com.localledger.spending.data.Privacy.hidden = vm.prefs.hideAmounts // before the first frame, so amounts never flash
        setContent {
            LocalLedgerTheme {
                if (locked.value) LockScreen(onUnlock = ::unlock)
                else App(vm, onLockChanged = { vm.prefs.lockEnabled = it }, openReview = openReview.value, onOpened = { openReview.value = false })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // locks again after more than a minute away
        if (vm.prefs.lockEnabled && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 60_000) locked.value = true
        if (locked.value) unlock()
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
    }

    private fun unlock() {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { locked.value = false }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock BudgetSpend")
                .setSubtitle("Fingerprint or your phone's PIN")
                .setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
                .build(),
        )
    }
}
