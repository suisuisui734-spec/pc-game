package dev.pcgame

import android.app.Activity
import android.os.Bundle
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private external fun nativeEngineStatus(): String

    companion object {
        init { System.loadLibrary("pcgame_core") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
        }
        val title = TextView(this).apply {
            text = "PC Game"
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val status = TextView(this).apply {
            text = nativeEngineStatus()
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 0)
        }
        root.addView(title)
        root.addView(status)
        setContentView(root)
    }
}
