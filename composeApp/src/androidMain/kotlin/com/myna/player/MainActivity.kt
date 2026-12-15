package com.myna.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import com.myna.player.ui.MynaApp
import com.myna.player.ui.Nav

class MainActivity : ComponentActivity() {
    private val nav = Nav()
    private var saving: Pair<String, (Boolean) -> Unit>? = null
    private var opening: ((ByteArray?) -> Unit)? = null
    private val create = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val (text, done) = saving ?: return@registerForActivityResult
        saving = null
        done(uri != null && runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess)
    }
    private val open = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val done = opening
        opening = null
        done?.invoke(uri?.let { runCatching { contentResolver.openInputStream(it)!!.use { s -> s.readBytes() } }.getOrNull() })
    }

    fun saveText(name: String, text: String, done: (Boolean) -> Unit) { saving = text to done; create.launch(name) }
    private var mic: ((Boolean) -> Unit)? = null
    private val micAsk = registerForActivityResult(ActivityResultContracts.RequestPermission()) { mic?.invoke(it); mic = null }
    /** Asks for the microphone, unless it is already allowed. */
    fun askMic(done: (Boolean) -> Unit) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return done(true)
        mic = done
        micAsk.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun openFile(done: (ByteArray?) -> Unit) { opening = done; open.launch(arrayOf("*/*")) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Phones stay upright; tablets (600 dp and wider) can turn.
        if (resources.configuration.smallestScreenWidthDp < 600) requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        enableEdgeToEdge()
        if (intent?.getBooleanExtra("np", false) == true) nav.nowPlaying = true
        val app = application as MynaApplication
        app.platform.files = this

        val audio = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { app.library.rescan() }
        if (checkSelfPermission(audio) == PackageManager.PERMISSION_GRANTED) {
            if (app.library.tracks.value.isEmpty()) app.library.rescan()
        } else {
            val perms = if (Build.VERSION.SDK_INT >= 33) arrayOf(audio, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(audio)
            ask.launch(perms)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!nav.back()) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

        setContent {
            // Status and navigation bar icons follow MYNA's own light / dark choice, not only the system's.
            val dark = when (app.library.prefs.theme.v) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MynaApp(app.platform, app.engine, app.library, nav)
        }
    }

    override fun onDestroy() {
        (application as MynaApplication).platform.let { if (it.files === this) it.files = null }
        super.onDestroy()
    }

    // Back from Android's "Install unknown apps" switch: carry on with the update.
    override fun onResume() { super.onResume(); AndroidUpdates.current?.resume() }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("np", false)) nav.nowPlaying = true
    }
}
