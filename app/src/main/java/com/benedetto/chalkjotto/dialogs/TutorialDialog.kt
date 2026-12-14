package com.benedetto.chalkjotto.dialogs

import android.app.Activity
import android.graphics.Color
import com.benedetto.chalkjotto.databinding.DialogTutorialBinding
import com.benedetto.chalkjotto.definitions.DataManager
import com.benedetto.chalkjotto.definitions.ScaleOnTouch
import com.benedetto.chalkjotto.definitions.Sound.tapSound

fun showTutorialDialog(activity: Activity, ) {
    val binding = DialogTutorialBinding.inflate(activity.layoutInflater)
    val popupWindow = PopupDialog(activity, binding.root)

    binding.buttonContinue.setOnTouchListener(ScaleOnTouch)
    binding.buttonContinue.setOnClickListener {
        tapSound()
        popupWindow.dismiss()
    }
    binding.root.setBackgroundColor(Color.TRANSPARENT)

    popupWindow.setOnDismissListener {
        DataManager.hasSeenTutorial = true
    }
    popupWindow.show()
}
