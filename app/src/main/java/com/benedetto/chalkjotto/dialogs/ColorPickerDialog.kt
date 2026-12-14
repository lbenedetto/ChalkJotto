package com.benedetto.chalkjotto.dialogs

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.databinding.KeystateMenuBinding
import com.benedetto.chalkjotto.definitions.Key
import com.benedetto.chalkjotto.definitions.KeyState
import com.benedetto.chalkjotto.definitions.ScaleOnTouch
import com.benedetto.chalkjotto.definitions.Sound.tapSound
import com.benedetto.chalkjotto.game.GameModel


@SuppressLint("InflateParams")
fun showColorPickerDialog(context: Context, key: Key, model: GameModel, anchor: View? = null) {
    val dialog = Dialog(context)
    val inflater = (context.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater)
    val binding = KeystateMenuBinding.inflate(inflater, null, false)

    binding.keyWhite.text = key.letter
    binding.keyGreen.text = key.letter
    binding.keyRed.text = key.letter
    binding.keyYellow.text = key.letter
    binding.keyBlue.text = key.letter
    binding.keyPink.text = key.letter

    binding.keyWhite.setOnTouchListener(ScaleOnTouch)
    binding.keyWhite.setOnClickListener {
        tapSound()
        model.updateState(key, KeyState.BLANK)
        dialog.dismiss()
    }
    binding.keyGreen.setOnTouchListener(ScaleOnTouch)
    binding.keyGreen.setOnClickListener {
        tapSound()
        model.updateState(key, KeyState.YES)
        dialog.dismiss()
    }
    binding.keyRed.setOnTouchListener(ScaleOnTouch)
    binding.keyRed.setOnClickListener {
        tapSound()
        model.updateState(key, KeyState.NO)
        dialog.dismiss()
    }
    binding.keyYellow.setOnTouchListener(ScaleOnTouch)
    binding.keyYellow.setOnClickListener {
        tapSound()
        model.updateState(key, KeyState.MAYBE)
        dialog.dismiss()
    }
    binding.keyBlue.setOnTouchListener(ScaleOnTouch)
    binding.keyBlue.setOnClickListener {
        tapSound()
        model.updateState(key, KeyState.MAYBE_BLUE)
        dialog.dismiss()
    }
    binding.keyPink.setOnTouchListener(ScaleOnTouch)
    binding.keyPink.setOnClickListener {
        tapSound()
        model.updateState(key, KeyState.MAYBE_PINK)
        dialog.dismiss()
    }

    dialog.setContentView(binding.root)
    val window = dialog.window!!
    window.setLayout(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT
    )
    window.setBackgroundDrawableResource(android.R.color.transparent)
    window.setGravity(Gravity.CENTER or Gravity.BOTTOM)
    if (anchor != null) {
        // Float above the tapped tile, or below it if there's no room above
        binding.viewBorder.setBackgroundResource(R.drawable.bg_primary_dark_rounded)
        binding.root.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val loc = IntArray(2).also { anchor.getLocationOnScreen(it) }
        val statusBar = ViewCompat.getRootWindowInsets(anchor)?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        val top = loc[1] - statusBar
        window.setGravity(Gravity.TOP or Gravity.START)
        window.attributes = window.attributes.apply {
            x = loc[0] + (anchor.width - binding.root.measuredWidth) / 2
            y = (top - binding.root.measuredHeight).takeIf { it >= 0 } ?: (top + anchor.height)
        }
    }
    dialog.show()
}