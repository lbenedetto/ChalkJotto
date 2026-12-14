package com.benedetto.chalkjotto

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContract
import androidx.lifecycle.lifecycleScope
import com.benedetto.chalkjotto.database.session.GameSessions
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.benedetto.chalkjotto.databinding.ActivityPauseBinding
import com.benedetto.chalkjotto.definitions.*
import com.benedetto.chalkjotto.definitions.Sound.tapSound
import com.benedetto.chalkjotto.dialogs.showLessonReminderDialog
import com.benedetto.chalkjotto.dialogs.showTutorialDialog
import com.benedetto.chalkjotto.fragments.ToggleRow
import com.benedetto.chalkjotto.fragments.ToggleSetting


class PauseActivity : JottoActivity() {
    companion object {
        const val RESUME = 11
        const val RESET = 12
        const val GIVE_UP = 13
    }

    lateinit var binding: ActivityPauseBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPauseBinding.inflate(layoutInflater)
        setContentView(binding.root)
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)

        binding.buttonResume.setOnTouchListener(ScaleOnTouch)
        binding.buttonResume.setOnClickListener {
            tapSound()
            exit(RESUME)
        }

        binding.buttonReset.setOnTouchListener(ScaleOnTouch)
        binding.buttonReset.setOnClickListener {
            tapSound()
            exit(RESET)
        }

        binding.buttonGiveUp.setOnTouchListener(ScaleOnTouch + PenClickOnTouch)
        binding.buttonGiveUp.setOnClickListener {
            exit(GIVE_UP)
        }

        lifecycleScope.launch {
            val lesson = Lessons.byId(GameSessions.get(this@PauseActivity)?.lessonId) ?: return@launch
            binding.buttonShowLesson.visibility = View.VISIBLE
            binding.buttonShowLesson.setOnTouchListener(ScaleOnTouch)
            binding.buttonShowLesson.setOnClickListener {
                tapSound()
                showLessonReminderDialog(lesson, this@PauseActivity)
            }
        }

        binding.buttonShowTutorial.setOnTouchListener(ScaleOnTouch)
        binding.buttonShowTutorial.setOnClickListener {
            tapSound()
            showTutorialDialog(this)
        }

        val toggles = listOf(
            ToggleSetting(R.string.sound, DataManager::soundEnabled),
            ToggleSetting(R.string.high_contrast, DataManager::highContrastModeEnabled) {
                themeUpdated(recreate = true)
            },
            ToggleSetting(R.string.vibration, DataManager::vibrationEnabled),
            ToggleSetting(R.string.assistance, DataManager::assistance),
        )
        binding.composeToggles.setContent {
            PauseToggles(toggles)
        }
        binding.root.fitToWindowInsets()
        onBackPressedDispatcher.addCallback(this) {
            exit(RESUME)
        }
    }

    private fun exit(exitCode: Int) {
        setResult(exitCode)
        finish()
    }

    class Contract : ActivityResultContract<Void?, Int>() {
        override fun createIntent(context: Context, input: Void?): Intent {
            return Intent(context, PauseActivity::class.java)
        }

        override fun parseResult(resultCode: Int, intent: Intent?): Int {
            return resultCode
        }
    }
}

@Composable
fun PauseToggles(toggles: List<ToggleSetting>) {
    val fontFamily = FontFamily(getThemeFont(LocalContext.current))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        toggles.forEach { ToggleRow(it, fontFamily) }
    }
}