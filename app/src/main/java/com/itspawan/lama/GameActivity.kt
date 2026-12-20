// Lama by Its2Pawan - game surface with controls overlay.
package com.itspawan.lama

import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.itspawan.lama.core.GameLauncher

class GameActivity : ComponentActivity(), SurfaceHolder.Callback {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this)
        val surface = SurfaceView(this)
        surface.holder.addCallback(this)
        root.addView(surface, FrameLayout.LayoutParams(-1, -1))
        val label = TextView(this).apply {
            text = "Lama by Its2Pawan - game starting..."
            setTextColor(0xFFFFFFFF.toInt()); textSize = 16f; setPadding(24, 16, 24, 16)
        }
        root.addView(label)
        // Controls overlay (basic touch buttons; full editor in Controls screen)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("W", "A", "S", "D", "Jump", "Sneak", "Bag", "Chat").forEach { name ->
            row.addView(Button(this).apply {
                text = name; alpha = 0.75f
                setOnClickListener { label.text = "Key: $name (Lama by Its2Pawan)" }
            })
        }
        val params = FrameLayout.LayoutParams(-2, -2).apply {
            gravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
        }
        root.addView(row, params)
        val exit = Button(this).apply {
            text = "Exit game"
            setOnClickListener { GameLauncher.stop(); finish() }
        }
        root.addView(exit, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = android.view.Gravity.TOP or android.view.Gravity.END
        })
        setContentView(root)
    }
    override fun surfaceCreated(holder: SurfaceHolder) { /* renderer surface ready */ }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {}
    override fun surfaceDestroyed(holder: SurfaceHolder) {}
}
