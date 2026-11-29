package com.greenlight.usbcam

import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar

/** Toolbar screen (Settings, Gallery) that keeps its heading and content clear of the system bars. */
fun AppCompatActivity.setUpToolbarScreen(title: CharSequence) {
    setContentView(R.layout.activity_with_toolbar)
    setSupportActionBar(findViewById<MaterialToolbar>(R.id.toolbar))
    supportActionBar?.title = title
    supportActionBar?.setDisplayHomeAsUpEnabled(true)
    padForSystemBars(findViewById(R.id.root), consume = true)
}
