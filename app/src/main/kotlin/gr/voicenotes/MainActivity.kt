package gr.voicenotes

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import gr.voicenotes.ui.CpuNotice
import gr.voicenotes.ui.NotesTheme
import gr.voicenotes.ui.NotesUi
import java.io.File
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val vm: NotesViewModel by viewModels()

    private val askMicrophone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        when {
            granted -> vm.record()
            // Android stops asking after two refusals, and only its settings can change that.
            !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) -> {
                Toast.makeText(this, "Δώσε άδεια για το μικρόφωνο από τις ρυθμίσεις.", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            }
        }
    }
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val light = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(light, light)
        if (savedInstanceState == null) openDayOf(intent)
        val supported = !BuildConfig.NEEDS_DOTPROD || hasFastInstructions()
        setContent {
            NotesTheme {
                if (supported) NotesUi(vm, onRecord = ::record, onTimeSet = ::allowNotifications) else CpuNotice()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openDayOf(intent)
    }

    override fun onStart() {
        super.onStart()
        vm.refresh()
    }

    override fun onStop() {
        super.onStop()
        // The system silences the microphone in the background, so what was said until now is kept.
        if (!isChangingConfigurations) vm.finishRecording()
    }

    private fun openDayOf(intent: Intent?) {
        val day = intent?.data?.takeIf { it.scheme == "voicenotes" }?.schemeSpecificPart?.substringAfter("day/")?.toLongOrNull()
        if (day != null) vm.open(LocalDate.ofEpochDay(day))
    }

    private fun record() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) vm.record() else askMicrophone.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !vm.remindersEnabled()) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** Without these the native code would crash, so it is better to say so. */
    private fun hasFastInstructions(): Boolean = runCatching {
        val features = File("/proc/cpuinfo").readLines().filter { it.startsWith("Features") }
        features.isEmpty() || features.all { "asimddp" in it && "asimdhp" in it }
    }.getOrDefault(true)
}
