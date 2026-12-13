package com.benedetto.chalkjotto.dialogs

import android.app.Activity
import android.view.View
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.databinding.DialogLessonBinding
import com.benedetto.chalkjotto.definitions.DataManager
import com.benedetto.chalkjotto.definitions.Lesson
import com.benedetto.chalkjotto.definitions.ScaleOnTouch
import com.benedetto.chalkjotto.definitions.Sound

fun showLessonDialog(lesson: Lesson, activity: Activity, onStart: () -> Unit) =
    showPuzzleDialog(lesson.explanation(activity), activity, onStart)

/** Explains a lesson or challenge, warns if it replaces a game in progress, and starts it on continue. */
fun showPuzzleDialog(text: CharSequence, activity: Activity, onStart: () -> Unit) {
    val binding = DialogLessonBinding.inflate(activity.layoutInflater)
    val popupWindow = PopupDialog(activity, binding.root)

    binding.tvLesson.text = text
    if (DataManager.isGameInProgress) {
        binding.tvOverwriteExistingGame.visibility = View.VISIBLE
    }

    binding.buttonContinue.setOnTouchListener(ScaleOnTouch)
    binding.buttonContinue.setOnClickListener {
        Sound.tapSound()
        popupWindow.dismiss()
        onStart()
    }

    popupWindow.show()
}

fun showLessonReminderDialog(lesson: Lesson, activity: Activity) {
    val binding = DialogLessonBinding.inflate(activity.layoutInflater)
    val popupWindow = PopupDialog(activity, binding.root)

    binding.tvLesson.text = lesson.explanation(activity)
    binding.buttonContinue.text = activity.getString(R.string.got_it)
    binding.buttonContinue.setOnTouchListener(ScaleOnTouch)
    binding.buttonContinue.setOnClickListener {
        Sound.tapSound()
        popupWindow.dismiss()
    }

    popupWindow.show()
}
