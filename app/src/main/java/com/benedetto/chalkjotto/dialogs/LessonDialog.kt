package com.benedetto.chalkjotto.dialogs

import android.app.Activity
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.databinding.DialogLessonBinding
import com.benedetto.chalkjotto.definitions.Lesson
import com.benedetto.chalkjotto.definitions.ScaleOnTouch
import com.benedetto.chalkjotto.definitions.Sound

fun showLessonDialog(lesson: Lesson, activity: Activity, onStart: () -> Unit) =
    showPuzzleDialog(lesson.explanation(activity), activity, onStart)

/** Explains a lesson or challenge and starts it on continue. */
fun showPuzzleDialog(
    text: CharSequence,
    activity: Activity,
    onStart: () -> Unit = {},
    buttonText: CharSequence? = null
) {
    val binding = DialogLessonBinding.inflate(activity.layoutInflater)
    val popupWindow = PopupDialog(activity, binding.root)

    binding.tvLesson.text = text
    if (buttonText != null) binding.buttonContinue.text = buttonText

    binding.buttonContinue.setOnTouchListener(ScaleOnTouch)
    binding.buttonContinue.setOnClickListener {
        Sound.tapSound()
        popupWindow.dismiss()
        onStart()
    }

    popupWindow.show()
}

fun showLessonReminderDialog(lesson: Lesson, activity: Activity) =
    showPuzzleDialog(lesson.explanation(activity), activity, buttonText = activity.getString(R.string.got_it))
