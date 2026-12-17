package app.ascend.calisthenics

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import app.ascend.calisthenics.ui.AscendApp
import app.ascend.calisthenics.ui.AscendTheme
import app.ascend.calisthenics.ui.MonsterGallery
import app.ascend.calisthenics.ui.LootOverlay
import app.ascend.calisthenics.ui.AmbientBackground
import app.ascend.calisthenics.data.Items
import app.ascend.calisthenics.data.Species
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    private val vm: GameViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Sfx.init(applicationContext)
        setContent {
            AscendTheme {
                // Hidden art preview: adb shell am start -n app.ascend.calisthenics/.MainActivity --ez gallery true
                // Loot preview:  ... --ez loot true
                val demoPage = intent.getIntExtra("demos", 0)
                if (demoPage > 0) app.ascend.calisthenics.ui.DemoGallery(demoPage)
                else if (intent.getBooleanExtra("loot", false)) Box(Modifier.fillMaxSize()) {
                    AmbientBackground()
                    LootOverlay(listOf("crystal_STR", Items.ELIXIR, Items.SHIELD, Items.relicId(Species.DRAKE))) { finish() }
                } else if (intent.getBooleanExtra("gallery", false)) MonsterGallery() else AscendApp(vm) {
                    if (Build.VERSION.SDK_INT >= 33) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // The Compose sky covers the whole screen; skip painting the window background under it.
        window.setBackgroundDrawable(null)
    }

    override fun onResume() {
        super.onResume()
        // A new day may have started while the app was in the background.
        vm.refresh()
    }
}
