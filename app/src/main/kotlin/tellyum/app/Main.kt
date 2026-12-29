package tellyum.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager.Authenticators.*
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import tellyum.app.ui.Root

class Main : FragmentActivity() {
    val locked = MutableStateFlow(false); /** A reminder was touched. */ val wish = MutableStateFlow<String?>(null); /** A PDF somebody shared to the app. */ val gift = MutableStateFlow<android.net.Uri?>(null); /** A photo of a meal, shared from the gallery or a chat. */ val photo = MutableStateFlow<android.net.Uri?>(null); private var left = 0L
    private val app get() = application as App
    override fun onCreate(b: Bundle?) { super.onCreate(b); enableEdgeToEdge(); locked.value = getSharedPreferences("phone", 0).getBoolean("lock", false); secure(); wish.value = intent.getStringExtra("tell").takeIf { b == null }; if (b == null) take(intent); setContent { Root(app, this) } }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); i.getStringExtra("tell")?.let { wish.value = it }; take(i) }
    private fun take(i: Intent) { val u = shared(i) ?: return; if (i.type?.startsWith("image/") == true) photo.value = u else gift.value = u }
    /** Only what another app hands over by a content address; a path into this app's own files is not a gift. */
    private fun shared(i: Intent): android.net.Uri? = (when (i.action) { Intent.ACTION_SEND -> androidx.core.content.IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, android.net.Uri::class.java); Intent.ACTION_VIEW -> i.data; else -> null })?.takeIf { it.scheme == "content" && it.authority?.startsWith(packageName) != true }
    /** With the lock on, the app is also hidden in the list of recent apps. */
    fun secure() { val on = getSharedPreferences("phone", 0).getBoolean("lock", false); if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    override fun onStop() { super.onStop(); left = System.currentTimeMillis(); app.speaker.stop() }
    override fun onStart() { super.onStart(); if (left > 0 && System.currentTimeMillis() - left > 60_000 && getSharedPreferences("phone", 0).getBoolean("lock", false)) locked.value = true }
    fun canUnlock() = androidx.biometric.BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
    fun unlock(done: (Boolean) -> Unit) { val p = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) = done(true);
        override fun onAuthenticationError(c: Int, m: CharSequence) = done(false) })
        p.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Tellyum").setSubtitle(tr("Unlock your diary", "உங்கள் குறிப்பேட்டைத் திறக்கவும்")).setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL).build()) }
}
