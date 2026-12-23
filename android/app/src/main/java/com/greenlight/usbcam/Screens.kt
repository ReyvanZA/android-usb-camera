package com.greenlight.usbcam

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import androidx.core.view.updateLayoutParams
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.snackbar.Snackbar

fun AppCompatActivity.setUpToolbarScreen(title: CharSequence) {
    setContentView(R.layout.activity_with_toolbar)
    setSupportActionBar(findViewById<MaterialToolbar>(R.id.toolbar))
    supportActionBar?.title = title
    supportActionBar?.setDisplayHomeAsUpEnabled(true)
    padForSystemBars(findViewById(R.id.root), consume = true)
}

fun arrangeWhenSizeChanges(overlay: View, bar: LinearLayout, arrange: (width: Int, height: Int) -> Unit) {
    overlay.addOnLayoutChangeListener { v, left, top, right, bottom, _, _, _, _ ->
        val size = (right - left - v.paddingLeft - v.paddingRight) to (bottom - top - v.paddingTop - v.paddingBottom)
        if (size.first <= 0 || size.second <= 0 || bar.tag == size) return@addOnLayoutChangeListener
        bar.tag = size
        bar.post { arrange(size.first, size.second) }
    }
}

fun placeCaptureBar(overlay: View, bar: LinearLayout, width: Int, height: Int): Boolean {
    val wide = width > height
    val thick = overlay.resources.getDimensionPixelSize(R.dimen.capture_bar)
    val span = minOf(if (wide) height else width, overlay.resources.getDimensionPixelSize(R.dimen.capture_span))
    overlay.setBackgroundResource(if (wide) R.drawable.scrim_land else R.drawable.scrim_port)
    bar.orientation = if (wide) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
    bar.updateLayoutParams<FrameLayout.LayoutParams> {
        this.width = if (wide) thick else span
        this.height = if (wide) span else thick
        gravity = if (wide) Gravity.END or Gravity.CENTER_VERTICAL else Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
    }
    bar.children.forEach { slot ->
        slot.updateLayoutParams<LinearLayout.LayoutParams> {
            this.width = if (wide) ViewGroup.LayoutParams.MATCH_PARENT else 0
            this.height = if (wide) 0 else ViewGroup.LayoutParams.MATCH_PARENT
        }
    }
    return wide
}

fun Activity.notice(overlay: View, above: View?, text: String, long: Boolean) {
    if (isFinishing || isDestroyed) return
    if (!overlay.isShown || !hasWindowFocus()) {
        Toast.makeText(this, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
        return
    }
    Snackbar.make(overlay, text, if (long) Snackbar.LENGTH_LONG else Snackbar.LENGTH_SHORT)
        .setTextMaxLines(6)
        .setAnchorView(above)
        .show()
}
